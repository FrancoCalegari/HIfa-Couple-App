package com.example.hifa.franco.calegari.ui.screens.hub

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
data class KamasutraRarityVisuals(
    val key: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
    val glowAlpha: Float,
    val badgeContainerLight: Color,
    val badgeContentLight: Color,
    val badgeContainerDark: Color,
    val badgeContentDark: Color
) {
    fun badgeContainer(isDark: Boolean): Color = if (isDark) badgeContainerDark else badgeContainerLight
    fun badgeContent(isDark: Boolean): Color = if (isDark) badgeContentDark else badgeContentLight
}

fun kamasutraRarityVisuals(rarity: String): KamasutraRarityVisuals = when (rarity.lowercase()) {
    "rare" -> KamasutraRarityVisuals(
        key = "rare",
        label = "Raro",
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFF7DD3FC),
        glowAlpha = 0.22f,
        badgeContainerLight = Color(0xFFE0F2FE),
        badgeContentLight = Color(0xFF075985),
        badgeContainerDark = Color(0xFF0C4A6E),
        badgeContentDark = Color(0xFFBAE6FD)
    )

    "epic" -> KamasutraRarityVisuals(
        key = "epic",
        label = "Épico",
        primary = Color(0xFFA855F7),
        secondary = Color(0xFFD8B4FE),
        glowAlpha = 0.26f,
        badgeContainerLight = Color(0xFFF3E8FF),
        badgeContentLight = Color(0xFF6B21A8),
        badgeContainerDark = Color(0xFF4C1D95),
        badgeContentDark = Color(0xFFE9D5FF)
    )

    "legendary" -> KamasutraRarityVisuals(
        key = "legendary",
        label = "Legendario",
        primary = Color(0xFFF59E0B),
        secondary = Color(0xFFFDE68A),
        glowAlpha = 0.30f,
        badgeContainerLight = Color(0xFFFEF3C7),
        badgeContentLight = Color(0xFF92400E),
        badgeContainerDark = Color(0xFF78350F),
        badgeContentDark = Color(0xFFFEF08A)
    )

    else -> KamasutraRarityVisuals(
        key = "common",
        label = "Común",
        primary = Color(0xFF64748B),
        secondary = Color(0xFF94A3B8),
        glowAlpha = 0.16f,
        badgeContainerLight = Color(0xFFF1F5F9),
        badgeContentLight = Color(0xFF334155),
        badgeContainerDark = Color(0xFF334155),
        badgeContentDark = Color(0xFFE2E8F0)
    )
}

@Composable
fun isHifaDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

private const val VIEW_W = 220f
private const val VIEW_H = 150f

/**
 * Renderiza la ilustración artística minimalista de cualquiera de las 20 posturas del Kamasutra
 * directamente sobre Canvas usando drawWithCache (sin asignaciones de Path/Brush por frame).
 */
@Composable
fun KamasutraPoseIllustration(
    poseKey: String,
    rarity: String,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val visuals = kamasutraRarityVisuals(rarity)
    val isDark = isHifaDarkSurface()
    val baseLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (locked) 0.16f else 0.26f)
    val p1 = when {
        locked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        rarity.lowercase() == "common" && isDark -> Color(0xFF94A3B8)
        else -> visuals.primary
    }
    val p2 = when {
        locked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
        rarity.lowercase() == "common" && !isDark -> Color(0xFF94A3B8)
        rarity.lowercase() == "common" && isDark -> Color(0xFFCBD5E1)
        rarity.lowercase() == "legendary" && !isDark -> Color(0xFFD97706)
        else -> visuals.secondary
    }
    val glowColor = if (locked) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
    } else {
        visuals.primary.copy(alpha = visuals.glowAlpha)
    }

    Spacer(
        modifier = modifier
            .aspectRatio(VIEW_W / VIEW_H)
            .drawWithCache {
                val scale = min(size.width / VIEW_W, size.height / VIEW_H)
                val ox = (size.width - VIEW_W * scale) / 2f
                val oy = (size.height - VIEW_H * scale) / 2f

                fun sx(x: Float) = ox + x * scale
                fun sy(y: Float) = oy + y * scale

                val auraCenter = Offset(sx(110f), sy(84f))
                val auraRadius = 86f * scale
                val auraBrush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = auraCenter,
                    radius = auraRadius.coerceAtLeast(1f)
                )

                val bodyStroke = Stroke(
                    width = 9f * scale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val propStrokeThin = Stroke(
                    width = 3f * scale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val propStrokeMedium = Stroke(
                    width = 4f * scale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )

                val spec = buildPoseVectorSpec(poseKey, ::sx, ::sy, scale)

                onDrawBehind {
                    drawOval(
                        brush = auraBrush,
                        topLeft = Offset(sx(22f), sy(30f)),
                        size = Size(176f * scale, 108f * scale)
                    )

                    spec.heartPath?.let { heart ->
                        drawPath(path = heart, color = p2.copy(alpha = if (locked) 0.14f else 0.30f))
                    }

                    spec.propLines.forEach { (start, end, isMedium) ->
                        drawLine(
                            color = baseLineColor,
                            start = start,
                            end = end,
                            strokeWidth = (if (isMedium) 4f else 3f) * scale,
                            cap = StrokeCap.Round
                        )
                    }
                    spec.propPaths.forEach { (path, isMedium) ->
                        drawPath(
                            path = path,
                            color = baseLineColor,
                            style = if (isMedium) propStrokeMedium else propStrokeThin
                        )
                    }

                    spec.figures.forEach { fig ->
                        val color = if (fig.useSecondary) p2 else p1
                        drawCircle(
                            color = color,
                            radius = fig.headRadius,
                            center = fig.headCenter
                        )
                        drawPath(
                            path = fig.bodyPath,
                            color = color,
                            style = bodyStroke
                        )
                    }
                }
            }
    )
}

private data class PoseFigure(
    val headCenter: Offset,
    val headRadius: Float,
    val bodyPath: Path,
    val useSecondary: Boolean
)

private data class PropLine(
    val start: Offset,
    val end: Offset,
    val isMedium: Boolean = false
)

private data class PropPath(
    val path: Path,
    val isMedium: Boolean = true
)

private data class PoseVectorSpec(
    val propLines: List<PropLine> = emptyList(),
    val propPaths: List<PropPath> = emptyList(),
    val figures: List<PoseFigure> = emptyList(),
    val heartPath: Path? = null
)

private fun buildPoseVectorSpec(
    poseKey: String,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
    scale: Float
): PoseVectorSpec {
    fun pt(x: Float, y: Float) = Offset(sx(x), sy(y))
    fun pathOf(block: Path.() -> Unit): Path = Path().apply(block)
    fun Path.m(x: Float, y: Float) = moveTo(sx(x), sy(y))
    fun Path.l(x: Float, y: Float) = lineTo(sx(x), sy(y))
    fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        cubicTo(sx(x1), sy(y1), sx(x2), sy(y2), sx(x3), sy(y3))

    fun fig(hx: Float, hy: Float, hr: Float, secondary: Boolean, block: Path.() -> Unit) =
        PoseFigure(
            headCenter = pt(hx, hy),
            headRadius = hr * scale,
            bodyPath = pathOf(block),
            useSecondary = secondary
        )

    fun floor(x1: Float = 22f, x2: Float = 198f, y: Float = 126f) =
        listOf(PropLine(pt(x1, y), pt(x2, y), isMedium = false))

    return when (poseKey) {
        "misionero_clasico" -> PoseVectorSpec(
            propLines = floor(26f, 194f),
            figures = listOf(
                fig(52f, 112f, 10f, false) { m(64f, 118f); l(128f, 118f); l(174f, 108f); l(184f, 118f) },
                fig(62f, 84f, 10f, true) { m(68f, 94f); l(126f, 104f); l(168f, 112f); m(84f, 96f); l(72f, 116f) }
            )
        )

        "presion_frontal" -> PoseVectorSpec(
            propLines = floor(24f, 196f),
            figures = listOf(
                fig(48f, 114f, 9.5f, false) { m(60f, 116f); l(178f, 118f) },
                fig(56f, 96f, 9.5f, true) { m(68f, 100f); l(172f, 108f) }
            )
        )

        "cuchara" -> PoseVectorSpec(
            propLines = floor(26f, 194f),
            figures = listOf(
                fig(66f, 86f, 10f, false) { m(68f, 98f); c(72f, 112f, 96f, 116f, 122f, 112f); l(162f, 118f); l(178f, 106f) },
                fig(88f, 76f, 10f, true) { m(90f, 88f); c(94f, 104f, 116f, 110f, 140f, 106f); l(174f, 114f) }
            )
        )

        "figura_reclinada" -> PoseVectorSpec(
            propLines = floor(24f, 196f),
            figures = listOf(
                fig(48f, 108f, 10f, false) {
                    m(60f, 114f); l(124f, 114f); l(178f, 118f)
                    m(124f, 114f); l(138f, 92f); l(156f, 108f)
                },
                fig(152f, 78f, 10f, true) { m(148f, 90f); l(122f, 106f); l(166f, 112f) }
            )
        )

        "union_rama" -> PoseVectorSpec(
            propLines = floor(26f, 194f),
            figures = listOf(
                fig(62f, 90f, 10f, false) { m(66f, 102f); l(116f, 112f); l(176f, 116f) },
                fig(94f, 78f, 10f, true) {
                    m(98f, 90f); l(132f, 106f); l(180f, 114f)
                    m(132f, 106f); l(112f, 78f); l(90f, 92f)
                }
            )
        )

        "silla_apasionada" -> PoseVectorSpec(
            propPaths = listOf(
                PropPath(pathOf { m(58f, 64f); l(58f, 126f); m(58f, 102f); l(110f, 102f); l(110f, 126f) })
            ),
            figures = listOf(
                fig(80f, 48f, 10f, false) {
                    m(78f, 60f); l(78f, 96f); l(112f, 96f); l(118f, 124f)
                    m(78f, 72f); l(106f, 78f)
                },
                fig(118f, 44f, 10f, true) {
                    m(118f, 56f); l(110f, 92f); l(82f, 98f)
                    m(116f, 66f); l(90f, 62f)
                }
            )
        )

        "flauta_sentada" -> PoseVectorSpec(
            propPaths = listOf(
                PropPath(pathOf { m(30f, 104f); l(126f, 104f); l(126f, 128f) })
            ),
            figures = listOf(
                fig(68f, 52f, 10f, false) { m(72f, 64f); l(80f, 96f); l(146f, 98f); l(178f, 118f) },
                fig(122f, 48f, 10f, true) { m(118f, 60f); l(102f, 92f); l(84f, 96f) }
            )
        )

        "congreso_vaca" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(46f, 96f, 9.5f, false) { m(56f, 102f); l(104f, 110f); l(158f, 96f) },
                fig(172f, 84f, 9.5f, true) { m(162f, 90f); l(114f, 108f); l(64f, 118f) }
            )
        )

        "cisne_elevado" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(48f, 112f, 10f, true) { m(60f, 116f); l(116f, 116f); l(142f, 66f); l(154f, 78f) },
                fig(152f, 54f, 10f, false) { m(148f, 66f); l(130f, 108f); l(158f, 122f) }
            )
        )

        "la_cascada" -> PoseVectorSpec(
            propPaths = listOf(
                PropPath(pathOf { m(24f, 94f); l(120f, 94f); l(120f, 128f) })
            ),
            figures = listOf(
                fig(52f, 78f, 10f, true) { m(64f, 84f); l(116f, 86f); l(138f, 66f) },
                fig(154f, 40f, 10f, false) { m(150f, 52f); l(134f, 86f); l(146f, 126f) }
            )
        )

        "el_cangrejo" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(48f, 112f, 10f, true) {
                    m(60f, 112f); l(108f, 92f); l(126f, 122f)
                    m(108f, 92f); l(82f, 68f)
                },
                fig(158f, 56f, 10f, false) { m(150f, 68f); l(122f, 92f); l(152f, 122f) }
            )
        )

        "la_v_abierta" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(48f, 112f, 10f, true) {
                    m(60f, 114f); l(114f, 114f); l(138f, 42f)
                    m(114f, 114f); l(156f, 56f)
                },
                fig(164f, 50f, 10f, false) { m(156f, 62f); l(132f, 106f); l(166f, 122f) }
            )
        )

        "el_arbol" -> PoseVectorSpec(
            propLines = listOf(
                PropLine(pt(42f, 20f), pt(42f, 128f), isMedium = true),
                PropLine(pt(30f, 128f), pt(184f, 128f), isMedium = false)
            ),
            figures = listOf(
                fig(72f, 40f, 10f, true) {
                    m(70f, 52f); l(66f, 86f); l(104f, 82f)
                    m(66f, 86f); l(82f, 96f)
                },
                fig(114f, 36f, 10f, false) {
                    m(112f, 48f); l(108f, 88f); l(112f, 126f)
                    m(108f, 62f); l(76f, 74f)
                }
            )
        )

        "puente_suspendido" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(46f, 110f, 10f, true) { m(56f, 108f); c(78f, 86f, 100f, 84f, 116f, 90f); l(134f, 122f) },
                fig(162f, 46f, 10f, false) {
                    m(154f, 58f); l(130f, 92f); l(162f, 122f)
                    m(148f, 70f); l(114f, 88f)
                }
            )
        )

        "el_arado" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(52f, 112f, 10f, true) { m(62f, 114f); l(112f, 104f); l(92f, 66f); l(54f, 74f) },
                fig(152f, 54f, 10f, false) { m(146f, 66f); l(122f, 104f); l(156f, 122f) }
            )
        )

        "la_mariposa" -> PoseVectorSpec(
            propPaths = listOf(
                PropPath(pathOf { m(22f, 96f); l(112f, 96f); l(112f, 128f) })
            ),
            figures = listOf(
                fig(48f, 80f, 10f, true) { m(60f, 86f); l(108f, 88f); c(122f, 72f, 134f, 74f, 134f, 94f) },
                fig(156f, 42f, 10f, false) { m(150f, 54f); l(132f, 90f); l(146f, 126f) }
            )
        )

        "la_tigresa" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(56f, 76f, 10f, true) {
                    m(62f, 88f); l(64f, 122f)
                    m(62f, 88f); c(82f, 94f, 102f, 88f, 118f, 82f); l(120f, 122f)
                },
                fig(148f, 46f, 10f, false) {
                    m(142f, 58f); l(124f, 88f); l(156f, 122f)
                    m(138f, 72f); l(114f, 82f)
                }
            )
        )

        "la_amazona" -> PoseVectorSpec(
            propLines = floor(22f, 198f),
            figures = listOf(
                fig(48f, 112f, 10f, false) { m(60f, 116f); l(178f, 116f) },
                fig(112f, 42f, 10f, true) {
                    m(112f, 54f); l(112f, 94f); l(92f, 114f)
                    m(112f, 94f); l(134f, 114f)
                    m(112f, 68f); l(136f, 82f)
                }
            )
        )

        "loto_sagrado" -> PoseVectorSpec(
            propLines = floor(30f, 190f),
            figures = listOf(
                fig(88f, 44f, 10f, false) {
                    m(88f, 56f); l(86f, 102f); l(124f, 116f)
                    m(86f, 102f); l(58f, 118f)
                },
                fig(128f, 42f, 10f, true) {
                    m(126f, 54f); l(116f, 96f); l(84f, 106f)
                    m(122f, 66f); l(94f, 64f)
                }
            )
        )

        "yab_yum" -> PoseVectorSpec(
            propLines = floor(30f, 190f),
            heartPath = pathOf {
                m(110f, 28f)
                c(104f, 20f, 92f, 22f, 92f, 31f)
                c(92f, 40f, 110f, 49f, 110f, 49f)
                c(110f, 49f, 128f, 40f, 128f, 31f)
                c(128f, 22f, 116f, 20f, 110f, 28f)
                close()
            },
            figures = listOf(
                fig(92f, 48f, 10f, false) {
                    m(92f, 60f); l(92f, 104f); l(126f, 116f)
                    m(92f, 104f); l(62f, 118f)
                    m(92f, 70f); l(122f, 72f)
                },
                fig(126f, 48f, 10f, true) {
                    m(124f, 60f); l(118f, 98f); l(88f, 106f)
                    m(122f, 70f); l(94f, 68f)
                }
            )
        )

        else -> PoseVectorSpec(
            propLines = floor(26f, 194f),
            figures = listOf(
                fig(52f, 112f, 10f, false) { m(64f, 118f); l(128f, 118f); l(174f, 108f); l(184f, 118f) },
                fig(62f, 84f, 10f, true) { m(68f, 94f); l(126f, 104f); l(168f, 112f); m(84f, 96f); l(72f, 116f) }
            )
        )
    }
}

// ==================== MODELO 3D DE DADO CON FÍSICAS Y EFECTOS ====================

internal data class Vec3(val x: Float, val y: Float, val z: Float)

private data class DieFaceSpec(
    val value: Int,
    val normal: Vec3,
    val uAxis: Vec3,
    val vAxis: Vec3,
    val pips: List<Pair<Float, Float>>
)

private val DIE_FACES_3D: List<DieFaceSpec> = listOf(
    DieFaceSpec(1, Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f), dicePipCoords3D(1)),
    DieFaceSpec(6, Vec3(0f, 0f, -1f), Vec3(-1f, 0f, 0f), Vec3(0f, 1f, 0f), dicePipCoords3D(6)),
    DieFaceSpec(2, Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), dicePipCoords3D(2)),
    DieFaceSpec(5, Vec3(0f, -1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), dicePipCoords3D(5)),
    DieFaceSpec(3, Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), Vec3(0f, 1f, 0f), dicePipCoords3D(3)),
    DieFaceSpec(4, Vec3(-1f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 1f, 0f), dicePipCoords3D(4))
)

private fun dicePipCoords3D(value: Int): List<Pair<Float, Float>> = when (value) {
    1 -> listOf(0f to 0f)
    2 -> listOf(-0.46f to 0.46f, 0.46f to -0.46f)
    3 -> listOf(-0.48f to 0.48f, 0f to 0f, 0.48f to -0.48f)
    4 -> listOf(-0.46f to 0.46f, 0.46f to 0.46f, -0.46f to -0.46f, 0.46f to -0.46f)
    5 -> listOf(-0.46f to 0.46f, 0.46f to 0.46f, 0f to 0f, -0.46f to -0.46f, 0.46f to -0.46f)
    else -> listOf(
        -0.46f to 0.50f, 0.46f to 0.50f,
        -0.46f to 0f, 0.46f to 0f,
        -0.46f to -0.50f, 0.46f to -0.50f
    )
}

internal object Dice3DMath {
    const val REST_VIEW_PITCH_DEG = 10f
    const val REST_VIEW_YAW_DEG = 10f

    /**
     * Devuelve (pitchDeg, yawDeg) tales que Rx(pitch) * Ry(yaw) orienta la cara `value`
     * exactamente de frente hacia la cámara (+Z).
     */
    fun targetAnglesForFace(value: Int): Pair<Float, Float> = when (value.coerceIn(1, 6)) {
        1 -> 0f to 0f
        2 -> 90f to 0f
        3 -> 0f to -90f
        4 -> 0f to 90f
        5 -> -90f to 0f
        else -> 0f to 180f
    }

    /**
     * Calcula el ángulo final manteniendo el mismo sentido de giro (`directionSign`: +1 o -1)
     * para evitar frenazos o cambios bruscos de dirección al aterrizar en la cara objetivo.
     */
    fun nextDirectionalAngle(
        currentDeg: Float,
        targetBaseDeg: Float,
        directionSign: Float,
        minExtraTurns: Int = 1
    ): Float {
        val normCurrent = ((currentDeg % 360f) + 360f) % 360f
        val normTarget = ((targetBaseDeg % 360f) + 360f) % 360f
        return if (directionSign >= 0f) {
            var delta = normTarget - normCurrent
            if (delta < 0f) delta += 360f
            currentDeg + delta + minExtraTurns * 360f
        } else {
            var delta = normCurrent - normTarget
            if (delta < 0f) delta += 360f
            currentDeg - delta - minExtraTurns * 360f
        }
    }

    fun rotate3D(
        v: Vec3,
        cosX: Float,
        sinX: Float,
        cosY: Float,
        sinY: Float,
        cosZ: Float,
        sinZ: Float
    ): Vec3 {
        // 1. Ry(yaw)
        val x1 = v.x * cosY + v.z * sinY
        val y1 = v.y
        val z1 = -v.x * sinY + v.z * cosY
        // 2. Rx(pitch)
        val x2 = x1
        val y2 = y1 * cosX - z1 * sinX
        val z2 = y1 * sinX + z1 * cosX
        // 3. Rz(roll)
        val x3 = x2 * cosZ - y2 * sinZ
        val y3 = x2 * sinZ + y2 * cosZ
        return Vec3(x3, y3, z2)
    }

    fun applyViewTilt(v: Vec3, cosVX: Float, sinVX: Float, cosVY: Float, sinVY: Float): Vec3 {
        // Rx(viewPitch) luego Ry(viewYaw)
        val y1 = v.y * cosVX - v.z * sinVX
        val z1 = v.y * sinVX + v.z * cosVX
        val x2 = v.x * cosVY + z1 * sinVY
        val z2 = -v.x * sinVY + z1 * cosVY
        return Vec3(x2, y1, z2)
    }

    /**
     * Devuelve el número de cara (1..6) cuya normal apunta más directamente de frente (+Z).
     */
    fun frontFaceValueForAngles(
        pitchDeg: Float,
        yawDeg: Float,
        rollDeg: Float = 0f,
        viewPitchDeg: Float = REST_VIEW_PITCH_DEG,
        viewYawDeg: Float = REST_VIEW_YAW_DEG
    ): Int {
        val px = (pitchDeg * PI / 180.0).toFloat()
        val py = (yawDeg * PI / 180.0).toFloat()
        val pz = (rollDeg * PI / 180.0).toFloat()
        val vx = (viewPitchDeg * PI / 180.0).toFloat()
        val vy = (viewYawDeg * PI / 180.0).toFloat()

        val cosX = cos(px); val sinX = sin(px)
        val cosY = cos(py); val sinY = sin(py)
        val cosZ = cos(pz); val sinZ = sin(pz)
        val cosVX = cos(vx); val sinVX = sin(vx)
        val cosVY = cos(vy); val sinVY = sin(vy)

        var bestFace = 1
        var bestZ = Float.NEGATIVE_INFINITY
        for (face in DIE_FACES_3D) {
            val r = rotate3D(face.normal, cosX, sinX, cosY, sinY, cosZ, sinZ)
            val tv = applyViewTilt(r, cosVX, sinVX, cosVY, sinVY)
            if (tv.z > bestZ) {
                bestZ = tv.z
                bestFace = face.value
            }
        }
        return bestFace
    }
}

/**
 * Dado 3D con físicas de gravedad, rebotes múltiples contra la mesa, squash & stretch,
 * desplazamiento lateral con fricción, proyección en perspectiva, iluminación Lambert + especular,
 * pips proyectados en 3D y orientación frontal garantizada sobre el número ganador.
 */
@Composable
fun KamasutraDiceCube(
    value: Int,
    rolling: Boolean,
    diceIndex: Int = 0,
    size: Dp = 116.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val safeValue = value.coerceIn(1, 6)
    val initialAngles = remember(safeValue) { Dice3DMath.targetAnglesForFace(safeValue) }

    val pitchAnim = remember { Animatable(initialAngles.first) }
    val yawAnim = remember { Animatable(initialAngles.second) }
    val rollAnim = remember { Animatable(0f) }

    // Estados físicos leídos exclusivamente en fase Draw (0 recomposiciones por frame)
    val liftY = remember { mutableFloatStateOf(0f) }       // altura sobre la mesa [0..1.35]
    val driftX = remember { mutableFloatStateOf(0f) }      // desplazamiento lateral [-0.22..0.22]
    val squashX = remember { mutableFloatStateOf(1f) }     // deformación elástica X al rebotar
    val squashY = remember { mutableFloatStateOf(1f) }     // deformación elástica Y al rebotar
    val spinPhase = remember { mutableFloatStateOf(0f) }
    val impactAnim = remember { Animatable(1f) }
    val wasRolling = remember { mutableStateOf(false) }

    // Guardar el último sentido de giro para aterrizar sin invertir dirección
    val dir = if (diceIndex % 2 == 0) 1f else -1f

    LaunchedEffect(rolling, safeValue) {
        if (rolling) {
            wasRolling.value = true
            var posY = 0.05f
            var velY = 5.4f + (diceIndex % 2) * 0.55f
            var posX = 0f
            var velX = 1.15f * dir
            val gravity = -19.5f
            var pitchSpeed = 620f * dir
            var yawSpeed = -780f * dir
            val rollSpeed = 430f * dir
            var lastNanos = 0L
            var elapsed = 0f

            while (true) {
                var dt = 0.016f
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                        elapsed += dt
                        spinPhase.floatValue = elapsed
                    }
                    lastNanos = frameNanos
                }

                // Integración física vertical con gravedad y rebotes en mesa (y = 0)
                velY += gravity * dt
                posY += velY * dt
                if (posY <= 0f) {
                    posY = 0f
                    // Rebote elástico energético mientras espera respuesta del servidor
                    velY = (4.6f + 0.6f * sin(elapsed * 7f + diceIndex)).coerceAtLeast(3.8f)
                    // Micro-compresión en impacto (squash)
                    squashX.floatValue = 1.13f
                    squashY.floatValue = 0.87f
                    // Pequeño cambio de impulso lateral al tocar la mesa
                    velX = -velX * 0.9f
                    // Ligero impulso angular adicional al golpear
                    pitchSpeed = (pitchSpeed * 0.96f).coerceIn(-860f, 860f)
                    yawSpeed = (yawSpeed * 0.98f).coerceIn(-920f, 920f)
                } else {
                    // Recuperación elástica hacia stretch suave en vuelo
                    val stretch = (velY / 18f).coerceIn(-0.07f, 0.08f)
                    val targetSx = 1f - stretch * 0.6f
                    val targetSy = 1f + stretch
                    squashX.floatValue += (targetSx - squashX.floatValue) * (dt * 14f).coerceAtMost(1f)
                    squashY.floatValue += (targetSy - squashY.floatValue) * (dt * 14f).coerceAtMost(1f)
                }

                // Movimiento lateral dentro de la bandeja con rebote en paredes suaves
                posX += velX * dt
                if (posX > 0.16f) {
                    posX = 0.16f
                    velX = -kotlin.math.abs(velX)
                } else if (posX < -0.16f) {
                    posX = -0.16f
                    velX = kotlin.math.abs(velX)
                }

                liftY.floatValue = posY.coerceIn(0f, 1.35f)
                driftX.floatValue = posX

                pitchAnim.snapTo(pitchAnim.value + pitchSpeed * dt)
                yawAnim.snapTo(yawAnim.value + yawSpeed * dt)
                rollAnim.snapTo(rollAnim.value + rollSpeed * dt)
            }
        } else {
            val (targetPitchBase, targetYawBase) = Dice3DMath.targetAnglesForFace(safeValue)
            if (wasRolling.value) {
                wasRolling.value = false
                val targetPitch = Dice3DMath.nextDirectionalAngle(
                    currentDeg = pitchAnim.value,
                    targetBaseDeg = targetPitchBase,
                    directionSign = dir,
                    minExtraTurns = 1
                )
                val targetYaw = Dice3DMath.nextDirectionalAngle(
                    currentDeg = yawAnim.value,
                    targetBaseDeg = targetYawBase,
                    directionSign = -dir,
                    minExtraTurns = 1
                )
                val targetRoll = Dice3DMath.nextDirectionalAngle(
                    currentDeg = rollAnim.value,
                    targetBaseDeg = 0f,
                    directionSign = dir,
                    minExtraTurns = 0
                )

                coroutineScope {
                    // 1. Física de caída con rebotes reales amortiguados + squash & stretch + fricción lateral
                    launch {
                        var py = liftY.floatValue.coerceAtLeast(0.55f)
                        var vy = -1.2f
                        var px = driftX.floatValue
                        val g = -24.5f
                        var bounces = 0
                        var lastNs = 0L

                        while (bounces < 3) {
                            var dt = 0.016f
                            withFrameNanos { ns ->
                                if (lastNs != 0L) {
                                    dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                                }
                                lastNs = ns
                            }

                            vy += g * dt
                            py += vy * dt
                            // Fricción lateral regresando al centro de la bandeja
                            px *= (1f - (dt * 7.5f).coerceAtMost(0.4f))

                            if (py <= 0f) {
                                py = 0f
                                bounces++
                                val restitution = when (bounces) {
                                    1 -> 0.50f
                                    2 -> 0.28f
                                    else -> 0.0f
                                }
                                val impactStrength = (kotlin.math.abs(vy) / 8f).coerceIn(0.18f, 1f)
                                squashX.floatValue = 1f + 0.14f * impactStrength
                                squashY.floatValue = 1f - 0.14f * impactStrength

                                if (bounces == 1) {
                                    launch {
                                        impactAnim.snapTo(0f)
                                        impactAnim.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                                vy = if (restitution > 0f) kotlin.math.abs(vy) * restitution else 0f
                                if (bounces >= 3) break
                            } else {
                                squashX.floatValue += (1f - squashX.floatValue) * (dt * 14f).coerceAtMost(1f)
                                squashY.floatValue += (1f - squashY.floatValue) * (dt * 14f).coerceAtMost(1f)
                            }

                            liftY.floatValue = py.coerceIn(0f, 1.35f)
                            driftX.floatValue = px
                        }

                        // Asentamiento final limpio en reposo
                        liftY.floatValue = 0f
                        driftX.floatValue = 0f
                        repeat(10) {
                            withFrameNanos { }
                            squashX.floatValue += (1f - squashX.floatValue) * 0.35f
                            squashY.floatValue += (1f - squashY.floatValue) * 0.35f
                        }
                        squashX.floatValue = 1f
                        squashY.floatValue = 1f
                    }

                    // 2. Desaceleración rotacional suave con micro-rebote elástico hasta quedar DE FRENTE
                    launch {
                        pitchAnim.animateTo(
                            targetValue = targetPitch,
                            animationSpec = spring(
                                dampingRatio = 0.58f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }
                    launch {
                        yawAnim.animateTo(
                            targetValue = targetYaw,
                            animationSpec = spring(
                                dampingRatio = 0.58f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }
                    launch {
                        rollAnim.animateTo(
                            targetValue = targetRoll,
                            animationSpec = spring(
                                dampingRatio = 0.62f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }
                }
            } else {
                // Transición limpia en reposo (p. ej. al cargar historial o cambiar de 1D a 2D)
                liftY.floatValue = 0f
                driftX.floatValue = 0f
                squashX.floatValue = 1f
                squashY.floatValue = 1f
                coroutineScope {
                    launch {
                        pitchAnim.animateTo(
                            targetValue = targetPitchBase,
                            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        yawAnim.animateTo(
                            targetValue = targetYawBase,
                            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
                        )
                    }
                    launch { rollAnim.animateTo(0f, tween(durationMillis = 280)) }
                }
            }
        }
    }

    val isDark = isHifaDarkSurface()
    val faceLightColor = if (isDark) Color(0xFF3E3652) else Color(0xFFFFFFFF)
    val faceMidColor = if (isDark) Color(0xFF282236) else Color(0xFFF3EAF0)
    val faceShadowColor = if (isDark) Color(0xFF15111E) else Color(0xFFD2C3CE)
    val edgeColor = if (isDark) Color(0xFF5A4E75) else Color(0xFFCBB6C4)
    val pipFillColor = if (isDark) Color(0xFFF7F2FC) else Color(0xFF211824)
    val pipRecessColor = if (isDark) Color(0xFF100C18) else Color(0xFFB29FB0)

    val lightVec = remember {
        val lx = -0.34f
        val ly = 0.52f
        val lz = 0.78f
        val len = sqrt(lx * lx + ly * ly + lz * lz)
        Vec3(lx / len, ly / len, lz / len)
    }
    val halfVec = remember(lightVec) {
        val hx = lightVec.x
        val hy = lightVec.y
        val hz = lightVec.z + 1f
        val len = sqrt(hx * hx + hy * hy + hz * hz)
        Vec3(hx / len, hy / len, hz / len)
    }

    // Inclinación 3D sutil (~10°) para que la cara ganadora se lea DE FRENTE sin perder el volumen 3D
    val viewPitchRad = remember { (Dice3DMath.REST_VIEW_PITCH_DEG * PI / 180.0).toFloat() }
    val viewYawRad = remember(diceIndex) {
        ((if (diceIndex % 2 == 0) Dice3DMath.REST_VIEW_YAW_DEG else -Dice3DMath.REST_VIEW_YAW_DEG) * PI / 180.0).toFloat()
    }
    val cosVX = remember(viewPitchRad) { cos(viewPitchRad) }
    val sinVX = remember(viewPitchRad) { sin(viewPitchRad) }
    val cosVY = remember(viewYawRad) { cos(viewYawRad) }
    val sinVY = remember(viewYawRad) { sin(viewYawRad) }

    Canvas(
        modifier = Modifier
            .size(size)
            .semantics {
                contentDescription = "Dado 3D ${diceIndex + 1}, valor $safeValue"
            }
    ) {
        val pitchRad = (pitchAnim.value * PI / 180.0).toFloat()
        val yawRad = (yawAnim.value * PI / 180.0).toFloat()
        val rollRad = (rollAnim.value * PI / 180.0).toFloat()
        val lift = liftY.floatValue.coerceIn(0f, 1.35f)
        val dxPx = driftX.floatValue * this.size.width * 0.45f
        val sxScale = squashX.floatValue
        val syScale = squashY.floatValue
        val impact = impactAnim.value.coerceIn(0f, 1f)
        val phase = spinPhase.floatValue

        val cosX = cos(pitchRad)
        val sinX = sin(pitchRad)
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        val cosZ = cos(rollRad)
        val sinZ = sin(rollRad)

        val cx = this.size.width / 2f + dxPx
        val baseCy = this.size.height * 0.50f
        val cy = baseCy - lift * (this.size.height * 0.16f)
        val cubeHalfPx = min(this.size.width, this.size.height) * 0.265f
        val cameraDist = 4.8f

        fun transformPoint(p: Vec3): Vec3 {
            val r = Dice3DMath.rotate3D(p, cosX, sinX, cosY, sinY, cosZ, sinZ)
            return Dice3DMath.applyViewTilt(r, cosVX, sinVX, cosVY, sinVY)
        }

        fun project(v: Vec3): Offset {
            val scale = cubeHalfPx * (cameraDist / (cameraDist - v.z))
            return Offset(
                x = cx + v.x * scale * sxScale,
                y = cy - v.y * scale * syScale
            )
        }

        // 1. Sombra elíptica física sobre la mesa (se encoge y difumina al saltar)
        val shadowScale = (1f - lift * 0.34f).coerceIn(0.45f, 1.08f) * sxScale
        val shadowAlpha = (if (isDark) 0.52f else 0.24f) * (1f - lift * 0.48f).coerceIn(0.2f, 1f)
        val shadowW = this.size.width * 0.56f * shadowScale
        val shadowH = this.size.height * 0.12f * shadowScale
        val shadowCenterY = this.size.height * 0.87f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = shadowAlpha), Color.Transparent),
                center = Offset(cx, shadowCenterY),
                radius = (shadowW * 0.55f).coerceAtLeast(1f)
            ),
            topLeft = Offset(cx - shadowW / 2f, shadowCenterY - shadowH / 2f),
            size = Size(shadowW, shadowH)
        )

        // 2. Halo energético + estelas de velocidad + chispas orbitales al girar
        if (rolling) {
            val auraR = min(this.size.width, this.size.height) * 0.46f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = auraR.coerceAtLeast(1f)
                ),
                radius = auraR,
                center = Offset(cx, cy)
            )

            val arcRadius = min(this.size.width, this.size.height) * 0.41f
            val arcDeg = (phase * 520f * dir) % 360f
            drawArc(
                color = accentColor.copy(alpha = 0.58f),
                startAngle = arcDeg,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, cy - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor.copy(alpha = 0.34f),
                startAngle = arcDeg + 180f,
                sweepAngle = 58f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, cy - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            for (i in 0 until 6) {
                val theta = phase * 5.6f + i * (PI.toFloat() * 2f / 6f) + diceIndex
                val orbitR = arcRadius * (0.85f + 0.16f * sin(phase * 10f + i))
                val sx = cx + cos(theta) * orbitR
                val sy = cy + sin(theta) * orbitR * 0.72f
                drawCircle(
                    color = accentColor.copy(alpha = 0.78f),
                    radius = (2.4f + (i % 2) * 1.1f).dp.toPx() * 0.65f,
                    center = Offset(sx, sy)
                )
            }
        }

        // 3. Onda expansiva y chispas al rebotar y aterrizar sobre la mesa
        if (impact < 0.99f) {
            val inv = 1f - impact
            val waveR = this.size.width * (0.22f + impact * 0.30f)
            drawOval(
                color = accentColor.copy(alpha = inv * 0.70f),
                topLeft = Offset(cx - waveR, shadowCenterY - waveR * 0.26f),
                size = Size(waveR * 2f, waveR * 0.52f),
                style = Stroke(width = (3.2f * inv + 0.8f).dp.toPx())
            )
            for (i in 0 until 10) {
                val angle = i * (PI.toFloat() * 2f / 10f) + diceIndex * 0.35f
                val dist = this.size.width * (0.22f + impact * 0.28f)
                val px = cx + cos(angle) * dist
                val py = cy + sin(angle) * dist * 0.78f
                drawCircle(
                    color = accentColor.copy(alpha = inv * 0.88f),
                    radius = (2.8f * inv + 0.7f).dp.toPx() * 0.65f,
                    center = Offset(px, py)
                )
            }
        }

        // 4. Caras visibles del cubo 3D ordenadas de atrás hacia adelante (Painter's algorithm)
        data class RenderedFace(
            val spec: DieFaceSpec,
            val normalView: Vec3,
            val avgZ: Float,
            val outerPts: List<Offset>,
            val innerPts: List<Offset>
        )

        val visibleFaces = ArrayList<RenderedFace>(3)
        for (face in DIE_FACES_3D) {
            val nView = transformPoint(face.normal)
            if (nView.z <= -0.02f) continue

            val outerCorners = buildBeveledFacePoints(face, extent = 1.0f, chamfer = 0.84f)
            val innerCorners = buildBeveledFacePoints(face, extent = 0.90f, chamfer = 0.74f)

            var zSum = 0f
            val projectedOuter = ArrayList<Offset>(outerCorners.size)
            for (c in outerCorners) {
                val tv = transformPoint(c)
                zSum += tv.z
                projectedOuter.add(project(tv))
            }
            val projectedInner = ArrayList<Offset>(innerCorners.size)
            for (c in innerCorners) {
                projectedInner.add(project(transformPoint(c)))
            }

            visibleFaces.add(
                RenderedFace(
                    spec = face,
                    normalView = nView,
                    avgZ = zSum / outerCorners.size,
                    outerPts = projectedOuter,
                    innerPts = projectedInner
                )
            )
        }
        visibleFaces.sortBy { it.avgZ }
        val dominantFrontFace = visibleFaces.maxByOrNull { it.normalView.z }?.spec?.value

        // 5. Dibujar cada cara con sombreado Lambert, brillo especular y realce de cara frontal ganadora
        for (rf in visibleFaces) {
            val n = rf.normalView
            val isFrontWinner = !rolling && rf.spec.value == dominantFrontFace && n.z > 0.85f
            val ndl = max(0f, n.x * lightVec.x + n.y * lightVec.y + n.z * lightVec.z)
            val ndh = max(0f, n.x * halfVec.x + n.y * halfVec.y + n.z * halfVec.z)
            val specular = ndh.pow(14f) * (if (isDark) 0.28f else 0.34f)

            // Las caras laterales quedan ligeramente más oscuras para que la cara frontal resalte de inmediato
            val sideAttenuation = if (isFrontWinner) 1.0f else 0.84f
            val effectiveLight = (ndl * sideAttenuation).coerceIn(0f, 1f)

            val shadedBody = if (effectiveLight < 0.55f) {
                lerp(faceShadowColor, faceMidColor, (effectiveLight / 0.55f).coerceIn(0f, 1f))
            } else {
                lerp(faceMidColor, faceLightColor, ((effectiveLight - 0.55f) / 0.45f).coerceIn(0f, 1f))
            }
            val litFace = lerp(shadedBody, Color.White, specular.coerceIn(0f, 0.45f))

            val bevelTint = when {
                rolling -> lerp(edgeColor, accentColor, 0.48f)
                isFrontWinner -> lerp(edgeColor, accentColor, 0.62f)
                else -> edgeColor
            }

            val outerPath = polygonPath(rf.outerPts)
            drawPath(path = outerPath, color = shadedBody)
            drawPath(
                path = outerPath,
                color = bevelTint,
                style = Stroke(
                    width = (if (isFrontWinner) 2.0f else 1.4f).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            val innerPath = polygonPath(rf.innerPts)
            drawPath(path = innerPath, color = litFace)

            // Pips 3D reales proyectados en perspectiva sobre el plano (u, v) de esta cara
            val isAccentPip = rf.spec.value == 1
            val pipRadius3D = if (isAccentPip) 0.205f else 0.15f
            val pipAlpha = if (isFrontWinner || rolling) 1f else 0.62f
            val pipColor = (if (isAccentPip) accentColor else pipFillColor).copy(alpha = pipAlpha)

            for ((pu, pv) in rf.spec.pips) {
                val recessPath = projectedPipPath(
                    face = rf.spec,
                    pu = pu,
                    pv = pv,
                    radius = pipRadius3D * 1.12f,
                    offsetAlongNormal = 1.005f,
                    transform = ::transformPoint,
                    project = ::project
                )
                drawPath(path = recessPath, color = pipRecessColor.copy(alpha = 0.50f * pipAlpha))

                val pipPath = projectedPipPath(
                    face = rf.spec,
                    pu = pu,
                    pv = pv,
                    radius = pipRadius3D,
                    offsetAlongNormal = 1.012f,
                    transform = ::transformPoint,
                    project = ::project
                )
                drawPath(path = pipPath, color = pipColor)
            }
        }
    }
}

private fun buildBeveledFacePoints(
    face: DieFaceSpec,
    extent: Float,
    chamfer: Float
): List<Vec3> {
    val coords = listOf(
        -chamfer to extent,
        chamfer to extent,
        extent to chamfer,
        extent to -chamfer,
        chamfer to -extent,
        -chamfer to -extent,
        -extent to -chamfer,
        -extent to chamfer
    )
    return coords.map { (u, v) ->
        Vec3(
            x = face.normal.x + face.uAxis.x * u + face.vAxis.x * v,
            y = face.normal.y + face.uAxis.y * u + face.vAxis.y * v,
            z = face.normal.z + face.uAxis.z * u + face.vAxis.z * v
        )
    }
}

private fun polygonPath(points: List<Offset>): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        lineTo(points[i].x, points[i].y)
    }
    close()
}

private fun projectedPipPath(
    face: DieFaceSpec,
    pu: Float,
    pv: Float,
    radius: Float,
    offsetAlongNormal: Float,
    transform: (Vec3) -> Vec3,
    project: (Vec3) -> Offset
): Path {
    val segments = 12
    val path = Path()
    for (i in 0 until segments) {
        val a = (i * 2.0 * PI / segments).toFloat()
        val u = pu + cos(a) * radius
        val v = pv + sin(a) * radius
        val p3d = Vec3(
            x = face.normal.x * offsetAlongNormal + face.uAxis.x * u + face.vAxis.x * v,
            y = face.normal.y * offsetAlongNormal + face.uAxis.y * u + face.vAxis.y * v,
            z = face.normal.z * offsetAlongNormal + face.uAxis.z * u + face.vAxis.z * v
        )
        val pt = project(transform(p3d))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    return path
}

