package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.R
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/** Full-screen themed background (replaces the web-era gradient). */
@Composable
fun BrandBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BribeBankTheme.colors.background),
        content = content,
    )
}

/** Pig logo, the lowercase "bribebank" word mark and a tilted sticker with [tagline]. */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    logoSize: Dp = 88.dp,
    tagline: String? = null,
) {
    val colors = BribeBankTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(logoSize + 24.dp)
                .background(colors.hero.container, MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.bribebank_pig),
                contentDescription = null,
                modifier = Modifier.size(logoSize),
            )
        }
        Text(
            text = "bribebank",
            style = MaterialTheme.typography.displaySmall,
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (tagline != null) {
            Sticker(text = tagline, accent = colors.streak, rotation = -4f)
        }
    }
}
