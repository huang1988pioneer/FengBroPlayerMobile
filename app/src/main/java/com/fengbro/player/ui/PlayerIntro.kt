package com.fengbro.player.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengbro.player.R
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.BgApp
import com.fengbro.player.ui.theme.TextPrimary
import com.fengbro.player.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val INTRO_HOLD_MS = 1_650L

@Composable
fun PlayerIntro(onFinished: () -> Unit) {
    val focused = LocalWindowInfo.current.isWindowFocused
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        // Count visible time separately from animation speed and process startup.
        withFrameNanos { }
        withFrameNanos { }
        launch { pulse.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }
        delay(INTRO_HOLD_MS)
        onFinished()
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(BgApp)
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 360.dp || maxWidth < 310.dp
        val logoSize = minOf(196.dp, maxHeight * 0.43f, maxWidth * 0.65f)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(bottom = logoSize * 0.2f),
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(logoSize).drawBehind {
                    val radius = size.minDimension / 2
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Accent.copy(alpha = 0.19f), Color.Transparent),
                            center, radius * 2.1f,
                        ),
                        radius = radius * 2.1f,
                    )
                    // Only the grooves move. The play mark and text stay fully visible.
                    repeat(3) { index ->
                        val t = (index + pulse.value) / 3f
                        drawCircle(
                            color = Accent.copy(alpha = (1f - t) * 0.24f),
                            radius = radius * (0.61f + t * 0.46f),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                },
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Accent)) { append(stringResource(R.string.intro_brand)) }
                    append(stringResource(R.string.intro_product))
                },
                color = TextPrimary,
                fontSize = if (compact) 24.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.intro_credit),
                modifier = Modifier.padding(top = 12.dp),
                color = TextSecondary,
                fontSize = if (compact) 13.sp else 15.sp,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
