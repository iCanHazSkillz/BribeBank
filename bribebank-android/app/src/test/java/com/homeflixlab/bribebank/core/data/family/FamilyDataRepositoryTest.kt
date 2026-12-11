package com.homeflixlab.bribebank.core.data.family

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionStore
import com.homeflixlab.bribebank.core.data.remote.ActivityRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.testing.FakeSecretCipher
import com.homeflixlab.bribebank.testing.FakeSettingsRepository
import com.homeflixlab.bribebank.testing.Fixtures
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

/** Repository against MockWebServer serving the recorded fixtures by path. */
class FamilyDataRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var repo: FamilyDataRepository
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    /** Just after the fixtures were recorded. */
    private val clock = Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneOffset.UTC)

    private val routes = mapOf(
        "/families/fam/users" to "family_users",
        "/families/fam/rewards" to "rewards",
        "/families/fam/assigned-prizes" to "assigned_prizes",
        "/families/fam/bounties" to "bounties",
        "/families/fam/bounty-assignments" to "bounty_assignments",
        "/families/fam/store-items" to "store_items",
        "/families/fam/wheel-segments" to "wheel_segments",
        "/families/fam/wheel-config" to "wheel_config",
        "/families/fam/history" to "history",
        "/users/kid/notifications" to "notifications_all",
        "/users/dad/notifications" to "notifications_all",
        "/me/home" to "home_child",
        "/users/kid/week" to "week",
        "/families/fam/inbox" to "inbox",
    )

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val fixture = routes[request.url.encodedPath]
                    ?: return MockResponse.Builder().code(404).body("""{"error":"NOT_FOUND"}""").build()
                return MockResponse.Builder().addHeader("Content-Type", "application/json").body(Fixtures.read(fixture)).build()
            }
        }
        server.start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        val net = TestNetwork({ server.url("/") })
        val settings = FakeSettingsRepository(AppSettings(serverUrl = server.url("/").toString().removeSuffix("/")))
        val store = SessionStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "s.preferences_pb") }),
            FakeSecretCipher(), net.json, Dispatchers.IO,
        )
        val session = SessionRepository(AuthRemoteDataSource(net.api(), net.caller), store, settings, net.sessionEvents, scope)
        repo = FamilyDataRepository(
            session,
            UserRemoteDataSource(net.api(), net.caller),
            RewardRemoteDataSource(net.api(), net.caller),
            BountyRemoteDataSource(net.api(), net.caller),
            EconomyRemoteDataSource(net.api(), net.caller),
            ActivityRemoteDataSource(net.api(), net.caller),
            AppRemoteDataSource(net.api(), net.caller),
            clock,
        )
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun paths() = requests.map { it.url.encodedPath }

    @Test fun `refreshes only the requested slices`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))

        repo.refresh(setOf(SyncTarget.STORE_ITEMS, SyncTarget.WHEEL))

        assertEquals(setOf("/families/fam/store-items", "/families/fam/wheel-segments", "/families/fam/wheel-config"), paths().toSet())
        assertEquals(1, repo.storeItems.value.data!!.size)
        assertEquals(6, repo.wheel.value.data!!.segments.size)
        assertNull(repo.members.value.data) // not requested
    }

    @Test fun `full refresh fills every slice`() = runBlocking {
        repo.bind(FamilyContext("fam", "dad", isParent = true))

        repo.refresh(SyncTarget.ALL - SyncTarget.PROFILE)

        listOf(repo.members, repo.rewardTemplates, repo.assignedRewards, repo.bountyTemplates, repo.bountyAssignments, repo.storeItems, repo.history)
            .forEach { assertTrue(it.value.data!!.isNotEmpty()) }
        assertNotNull(repo.wheel.value.data)
        assertTrue(repo.history.value.updatedAt != null)
    }

    @Test fun `history is family-wide for parents and own for children`() = runBlocking {
        repo.bind(FamilyContext("fam", "dad", isParent = true))
        repo.refresh(setOf(SyncTarget.HISTORY))
        assertNull(requests.last().url.queryParameter("userId"))

        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(setOf(SyncTarget.HISTORY))
        assertEquals("kid", requests.last().url.queryParameter("userId"))
    }

    @Test fun `notifications include read ones (the server keeps 7 days)`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(setOf(SyncTarget.NOTIFICATIONS))
        assertEquals("read", requests.last().url.queryParameter("include"))
        assertTrue(repo.notifications.value.data!!.isNotEmpty())
    }

    @Test fun `aggregates follow the role`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(setOf(SyncTarget.HOME, SyncTarget.WEEK, SyncTarget.INBOX))
        assertEquals(setOf("/me/home", "/users/kid/week"), paths().toSet())
        assertEquals(120, repo.home.value.data!!.goal!!.cost)
        assertEquals(7, repo.week.value.data!!.days.size)
        assertNull(repo.inbox.value.data)

        requests.clear()
        repo.bind(FamilyContext("fam", "dad", isParent = true))
        repo.refresh(setOf(SyncTarget.WEEK, SyncTarget.INBOX))
        assertEquals(listOf("/families/fam/inbox"), paths())
        assertEquals(3, repo.inbox.value.data!!.count)
    }

    @Test fun `failures keep cached data and record the error`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(setOf(SyncTarget.STORE_ITEMS))
        server.close()

        repo.refresh(setOf(SyncTarget.STORE_ITEMS))

        assertEquals(1, repo.storeItems.value.data!!.size)
        assertNotNull(repo.storeItems.value.error)
        assertEquals(false, repo.storeItems.value.refreshing)
    }

    @Test fun `mutate refreshes affected slices only on success`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.mutate(setOf(SyncTarget.STORE_ITEMS)) { ApiResult.Failure(com.homeflixlab.bribebank.core.network.ApiError.NoServer) }
        assertTrue(requests.isEmpty())

        repo.mutate(setOf(SyncTarget.STORE_ITEMS)) { ApiResult.Success(Unit) }
        assertEquals(listOf("/families/fam/store-items"), paths())
    }

    @Test fun `switching user clears the cache`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(setOf(SyncTarget.STORE_ITEMS))
        repo.bind(FamilyContext("fam", "dad", isParent = true))
        assertNull(repo.storeItems.value.data)
    }

    @Test fun `snapshot round-trips, keeps aggregates and only restores for the same user`() = runBlocking {
        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.refresh(SyncTarget.ALL - SyncTarget.PROFILE)
        val snapshot = repo.snapshot()!!
        // Photos are small /media/ paths now, so assignments are saved as they are.
        assertEquals(repo.bountyAssignments.value.data, snapshot.bountyAssignments)
        assertNotNull(snapshot.home)
        assertNotNull(snapshot.week)

        val store = FamilySnapshotStore({ File(tmp.root, "snap.bin") }, FakeSecretCipher(), TestNetwork({ null }).json, Dispatchers.IO)
        store.save(snapshot)
        val loaded = store.load()!!
        assertEquals(snapshot, loaded)

        repo.clear()
        repo.bind(FamilyContext("fam", "someone-else", isParent = false))
        repo.restore(loaded)
        assertNull(repo.storeItems.value.data)

        repo.bind(FamilyContext("fam", "kid", isParent = false))
        repo.restore(loaded)
        assertEquals(snapshot.storeItems, repo.storeItems.value.data)
        assertEquals(snapshot.savedAt, repo.storeItems.value.updatedAt)
        // Marked as saved data until the server answers (the parent landing tab waits for that).
        assertTrue(repo.storeItems.value.restored)
        repo.refresh(SyncTarget.ALL - SyncTarget.PROFILE)
        assertFalse(repo.storeItems.value.restored)
    }
}
