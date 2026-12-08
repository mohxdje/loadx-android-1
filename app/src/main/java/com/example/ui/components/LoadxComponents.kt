package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.ThemeMode
import com.example.ui.theme.LocalLoadxColors

@Composable
fun LoadxBrandMark(
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
    showWordmark: Boolean = true,
    wordmarkColor: Color = MaterialTheme.colorScheme.onBackground
) {
    val loadxColors = LocalLoadxColors.current

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(iconSize),
            shape = RoundedCornerShape(12.dp),
            color = loadxColors.brandNavy,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shadowElevation = 2.dp
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_loadx_mark_1796488236372),
                contentDescription = stringResource(R.string.cd_loadx_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(2.dp).clip(RoundedCornerShape(10.dp))
            )
        }

        if (showWordmark) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = wordmarkColor, fontWeight = FontWeight.ExtraBold)) {
                        append("LOAD")
                    }
                    withStyle(
                        SpanStyle(
                            color = loadxColors.accentOrange,
                            fontWeight = FontWeight.ExtraBold
                        )
                    ) {
                        append("X")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    letterSpacing = 1.2.sp,
                    fontSize = 22.sp
                )
            )
        }
    }
}

@Composable
fun LanguageTogglePill(
    currentLanguage: AppLanguage,
    onToggleLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val targetLanguage = if (currentLanguage == AppLanguage.ARABIC) {
        AppLanguage.ENGLISH
    } else {
        AppLanguage.ARABIC
    }
    val label = if (currentLanguage == AppLanguage.ARABIC) "EN" else "العربية"

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable { onToggleLanguage(targetLanguage) }
            .testTag("language_toggle_pill"),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

@Composable
fun OnboardingStepIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier
) {
    val loadxColors = LocalLoadxColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (isSelected) 28.dp else 8.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "indicatorWidth"
            )
            val color by animateColorAsState(
                targetValue = if (isSelected) {
                    loadxColors.accentOrange
                } else {
                    MaterialTheme.colorScheme.outline
                },
                label = "indicatorColor"
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
fun ThemeSelectorRow(
    selectedTheme: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ThemeQuickChip(
            label = stringResource(R.string.prefs_theme_system),
            icon = Icons.Rounded.BrightnessAuto,
            selected = selectedTheme == ThemeMode.SYSTEM,
            onClick = { onSelectTheme(ThemeMode.SYSTEM) },
            modifier = Modifier
                .weight(1f)
                .testTag("theme_chip_system")
        )
        ThemeQuickChip(
            label = stringResource(R.string.prefs_theme_light),
            icon = Icons.Rounded.LightMode,
            selected = selectedTheme == ThemeMode.LIGHT,
            onClick = { onSelectTheme(ThemeMode.LIGHT) },
            modifier = Modifier
                .weight(1f)
                .testTag("theme_chip_light")
        )
        ThemeQuickChip(
            label = stringResource(R.string.prefs_theme_dark),
            icon = Icons.Rounded.DarkMode,
            selected = selectedTheme == ThemeMode.DARK,
            onClick = { onSelectTheme(ThemeMode.DARK) },
            modifier = Modifier
                .weight(1f)
                .testTag("theme_chip_dark")
        )
    }
}

@Composable
private fun ThemeQuickChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
