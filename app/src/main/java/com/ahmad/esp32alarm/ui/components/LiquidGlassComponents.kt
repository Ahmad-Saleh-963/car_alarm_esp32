package com.ahmad.esp32alarm.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ahmad.esp32alarm.ui.theme.MithaqTokens

enum class LiquidGlassProfile {
    UNIFIED_GLASS,
    CRYSTAL,
    COLOR_LIQUID,
    PEARL,
    DEEP,
    CLEAR_OPTICAL
}

@Composable
fun LiquidGlassBackgroundMesh(
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MithaqTokens.BaseBackground)
    ) {
        // Soft, smooth atmospheric liquid halos
        Box(
            modifier = Modifier
                .offset(x = (-40).dp, y = (-20).dp)
                .size(340.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MithaqTokens.AmbientBlue.copy(alpha = 0.28f),
                            MithaqTokens.AmbientCyan.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    )
                )
                .blur(85.dp)
        )

        Box(
            modifier = Modifier
                .offset(x = 180.dp, y = 80.dp)
                .size(360.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MithaqTokens.AmbientIndigo.copy(alpha = 0.25f),
                            MithaqTokens.AmbientPurple.copy(alpha = 0.20f),
                            Color.Transparent
                        )
                    )
                )
                .blur(90.dp)
        )

        Box(
            modifier = Modifier
                .offset(x = (-30).dp, y = 460.dp)
                .size(320.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MithaqTokens.AmbientCyan.copy(alpha = 0.22f),
                            MithaqTokens.AmbientRose.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .blur(85.dp)
        )

        Box(
            modifier = Modifier
                .offset(x = 160.dp, y = 640.dp)
                .size(320.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MithaqTokens.AmbientBlue.copy(alpha = 0.22f),
                            MithaqTokens.AmbientIndigo.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    )
                )
                .blur(85.dp)
        )

        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    profile: LiquidGlassProfile = LiquidGlassProfile.UNIFIED_GLASS,
    shape: Shape = RoundedCornerShape(MithaqTokens.CornerRadiusMedium),
    customBorderColor: Color? = null,
    elevation: Dp = MithaqTokens.ElevationLow,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val animatedScale by animateFloatAsState(
        targetValue = if (isPressed && (onClick != null || onLongClick != null) && enabled) 0.98f else 1f,
        animationSpec = tween(MithaqTokens.AnimDurationFast),
        label = "glassScale"
    )

    // Standardized translucent glass surface
    val surfaceColor = Color(0xFFFFFFFF).copy(alpha = 0.88f)

    val defaultBorder = BorderStroke(
        MithaqTokens.BorderWidthThin,
        Brush.verticalGradient(
            listOf(
                MithaqTokens.White.copy(alpha = 1f),
                MithaqTokens.SecondaryBlue.copy(alpha = 0.32f)
            )
        )
    )

    val finalBorder = if (customBorderColor != null) {
        BorderStroke(
            1.5.dp,
            Brush.verticalGradient(
                listOf(
                    MithaqTokens.White.copy(alpha = 0.98f),
                    customBorderColor.copy(alpha = 0.55f)
                )
            )
        )
    } else defaultBorder

    Surface(
        modifier = modifier
            .scale(animatedScale)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
                } else Modifier
            ),
        shape = shape,
        color = if (enabled) surfaceColor else surfaceColor.copy(alpha = 0.45f),
        border = finalBorder,
        shadowElevation = if (enabled) elevation else 0.dp
    ) {
        content()
    }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MithaqTokens.CornerRadiusMedium),
    backgroundColor: Color = Color(0xFFF8FAFC).copy(alpha = 0.65f),
    borderColor: Color = MithaqTokens.SpecularBorderTop,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(
                BorderStroke(
                    MithaqTokens.BorderWidthThin,
                    Brush.verticalGradient(
                        listOf(MithaqTokens.SpecularBorderTop, borderColor.copy(alpha = 0.35f))
                    )
                ),
                shape
            )
    ) {
        content()
    }
}
