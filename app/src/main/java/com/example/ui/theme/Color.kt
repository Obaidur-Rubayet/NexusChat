package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Modern Clean (Material 3) — light palette
val SoftPastelBg = Color(0xFFF3F5FA)
val SoftPastelSurface = Color(0xFFFFFFFF)
val SoftPastelSurfaceElevated = Color(0xFFE9EEF7)
val SoftTileColor = Color(0xFF2563EB)
val SoftTileDarkShadow = Color(0xFF64748B)
val SoftTileHighlight = Color(0xFFFFFFFF)

// Brand Accents — messenger blue
val NexusCyan = Color(0xFF2F6BF5)
val NexusCyanDark = Color(0xFF1F55DB)
val NexusBlue = Color(0xFF3B82F6)
val NexusBlueDark = Color(0xFF1D4ED8)
val NexusPurple = Color(0xFF6366F1)

// Dark Palette — deep slate
val DarkBackground = Color(0xFF0B1220)
val DarkSurface = Color(0xFF111A2B)
val DarkSurfaceElevated = Color(0xFF1B2639)
val DarkOutline = Color(0xFF2F3D55)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)

// Light Palette
val LightBackground = SoftPastelBg
val LightSurface = SoftPastelSurface
val LightSurfaceElevated = Color(0xFFE9EEF7)
val LightOutline = Color(0xFFD8E0EC)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF64748B)
val LightPrimaryContainer = Color(0xFFDBEAFE)
val LightOnPrimaryContainer = Color(0xFF1E3A8A)
val DarkPrimary = Color(0xFF60A5FA)
val DarkOnPrimary = Color(0xFF0B1220)
val DarkPrimaryContainer = Color(0xFF1E3A8A)
val DarkOnPrimaryContainer = Color(0xFFDBEAFE)
val DarkSecondary = Color(0xFF7DD3FC)
val DarkOnSecondary = Color(0xFF082F49)

// Chat Bubbles
val BubbleOutgoing = Color(0xFF2563EB)
val BubbleIncomingDark = Color(0xFF1E293B)
val BubbleIncomingLight = Color(0xFFFFFFFF)

val StatusOnline = Color(0xFF22C55E)
val StatusOffline = Color(0xFF94A3B8)

val BrandGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF4F8BFF), Color(0xFF2563EB))
)

val CardDarkGradient = Brush.verticalGradient(
    colors = listOf(DarkSurfaceElevated, DarkSurface)
)

// Subtle clean borders & fills
val GlassBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFCBD5E1).copy(alpha = 0.55f),
        Color(0xFF94A3B8).copy(alpha = 0.30f)
    )
)

val GlassActiveBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF60A5FA).copy(alpha = 0.90f),
        Color(0xFF2563EB).copy(alpha = 0.75f)
    )
)

val SoftTileGradientBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF3B82F6),
        Color(0xFF2563EB)
    )
)

val SoftActiveTileGradientBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF2563EB),
        Color(0xFF1D4ED8)
    )
)

val GlassOutgoingBubbleBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF3B82F6),
        Color(0xFF2563EB)
    )
)

val GlassIncomingBubbleBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFF8FAFC)
    )
)

val SoftDarkIncomingBubbleBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF243149),
        Color(0xFF1B2639)
    )
)

/**
 * Clean Material 3 rounded icon button:
 * - Inactive: soft primary container fill with primary-tinted icon
 * - Active / custom colored: filled blue gradient (or custom color) with white icon
 */
@Composable
fun Soft3DIconTile(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tileSize: Dp = 42.dp,
    iconSize: Dp = 21.dp,
    cornerRadius: Dp = 13.dp,
    isActive: Boolean = false,
    customTileColor: Color? = null,
    iconTint: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    val resolvedTint = iconTint ?: when {
        isActive || customTileColor != null -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    val baseModifier = modifier
        .size(tileSize)
        .shadow(
            elevation = if (isActive) 4.dp else 1.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.12f),
            spotColor = Color.Black.copy(alpha = 0.18f)
        )
        .clip(shape)
        .then(
            when {
                customTileColor != null -> Modifier.background(customTileColor)
                isActive -> Modifier.background(SoftActiveTileGradientBrush)
                else -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
            }
        )
        .then(
            if (isActive && customTileColor == null) Modifier.border(1.dp, GlassActiveBorderBrush, shape)
            else Modifier
        )
        .then(
            if (onClick != null) Modifier.clickable { onClick() } else Modifier
        )

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = resolvedTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

fun Modifier.ambientGlassBackground(isDark: Boolean = false): Modifier = this.drawBehind {
    val w = size.width
    val h = size.height
    drawRect(color = if (isDark) DarkBackground else SoftPastelBg)
    drawRect(
        brush = Brush.verticalGradient(
            colors = if (isDark) listOf(Color(0xFF141F33), DarkBackground)
            else listOf(Color(0xFFF9FBFF), SoftPastelBg)
        )
    )

    // Subtle blue-tinted ambient glows
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                if (isDark) Color(0xFF1D4ED8).copy(alpha = 0.18f) else Color(0xFFBFDBFE).copy(alpha = 0.45f),
                Color.Transparent
            ),
            center = Offset(w * 0.12f, h * 0.06f),
            radius = w * 0.85f
        ),
        radius = w * 0.85f,
        center = Offset(w * 0.12f, h * 0.06f)
    )

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                if (isDark) Color(0xFF6366F1).copy(alpha = 0.10f) else Color(0xFFE0E7FF).copy(alpha = 0.55f),
                Color.Transparent
            ),
            center = Offset(w * 0.9f, h * 0.9f),
            radius = w * 0.75f
        ),
        radius = w * 0.75f,
        center = Offset(w * 0.9f, h * 0.9f)
    )
}
