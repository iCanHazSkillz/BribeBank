package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The frame of the screens before sign-in (server address, sign in, create or join a family):
 * the brand [header] above a [form] card, scrolling and staying above the keyboard.
 *
 * In a wide but short window (a phone on its side) the header would fill the screen and push
 * the form out of sight, so the two sit side by side instead, each scrolling on its own.
 */
@Composable
fun BrandFormLayout(
    header: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    stackedAlignment: Alignment = Alignment.TopCenter,
    stackedPadding: Dp = 20.dp,
    gap: Dp = 20.dp,
    form: @Composable ColumnScope.() -> Unit,
) {
    // Decided from the whole window, not the space left above the keyboard: the layout mustn't
    // flip (and drop the focused field) when the keyboard opens.
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val sideBySide = with(density) { window.width.toDp() >= 600.dp && window.height.toDp() < 560.dp }
    BrandBackground(modifier) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (sideBySide) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f).widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        content = header,
                    )
                    Column(
                        Modifier.weight(1f).widthIn(max = 480.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.Center,
                        content = form,
                    )
                }
            } else {
                Column(
                    Modifier
                        .align(stackedAlignment)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = stackedPadding, vertical = 12.dp)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    header()
                    Spacer(Modifier.height(gap))
                    form()
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
