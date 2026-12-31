package com.caudal.emmanuelmx.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.ui.components.CaudalButton
import com.caudal.emmanuelmx.ui.components.CaudalButtonVariant
import com.caudal.emmanuelmx.ui.components.rememberCaudalHaptics
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.theme.CaudalMotion
import kotlinx.coroutines.launch

/**
 * Fase 1 / Tarea 1.3 + Fase 2 / Tarea 2.1: onboarding slides now use the
 * editorial vector illustrations (Fase 1) instead of generic Material icons.
 */
private data class OnboardingSlide(
    val illustration: CaudalIllustration,
    val title: String,
    val description: String
)

@Composable
fun OnboardingScreen(
    hasAccounts: Boolean,
    onCreateBasicAccounts: () -> Unit,
    onFinish: () -> Unit
) {
    val slides = listOf(
        OnboardingSlide(
            illustration = CaudalIllustration.ONBOARDING_WELCOME,
            title = stringResource(R.string.onboarding_slide1_title),
            description = stringResource(R.string.onboarding_slide1_desc)
        ),
        OnboardingSlide(
            illustration = CaudalIllustration.ONBOARDING_ORGANIZE,
            title = stringResource(R.string.onboarding_slide2_title),
            description = stringResource(R.string.onboarding_slide2_desc)
        ),
        OnboardingSlide(
            illustration = CaudalIllustration.ONBOARDING_GROW,
            title = stringResource(R.string.onboarding_slide3_title),
            description = stringResource(R.string.onboarding_slide3_desc)
        )
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val haptics = rememberCaudalHaptics()
    val reducedMotion = rememberReducedMotionEnabled()

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { haptics.tap(); onFinish() },
                        modifier = Modifier.testTag("onboarding_skip_btn")
                    ) {
                        Text(stringResource(R.string.onboarding_skip))
                    }
                }

                Spacer(Modifier.weight(0.6f))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { index ->
                    val slide = slides[index]
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Editorial vector illustration on a soft circular backdrop.
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(196.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            )
                            Image(
                                painter = painterResource(slide.illustration.resIdPublic()),
                                contentDescription = slide.illustration.description,
                                modifier = Modifier
                                    .size(172.dp)
                                    .semantics { contentDescription = slide.illustration.description }
                            )
                        }

                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading() }
                        )

                        Text(
                            text = slide.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                // Progress dots with animated active width.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(slides.size) { i ->
                        val active = pagerState.currentPage == i
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = tween(
                                if (reducedMotion) 0 else CaudalMotion.quickMs
                            ),
                            label = "dot_$i"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                if (pagerState.currentPage == slides.lastIndex) {
                    if (!hasAccounts) {
                        CaudalButton(
                            label = stringResource(R.string.onboarding_create_basic),
                            onClick = {
                                haptics.confirm()
                                onCreateBasicAccounts()
                                onFinish()
                            },
                            variant = CaudalButtonVariant.SECONDARY,
                            testTag = "onboarding_create_basic_btn",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    CaudalButton(
                        label = stringResource(R.string.onboarding_start),
                        onClick = {
                            haptics.confirm()
                            onFinish()
                        },
                        testTag = "onboarding_start_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    CaudalButton(
                        label = stringResource(R.string.onboarding_next),
                        onClick = {
                            haptics.tap()
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        testTag = "onboarding_next_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** Public indirection so this screen stays decoupled from the drawable mapping. */
private fun CaudalIllustration.resIdPublic(): Int = com.caudal.emmanuelmx.ui.components.illustrationRes(this)

