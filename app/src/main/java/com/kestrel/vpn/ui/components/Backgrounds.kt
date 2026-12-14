package com.kestrel.vpn.ui.components
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kestrel.vpn.R
import com.kestrel.vpn.domain.model.ConnectionStatus
import com.kestrel.vpn.domain.model.ServerTier
import com.kestrel.vpn.ui.theme.KestrelAmber
import com.kestrel.vpn.ui.theme.KestrelEmerald
import com.kestrel.vpn.ui.theme.KestrelRose
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlin.math.sqrt
import kotlin.random.Random
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.wrapContentSize

@Composable
fun statusAccent(status: ConnectionStatus): Color = when (status) {
    ConnectionStatus.CONNECTED -> KestrelEmerald
    ConnectionStatus.CONNECTING,
    ConnectionStatus.FAILING_OVER -> KestrelAmber
    ConnectionStatus.ERROR -> KestrelRose
    ConnectionStatus.DISCONNECTED,
    ConnectionStatus.DISCONNECTING -> MaterialTheme.colorScheme.primary
}

@Composable
fun AuroraBackground(
    status: ConnectionStatus,
    modifier: Modifier = Modifier,
    particles: Boolean = false,
    offline: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val baseAccent = statusAccent(status)
    val accent by animateColorAsState(
        if (offline) com.kestrel.vpn.ui.theme.KestrelOfflineRed else baseAccent,
        tween(900),
        label = "aurora_accent"
    )
    // 0 -> 1 when the internet is gone: the whole background fades to deep red, and back.
    val redMix by animateFloatAsState(if (offline) 1f else 0f, tween(900), label = "aurora_offline")
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val reduce = LocalReduceEffects.current
    // Connecting / switching: wash the whole screen in the (yellow) status colour.
    val wash by animateFloatAsState(
        if (status == ConnectionStatus.CONNECTING || status == ConnectionStatus.FAILING_OVER || offline) 1f else 0f,
        tween(900),
        label = "aurora_wash"
    )
    // Read lazily inside the draw block so the animation only redraws this layer, never recomposes.
    val tState = rememberInfiniteTransition(label = "orbs").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbs_t"
    )
    // Film grain: fixed random specks, drawn once per frame at very low alpha (kills banding, adds richness).
    val grain = remember {
        val r = Random(7)
        List(900) { Offset(r.nextFloat(), r.nextFloat()) }
    }
    val hazeState = remember { HazeState() }
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(
                Brush.verticalGradient(
                    if (light) listOf(
                        androidx.compose.ui.graphics.lerp(Color(0xFFEAF0FF), Color(0xFFFFE3E6), redMix),
                        androidx.compose.ui.graphics.lerp(Color(0xFFF6F2FF), Color(0xFFFFEDEE), redMix),
                        androidx.compose.ui.graphics.lerp(Color(0xFFEAF6FF), Color(0xFFFFE9EB), redMix)
                    )
                    else listOf(
                        androidx.compose.ui.graphics.lerp(Color(0xFF0D1330), Color(0xFF2B0710), redMix),
                        androidx.compose.ui.graphics.lerp(Color(0xFF0A0F26), Color(0xFF1D050B), redMix),
                        androidx.compose.ui.graphics.lerp(Color(0xFF070B18), Color(0xFF110306), redMix)
                    )
                )
            )
                .drawBehind {
                val w = size.width
                val h = size.height
                val t = if (reduce) 0.5f else tState.value
                fun orb(c: Color, cx: Float, cy: Float, r: Float, a: Float) = drawRect(
                    Brush.radialGradient(
                        listOf(c.copy(alpha = a), c.copy(alpha = a * 0.35f), Color.Transparent),
                        Offset(cx, cy),
                        r
                    )
                )
                val k = if (light) 0.5f else 1f
                // One calm hue family around the status accent: no clashing colours, no hard bands.
                orb(accent, w * (0.30f + 0.20f * t), h * (0.22f + 0.03f * t), w * 1.05f, (0.22f + 0.22f * wash) * k)
                if (wash > 0.01f) orb(accent, w * 0.5f, h * 0.62f, w * 1.3f, 0.26f * wash * k)
                orb(Color(0xFF3B5BDB), w * (0.95f - 0.15f * t), h * (0.55f + 0.05f * t), w * 0.95f, 0.16f * k * (1f - 0.85f * redMix))
                orb(Color(0xFF5B4BC4), w * (0.05f + 0.10f * t), h * (0.85f - 0.04f * t), w * 0.9f, 0.12f * k * (1f - 0.85f * redMix))
                // faint concentric halos behind the radar
                val c = Offset(w / 2f, h * 0.30f)
                for (i in 1..4) {
                    drawCircle(
                        Color.White.copy(alpha = 0.0f),
                        radius = w * 0.28f * i,
                        center = c,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                    )
                }
            }
        ) {}
        if (!reduce) {
            // Own layer: the 900 grain specks are rasterised once instead of on every orb frame.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer()
                    .drawBehind {
                        val gc = if (light) Color.Black else Color.White
                        grain.forEach {
                            drawCircle(gc.copy(alpha = 0.05f), 0.8f, Offset(it.x * size.width, it.y * size.height))
                        }
                    }
            ) {}
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalHazeState provides (if (reduce) null else hazeState)) {
            content()
        }
    }
}

/** Drifting constellation: dots that link up when they come close. Purely decorative, no touch handling. */
@Composable
fun ParticleField(
    color: Color,
    modifier: Modifier = Modifier,
    count: Int = 36,
    speed: Float = 1f
) {
    // x, y in 0..1 and velocity in screen-heights per second, 4 floats per particle.
    val state = remember {
        FloatArray(count * 4).also { a ->
            val rnd = Random(7)
            for (i in 0 until count) {
                a[i * 4] = rnd.nextFloat()
                a[i * 4 + 1] = rnd.nextFloat()
                a[i * 4 + 2] = (rnd.nextFloat() - 0.5f) * 0.035f
                a[i * 4 + 3] = (rnd.nextFloat() - 0.5f) * 0.035f
            }
        }
    }
    val speedNow by rememberUpdatedState(speed)
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f) * speedNow
                    for (i in 0 until count) {
                        var x = state[i * 4] + state[i * 4 + 2] * dt
                        var y = state[i * 4 + 1] + state[i * 4 + 3] * dt
                        if (x < -0.05f) x = 1.05f else if (x > 1.05f) x = -0.05f
                        if (y < -0.05f) y = 1.05f else if (y > 1.05f) y = -0.05f
                        state[i * 4] = x
                        state[i * 4 + 1] = y
                    }
                }
                last = now
                tick = now
            }
        }
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val redraw = tick
        val w = size.width
        val h = size.height
        val link = 120.dp.toPx()
        val dot = 1.7.dp.toPx()
        for (i in 0 until count) {
            val xi = state[i * 4] * w
            val yi = state[i * 4 + 1] * h
            for (j in i + 1 until count) {
                val dx = xi - state[j * 4] * w
                val dy = yi - state[j * 4 + 1] * h
                val d = sqrt(dx * dx + dy * dy)
                if (d < link) {
                    drawLine(
                        color = color.copy(alpha = (1f - d / link) * 0.28f),
                        start = Offset(xi, yi),
                        end = Offset(state[j * 4] * w, state[j * 4 + 1] * h),
                        strokeWidth = 0.9.dp.toPx()
                    )
                }
            }
            drawCircle(color.copy(alpha = 0.5f), radius = dot, center = Offset(xi, yi))
        }
    }
}
