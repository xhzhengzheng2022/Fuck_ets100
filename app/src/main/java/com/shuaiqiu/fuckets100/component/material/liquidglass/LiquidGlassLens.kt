package com.shuaiqiu.fuckets100.component.material.liquidglass

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * 参考 Kyant0/AndroidLiquidGlass 的液态玻璃块。
 *
 * 整块内容先录进一个 [GraphicsLayer]，然后：
 * 1. 按玻璃块形状挖空后绘制一遍；
 * 2. 在挖空处把同一层按块中心放大，边缘挂上折射着色器（按住时叠加色散）；
 * 3. 最后盖半透明表面色、方向高光与内阴影，做出凸起的玻璃感。
 *
 * 因为缩放与折射都在绘制阶段完成，切换页签与拖动不会触发额外重组。
 */
@Composable
internal fun LiquidGlassSurface(
    thumbRect: () -> Rect,
    cornerRadius: Dp,
    contentScale: () -> Float,
    pressProgress: () -> Float,
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val dp = with(density) { 1.dp.toPx() }
    val layer = rememberGraphicsLayer()
    val glass = rememberGlassShaders()

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                if (size.width <= 0f || size.height <= 0f) {
                    drawContent()
                    return@drawWithContent
                }
                layer.record(
                    density = this,
                    layoutDirection = layoutDirection,
                    size = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                ) {
                    this@drawWithContent.drawContent()
                }

                val rect = thumbRect()
                if (!rect.isUsable()) {
                    drawLayer(layer)
                    return@drawWithContent
                }

                val path = roundedPath(rect, radiusPx)
                // 1. 玻璃块位置挖空，避免放大副本与原始内容重影。
                clipPath(path, clipOp = ClipOp.Difference) {
                    drawLayer(layer)
                }

                // 2. 放大 + 折射，都裁在玻璃块形状内。
                val progress = pressProgress().coerceIn(0f, 1f)
                layer.renderEffect = glass.lensEffect(rect, radiusPx, progress, dp)
                clipPath(path) {
                    val scale = contentScale()
                    withTransform({ scale(scale, scale, pivot = rect.center) }) {
                        drawLayer(layer)
                    }
                }
                layer.renderEffect = null

                // 3. 玻璃表面。
                drawThumbGlass(rect, radiusPx, glass, progress, dp)
            },
        content = {
            background()
            content()
        },
    )
}

private class GlassShaders(
    val lens: RuntimeShader?,
    val highlight: RuntimeShader?,
    val highlightPaint: Paint?,
) {
    val canRefract: Boolean get() = lens != null

    private var lastRect: Rect = Rect.Zero
    private var lastProgress: Float = -1f
    private var lastRadius: Float = -1f
    private var cache: RenderEffect? = null

    /** 折射效果按块形状与按压进度惰性重建，静止时不产生新对象。 */
    fun lensEffect(rect: Rect, radiusPx: Float, progress: Float, dp: Float): RenderEffect? {
        val shader = lens ?: return null
        if (lastRect == rect && lastProgress == progress && lastRadius == radiusPx) return cache

        shader.setFloatUniform("size", rect.width, rect.height)
        shader.setFloatUniform("offset", -rect.left, -rect.top)
        shader.setFloatUniform("cornerRadii", radiusPx, radiusPx, radiusPx, radiusPx)
        shader.setFloatUniform("refractionHeight", (6f + 12f * progress) * dp)
        shader.setFloatUniform("refractionAmount", -(5f + 11f * progress) * dp)
        shader.setFloatUniform("depthEffect", 0f)
        shader.setFloatUniform("chromaticAberration", 1f)

        cache = android.graphics.RenderEffect
            .createRuntimeShaderEffect(shader, "content")
            .asComposeRenderEffect()

        lastRect = rect
        lastProgress = progress
        lastRadius = radiusPx
        return cache
    }

    fun highlightUniforms(rect: Rect, radiusPx: Float) {
        highlight?.apply {
            setFloatUniform("size", rect.width, rect.height)
            setFloatUniform("cornerRadii", radiusPx, radiusPx, radiusPx, radiusPx)
            setFloatUniform("angle", 45f * (PI / 180f).toFloat())
            setFloatUniform("falloff", 1f)
        }
    }
}

@Composable
private fun rememberGlassShaders(): GlassShaders = remember {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@remember GlassShaders(null, null, null)
    }
    val highlight = RuntimeShader(LiquidGlassShaders.EdgeHighlight)
    GlassShaders(
        lens = RuntimeShader(LiquidGlassShaders.RefractionWithDispersion),
        highlight = highlight,
        highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = highlight
            xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        },
    )
}

private fun DrawScope.drawThumbGlass(
    rect: Rect,
    radiusPx: Float,
    glass: GlassShaders,
    progress: Float,
    dp: Float,
) {
    val corner = CornerRadius(radiusPx)
    val path = roundedPath(rect, radiusPx)

    // 半透明表面：按住时逐渐让位给折射内容。
    drawRoundRect(
        color = Color.White.copy(alpha = 0.10f * (1f - progress)),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = corner,
    )

    // 方向高光：只在按压时出现，模拟玻璃凸起后的反光。
    val shader = glass.highlight
    val paint = glass.highlightPaint
    if (shader != null && paint != null && progress > 0.01f) {
        glass.highlightUniforms(rect, radiusPx)
        paint.alpha = (255f * 0.75f * progress).roundToInt()
        clipPath(path) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val save = native.save()
                native.translate(rect.left, rect.top)
                native.drawRect(0f, 0f, rect.width, rect.height, paint)
                native.restoreToCount(save)
            }
        }
    }

    // 一圈细白边 + 底部内阴影，静止时也能看出这是一块玻璃。
    drawRoundRect(
        color = Color.White.copy(alpha = 0.55f - 0.25f * progress),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = corner,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = dp),
    )
    drawRoundRect(
        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
            0.72f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.07f),
            startY = rect.top,
            endY = rect.bottom,
        ),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = corner,
    )
}

private fun Rect.isUsable(): Boolean =
    width > 0f && height > 0f && !width.isNaN() && !height.isNaN()

private fun roundedPath(rect: Rect, radiusPx: Float): Path =
    Path().apply { addRoundRect(RoundRect(rect, CornerRadius(radiusPx))) }
