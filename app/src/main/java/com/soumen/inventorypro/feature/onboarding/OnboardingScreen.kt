package com.soumen.inventorypro.feature.onboarding

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.localization.onboardingStringsFor
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.theme.AppThemeMode
import com.soumen.inventorypro.core.ui.theme.LocalGlassTokens
import kotlinx.coroutines.launch

private const val TOTAL_SLIDES = 6

@Composable
fun OnboardingScreen(
    appState: AppStateViewModel,
    isReplay: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config by appState.config.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val currentLanguage = AppLanguage.fromCode(config.languageCode)
    val currentTheme = AppThemeMode.fromName(config.themeModeName)
    val currentMode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL
    val strings = remember(currentLanguage) { onboardingStringsFor(currentLanguage) }
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { TOTAL_SLIDES })
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }

    val isFirstSlide = pagerState.currentPage == 0
    val isLastSlide = pagerState.currentPage == TOTAL_SLIDES - 1

    BackHandler {
        when {
            showLanguageDialog -> showLanguageDialog = false
            showExitConfirm -> showExitConfirm = false
            pagerState.currentPage > 0 -> scope.launch {
                pagerState.animateScrollToPage(pagerState.currentPage - 1)
            }
            isReplay -> onFinished()
            else -> showExitConfirm = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tokens.gradientTop, tokens.gradientBottom)
                )
            )
    ) {
        // Subtle ambient glass highlights
        val primaryGlow = MaterialTheme.colorScheme.primary
        val tertiaryGlow = MaterialTheme.colorScheme.tertiary
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = primaryGlow.copy(alpha = if (tokens.isDark) 0.14f else 0.08f),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.90f, size.height * 0.08f)
            )
            drawCircle(
                color = tertiaryGlow.copy(alpha = if (tokens.isDark) 0.12f else 0.07f),
                radius = size.minDimension * 0.36f,
                center = Offset(size.width * 0.08f, size.height * 0.85f)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: step badge + Skip button (slides 1-5)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.cardColor.copy(alpha = if (tokens.isDark) 0.72f else 0.88f),
                    border = BorderStroke(1.dp, tokens.borderColor)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / $TOTAL_SLIDES",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("onboarding_step_badge")
                    )
                }

                if (!isLastSlide) {
                    TextButton(
                        onClick = onFinished,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = strings.skip,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }

            // 6-Slide Interactive Walkthrough
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_pager")
            ) { page ->
                when (page) {
                    0 -> OnboardingWelcomeSlide(strings = strings)
                    1 -> OnboardingFeatureSlide(
                        title = strings.s2Title,
                        subtitle = strings.s2Subtitle,
                        heroContent = { StockHeroVisual() },
                        features = remember(strings) { slideTwoFeatures(strings) }
                    )
                    2 -> OnboardingFeatureSlide(
                        title = strings.s3Title,
                        subtitle = strings.s3Subtitle,
                        heroContent = { OrdersHeroVisual() },
                        features = remember(strings) { slideThreeFeatures(strings) }
                    )
                    3 -> OnboardingFeatureSlide(
                        title = strings.s4Title,
                        subtitle = strings.s4Subtitle,
                        heroContent = { AiOcrHeroVisual() },
                        features = remember(strings) { slideFourFeatures(strings) }
                    )
                    4 -> OnboardingFeatureSlide(
                        title = strings.s5Title,
                        subtitle = strings.s5Subtitle,
                        heroContent = { ReportsHeroVisual() },
                        features = remember(strings) { slideFiveFeatures(strings) }
                    )
                    else -> OnboardingQuickSetupSlide(
                        strings = strings,
                        currentLanguage = currentLanguage,
                        currentMode = currentMode,
                        currentTheme = currentTheme,
                        onOpenLanguagePicker = { showLanguageDialog = true },
                        onSelectMode = { appState.setActiveStoreMode(it) },
                        onSelectTheme = { appState.setThemeMode(it) }
                    )
                }
            }

            // Bottom bar: animated pill dots + Back / Next / Get Started
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = tokens.cardColor.copy(alpha = if (tokens.isDark) 0.85f else 0.94f),
                border = BorderStroke(1.dp, tokens.borderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Animated pill dot indicators
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(TOTAL_SLIDES) { index ->
                            val selected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (selected) 24.dp else 8.dp,
                                animationSpec = tween(250),
                                label = "dot_width"
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                },
                                animationSpec = tween(250),
                                label = "dot_color"
                            )
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(dotWidth)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isFirstSlide) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.back, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (isLastSlide) {
                            Button(
                                onClick = onFinished,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_get_started_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.getStarted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_next_button")
                            ) {
                                Text(
                                    text = strings.next,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        ProtectedModalDialog(
            title = strings.s6LanguageLabel,
            onDismiss = { showLanguageDialog = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showLanguageDialog = false }) {
                        Text("Close")
                    }
                }
            }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppLanguage.entries.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                appState.setLanguage(lang)
                                showLanguageDialog = false
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(
                            selected = lang == currentLanguage,
                            onClick = {
                                appState.setLanguage(lang)
                                showLanguageDialog = false
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lang.nativeName, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (lang.isRtl) "${lang.englishName} (RTL)" else lang.englishName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExitConfirm) {
        ProtectedConfirmDialog(
            title = strings.exitTitle,
            message = strings.exitMessage,
            confirmLabel = strings.exitConfirm,
            cancelLabel = strings.exitStay,
            onConfirm = {
                showExitConfirm = false
                (context as? Activity)?.finish()
            },
            onCancel = { showExitConfirm = false }
        )
    }
}
