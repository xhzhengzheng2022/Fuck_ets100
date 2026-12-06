package com.shuaiqiu.fuckets100.component.material

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 液态玻璃导航栏的单个条目。 */
internal data class LiquidNavItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

/** iOS 页签栏高度 49pt，Android 上按 58dp 落地，正好满足 48dp 触控底线。 */
private val BarHeight = 58.dp
private val BarCorner = 29.dp

/** 页签栏浮在内容之上，左右留出安全间距。 */
private val BarHorizontalInset = 16.dp
private val BarVerticalInset = 6.dp

private val IndicatorInset = 6.dp
private val IndicatorCorner = 23.dp

private val NavGlyph = 24.dp
private val NavLabelSize = 10.sp

/**
 * 液态玻璃页签栏（按 HIG「Materials → Liquid Glass」与「Tab bars」重做）。
 *
 * - 整条栏是一层 regular 材质：半透明表面 + 顶亮底暗的玻璃边 + 柔和投影，
 *   不叠加第二层玻璃，也不放大或扭曲内容；
 * - 选中态用强调色 + 一枚淡色指示胶囊，与 HIG「选中页签使用 accent 色」一致；
 * - 文案常显、四个页签、图标 24dp，满足页签栏的导航语义；
 * - 系统开启高对比文字时退化为不透明表面，保证可读性。
 */
@Composable
internal fun LiquidGlassBottomBar(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val context = LocalContext.current
    val selected = selectedIndex.coerceIn(0, items.lastIndex)

    val opaqueSurface = remember(context) {
        runCatching {
            Settings.Secure.getInt(
                context.contentResolver,
                "high_text_contrast_enabled",
                0,
            ) == 1
        }.getOrDefault(false)
    }

    val shape = RoundedCornerShape(BarCorner)
    val indicator = animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tabIndicator",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = BarHorizontalInset, vertical = BarVerticalInset)
            .height(BarHeight),
        contentAlignment = Alignment.Center,
    ) {
        val slotWidthPx = with(density) { maxWidth.toPx() } / items.size
        val indicatorInsetPx = with(density) { IndicatorInset.toPx() }
        val indicatorCornerPx = with(density) { IndicatorCorner.toPx() }
        val surfaceColor = if (opaqueSurface) {
            colors.surface
        } else {
            colors.surface.copy(alpha = 0.82f)
        }
        val rimBrush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (opaqueSurface) 0.30f else 0.55f),
            0.35f to Color.White.copy(alpha = 0.10f),
            1f to colors.outlineVariant.copy(alpha = 0.35f),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 14.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.16f),
                )
                .clip(shape)
                .background(surfaceColor)
                .border(width = 1.dp, brush = rimBrush, shape = shape),
        ) {
            // 选中指示：一层淡色标准材质，而不是第二块玻璃。
            Canvas(modifier = Modifier.fillMaxSize()) {
                val inset = indicatorInsetPx
                val left = (indicator.value + 0.5f) * slotWidthPx - (slotWidthPx - inset * 2f) / 2f
                drawRoundRect(
                    color = colors.primary.copy(alpha = 0.14f),
                    topLeft = Offset(left, inset),
                    size = Size(slotWidthPx - inset * 2f, size.height - inset * 2f),
                    cornerRadius = CornerRadius(indicatorCornerPx),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics { contentDescription = item.label }
                            .selectable(
                                selected = isSelected,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.icon,
                            contentDescription = null,
                            tint = if (isSelected) {
                                colors.primary
                            } else {
                                colors.onSurfaceVariant
                            },
                            modifier = Modifier
                                .size(NavGlyph)
                                .align(Alignment.Center)
                                .offset(y = (-6).dp),
                        )
                        Text(
                            text = item.label,
                            fontSize = NavLabelSize,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                            color = if (isSelected) {
                                colors.primary
                            } else {
                                colors.onSurfaceVariant
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 7.dp),
                        )
                    }
                }
            }
        }
    }
}
