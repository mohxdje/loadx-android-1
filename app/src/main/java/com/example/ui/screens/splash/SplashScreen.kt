package com.example.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.AuthenticatedSession
import com.example.ui.AuthSessionState
import com.example.ui.theme.DeepBrandNavy
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxDarkPrimary
import com.example.ui.theme.LoadxLightPrimary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    isPreferencesLoaded: Boolean,
    onboardingCompleted: Boolean,
    sessionState: AuthSessionState,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToVerification: () -> Unit,
    onNavigateToAuthenticatedHome: () -> Unit,
    onNavigateToDriverDashboard: () -> Unit,
    onNavigateToMerchantDashboard: () -> Unit,
    onNavigateToCustomerDashboard: () -> Unit,
    onNavigateToAdminDashboard: () -> Unit
) {
    val logoScale = remember { Animatable(0.76f) }
    val contentAlpha = remember { Animatable(0f) }
    var minimumDelayElapsed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    LaunchedEffect(Unit) {
        contentAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(Unit) {
        delay(1450L)
        minimumDelayElapsed = true
    }

    LaunchedEffect(isPreferencesLoaded, minimumDelayElapsed, onboardingCompleted, sessionState) {
        if (isPreferencesLoaded && minimumDelayElapsed && sessionState !is AuthSessionState.Loading) {
            if (!onboardingCompleted) {
                onNavigateToOnboarding()
            } else {
                when (sessionState) {
                    AuthSessionState.Unauthenticated -> onNavigateToLogin()
                    is AuthSessionState.PendingVerification -> onNavigateToVerification()
                    is AuthSessionState.Authenticated -> {
                        when (val authSession = sessionState.session) {
                            is AuthenticatedSession.ExecutiveAdmin -> onNavigateToAdminDashboard()
                            is AuthenticatedSession.StandardUser -> {
                                val profile = authSession.profile
                                when {
                                    authSession.emailVerified &&
                                        profile?.resolvedAccountType() == AccountType.DRIVER &&
                                        profile.resolvedAccountStatus() == AccountStatus.ACTIVE ->
                                        onNavigateToDriverDashboard()

                                    authSession.emailVerified &&
                                        profile?.resolvedAccountType() == AccountType.MERCHANT &&
                                        profile.resolvedAccountStatus() == AccountStatus.ACTIVE ->
                                        onNavigateToMerchantDashboard()

                                    authSession.emailVerified &&
                                        profile?.resolvedAccountType() == AccountType.CUSTOMER &&
                                        profile.resolvedAccountStatus() == AccountStatus.ACTIVE ->
                                        onNavigateToCustomerDashboard()

                                    else -> onNavigateToAuthenticatedHome()
                                }
                            }
                        }
                    }
                    AuthSessionState.Loading -> Unit
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        DeepBrandNavy,
                        Color(0xFF040B16),
                        Color(0xFF000000)
                    )
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            LoadxLightPrimary.copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.2f, size.height * 0.22f),
                        radius = size.minDimension * 0.75f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            LoadxAccentOrange.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.78f),
                        radius = size.minDimension * 0.65f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("splash_screen")
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
                .alpha(contentAlpha.value),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, LoadxDarkPrimary.copy(alpha = 0.35f))
        ) {
            Text(
                text = stringResource(R.string.brand_badge_dz),
                style = MaterialTheme.typography.labelMedium,
                color = LoadxDarkPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 480.dp)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .size(116.dp)
                    .scale(logoScale.value),
                shape = RoundedCornerShape(30.dp),
                color = DeepBrandNavy,
                border = BorderStroke(1.5.dp, LoadxDarkPrimary.copy(alpha = 0.45f)),
                shadowElevation = 16.dp
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_loadx_mark_1796488236372),
                    contentDescription = stringResource(R.string.cd_loadx_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(6.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                        append("LOAD")
                    }
                    withStyle(
                        SpanStyle(
                            color = LoadxAccentOrange,
                            fontWeight = FontWeight.ExtraBold
                        )
                    ) {
                        append("X")
                    }
                },
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 46.sp,
                    letterSpacing = 3.sp
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(LoadxDarkPrimary)
                )
                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.titleLarge,
                    color = LoadxDarkPrimary,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(LoadxAccentOrange)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.splash_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth(0.58f)
                    .height(4.dp)
                    .clip(CircleShape),
                color = LoadxAccentOrange,
                trackColor = Color.White.copy(alpha = 0.14f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.splash_loading),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF94A3B8)
            )
        }
    }
}
