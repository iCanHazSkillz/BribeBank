package com.homeflixlab.bribebank.feature.setup

import app.cash.turbine.test
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.model.ThemeMode
import com.homeflixlab.bribebank.core.network.ServerProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private class FakeSettingsRepository : AppSettingsRepository {
    val state = MutableStateFlow(AppSettings())
    override val settings = state
    override suspend fun setServerUrl(url: String?) = state.update { it.copy(serverUrl = url) }
    override suspend fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }
    override suspend fun setDynamicColor(enabled: Boolean) = state.update { it.copy(dynamicColor = enabled) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ServerSetupViewModelTest {

    private lateinit var server: MockWebServer
    private val repo = FakeSettingsRepository()
    private lateinit var viewModel: ServerSetupViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().apply { start() }
        // Real network I/O on Dispatchers.IO; Turbine waits for results.
        viewModel = ServerSetupViewModel(repo, ServerProbe(OkHttpClient(), Json, Dispatchers.IO))
    }

    @After fun tearDown() {
        server.close()
        Dispatchers.resetMain()
    }

    private val serverAddress get() = server.url("/").toString().removeSuffix("/")

    @Test fun `online server is saved and connected emits`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"message":"BribeBank API Online"}""").build())
        viewModel.onInputChange(serverAddress)

        viewModel.connected.test {
            viewModel.connect()
            awaitItem()
        }
        assertEquals(serverAddress, repo.settings.first().serverUrl)
    }

    @Test fun `invalid input fails without network`() = runTest {
        viewModel.onInputChange("http://")
        viewModel.connect()
        assertEquals(
            ConnectionStatus.Failed(FailureReason.INVALID_URL, canSaveAnyway = false),
            viewModel.uiState.value.status,
        )
        assertEquals(0, server.requestCount)
    }

    @Test fun `non BribeBank server is rejected and not saved`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("hello").build())
        viewModel.onInputChange(serverAddress)
        viewModel.uiState.test {
            viewModel.connect()
            var item = awaitItem()
            while (item.status !is ConnectionStatus.Failed) item = awaitItem()
            assertEquals(ConnectionStatus.Failed(FailureReason.NOT_BRIBEBANK, canSaveAnyway = false), item.status)
        }
        assertNull(repo.settings.first().serverUrl)
    }

    @Test fun `unreachable server can be saved anyway`() = runTest {
        val address = serverAddress
        server.close()
        viewModel.onInputChange(address)
        viewModel.uiState.test {
            viewModel.connect()
            var item = awaitItem()
            while (item.status !is ConnectionStatus.Failed) item = awaitItem()
            assertEquals(ConnectionStatus.Failed(FailureReason.UNREACHABLE, canSaveAnyway = true), item.status)
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.connected.test {
            viewModel.saveAnyway()
            awaitItem()
        }
        assertEquals(address, repo.settings.first().serverUrl)
    }
}
