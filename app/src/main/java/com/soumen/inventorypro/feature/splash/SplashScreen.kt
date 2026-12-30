package com.soumen.inventorypro.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soumen.inventorypro.BuildConfig
import com.soumen.inventorypro.R
import kotlinx.coroutines.delay

private val SplashEmeraldTop = Color(0xFF00695C)
private val SplashEmeraldBottom = Color(0xFF004D40)
private val SplashMintAccent = Color(0xFFB2DFDB)
private val SplashMintGlow = Color(0xFF80CBC4)

/**
 * Reusable Inventory Pro isometric cube-checkmark badge used across the
 * Splash Screen, Side Navigation Drawer header, and Settings About card.
 */
@Composable
fun InventoryProEmblem(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    showBadgeBackground: Boolean = true,
    cornerRadius: Dp = (size * 0.28f)
) {
    if (showBadgeBackground) {
        Surface(
            modifier = modifier.size(size),
            shape = RoundedCornerShape(cornerRadius),
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(SplashEmeraldTop, SplashEmeraldBottom)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_brand_emblem),
                    contentDescription = "Inventory Pro logo",
                    modifier = Modifier.size(size * 0.68f)
                )
            }
        }
    } else {
        Image(
            painter = painterResource(id = R.drawable.ic_brand_emblem),
            contentDescription = "Inventory Pro logo",
            modifier = modifier.size(size)
        )
    }
}

/**
 * Animated Compose splash screen shown once per cold start while the Room
 * database and preferences finish initializing.
 */
@Composable
fun AnimatedSplashScreen(
    isAppReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }
    var minDelayElapsed by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_loader")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )
    val barProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bar_progress"
    )

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        logoScale.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(220L)
        textAlpha.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(220L)
        textOffsetY.animateTo(0f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(1350L)
        minDelayElapsed = true
    }

    LaunchedEffect(minDelayElapsed, isAppReady) {
        if (minDelayElapsed && isAppReady) {
            onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(SplashEmeraldTop, Color(0xFF005A4F), SplashEmeraldBottom)
                )
            )
    ) {
        // Subtle translucent geometric glass highlights
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SplashMintGlow.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                    radius = size.minDimension * 0.52f * glowPulse
                ),
                center = Offset(size.width * 0.5f, size.height * 0.44f),
                radius = size.minDimension * 0.52f * glowPulse
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.92f, size.height * 0.10f)
            )
            drawCircle(
                color = SplashMintAccent.copy(alpha = 0.06f),
                radius = size.minDimension * 0.34f,
                center = Offset(size.width * 0.06f, size.height * 0.88f)
            )
        }

        // Centered brand emblem + title
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(134.dp)
                        .scale(glowPulse)
                        .clip(CircleShape)
                        .background(SplashMintGlow.copy(alpha = 0.14f))
                )
                InventoryProEmblem(
                    size = 104.dp,
                    cornerRadius = 28.dp,
                    modifier = Modifier
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(textAlpha.value)
                    .graphicsLayer { translationY = textOffsetY.value }
            ) {
                Text(
                    text = "Inventory Pro",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SplashMintAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = SplashMintAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Minimal thin animated loading indicator near the bottom
            Canvas(
                modifier = Modifier
                    .width(128.dp)
                    .height(4.dp)
                    .padding(horizontal = 2.dp)
                    .alpha(textAlpha.value)
            ) {
                val trackY = size.height / 2f
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(0f, trackY),
                    end = Offset(size.width, trackY),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round
                )
                val segWidth = size.width * 0.38f
                val startX = (barProgress * size.width).coerceIn(0f, size.width)
                val endX = (barProgress * size.width + segWidth).coerceIn(0f, size.width)
                if (endX > startX) {
                    drawLine(
                        color = SplashMintAccent,
                        start = Offset(startX, trackY),
                        end = Offset(endX, trackY),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}
