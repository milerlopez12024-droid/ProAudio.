package com.proaudiorack.dsp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proaudiorack.dsp.engine.RackSkin

enum class SkinTextureKind {
    BRUSHED_ALUMINUM,
    WALNUT_VINTAGE,
    CARBON_WEAVE,
    CYBER_HOLO,
    CAR_SPL,
    GOLD_PIANO,
    TACTICAL_STENCIL,
    CRYSTAL_GLASS,
    SYNTHWAVE_84,
    DAYLIGHT_MATTE
}

data class RackSkinStyle(
    val skin: RackSkin,
    val textureKind: SkinTextureKind,
    val rackBg: Color,
    val panelTop: Color,
    val panelMid: Color,
    val panelBottom: Color,
    val railTop: Color,
    val railBottom: Color,
    val screwOuter: Color,
    val screwSlot: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val displayBg: Color,
    val displayBorder: Color,
    val ledOn: Color,
    val ledClip: Color,
    val knobRingActive: Color,
    val knobRingTrack: Color,
    val knobCapOuter: Color,
    val knobCapInner: Color,
    val knobPointer: Color,
    val meterGood: Color,
    val meterWarn: Color,
    val meterPeak: Color,
    val isLightSurface: Boolean = false,
    val cornerRadiusDp: Float = 8f,
    val fontFamily: FontFamily = FontFamily.SansSerif
)

fun resolveSkinStyle(skin: RackSkin): RackSkinStyle = when (skin) {
    RackSkin.ARCTIC_SILVER_STUDIO -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.BRUSHED_ALUMINUM,
        rackBg = Color(0xFF0A1018),
        panelTop = Color(0xFFF1F5F9),
        panelMid = Color(0xFFD9E2EC),
        panelBottom = Color(0xFFBAC6D4),
        railTop = Color(0xFF94A3B8),
        railBottom = Color(0xFF475569),
        screwOuter = Color(0xFFE2E8F0),
        screwSlot = Color(0xFF1E293B),
        accentPrimary = Color(0xFF00D4FF),
        accentSecondary = Color(0xFF0284C7),
        textPrimary = Color(0xFF0F172A),
        textMuted = Color(0xFF334155),
        displayBg = Color(0xFF06111B),
        displayBorder = Color(0xFF00E5FF),
        ledOn = Color(0xFF00F0FF),
        ledClip = Color(0xFFFF2A4B),
        knobRingActive = Color(0xFF00C8FF),
        knobRingTrack = Color(0xFF64748B),
        knobCapOuter = Color(0xFF334155),
        knobCapInner = Color(0xFFCBD5E1),
        knobPointer = Color(0xFF00E5FF),
        meterGood = Color(0xFF00E5FF),
        meterWarn = Color(0xFFF59E0B),
        meterPeak = Color(0xFFFF2A4B),
        isLightSurface = true,
        cornerRadiusDp = 7f
    )
    RackSkin.CLASSIC_VINTAGE_TUBE -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.WALNUT_VINTAGE,
        rackBg = Color(0xFF170F09),
        panelTop = Color(0xFFE9DFC8),
        panelMid = Color(0xFFD6C7A8),
        panelBottom = Color(0xFFBBA988),
        railTop = Color(0xFF5D3418),
        railBottom = Color(0xFF2D1709),
        screwOuter = Color(0xFFD4AF37),
        screwSlot = Color(0xFF23140A),
        accentPrimary = Color(0xFFFF9E2C),
        accentSecondary = Color(0xFFD97706),
        textPrimary = Color(0xFF1E1610),
        textMuted = Color(0xFF4A3728),
        displayBg = Color(0xFF1E140B),
        displayBorder = Color(0xFFFFA93A),
        ledOn = Color(0xFFFFA93A),
        ledClip = Color(0xFFEF4444),
        knobRingActive = Color(0xFFD97706),
        knobRingTrack = Color(0xFF78624D),
        knobCapOuter = Color(0xFF292524),
        knobCapInner = Color(0xFFE7D7B7),
        knobPointer = Color(0xFFFF7A00),
        meterGood = Color(0xFFF59E0B),
        meterWarn = Color(0xFFFF6B00),
        meterPeak = Color(0xFFDC2626),
        isLightSurface = true,
        cornerRadiusDp = 6f,
        fontFamily = FontFamily.Serif
    )
    RackSkin.STEALTH_CARBON_PRO -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.CARBON_WEAVE,
        rackBg = Color(0xFF050608),
        panelTop = Color(0xFF1C2028),
        panelMid = Color(0xFF12151B),
        panelBottom = Color(0xFF0A0C10),
        railTop = Color(0xFF1F242D),
        railBottom = Color(0xFF0D0F14),
        screwOuter = Color(0xFF4B5563),
        screwSlot = Color(0xFF090B0E),
        accentPrimary = Color(0xFFFF2442),
        accentSecondary = Color(0xFFB91C1C),
        textPrimary = Color(0xFFF8FAFC),
        textMuted = Color(0xFF94A3B8),
        displayBg = Color(0xFF06070A),
        displayBorder = Color(0xFFFF2442),
        ledOn = Color(0xFFFF2442),
        ledClip = Color(0xFFFF003C),
        knobRingActive = Color(0xFFFF2442),
        knobRingTrack = Color(0xFF2A303B),
        knobCapOuter = Color(0xFF0D1015),
        knobCapInner = Color(0xFF262B35),
        knobPointer = Color(0xFFFF3856),
        meterGood = Color(0xFFE11D48),
        meterWarn = Color(0xFFF97316),
        meterPeak = Color(0xFFFF003C),
        isLightSurface = false,
        cornerRadiusDp = 6f
    )
    RackSkin.CYBERPUNK_NEON_RACK -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.CYBER_HOLO,
        rackBg = Color(0xFF040407),
        panelTop = Color(0xFF0B0C16),
        panelMid = Color(0xFF070810),
        panelBottom = Color(0xFF050508),
        railTop = Color(0xFF120824),
        railBottom = Color(0xFF050A14),
        screwOuter = Color(0xFF00F6FF),
        screwSlot = Color(0xFF050508),
        accentPrimary = Color(0xFF00F6FF),
        accentSecondary = Color(0xFFFF00C8),
        textPrimary = Color(0xFFE0FBFF),
        textMuted = Color(0xFFA78BFA),
        displayBg = Color(0xFF030306),
        displayBorder = Color(0xFFFF00C8),
        ledOn = Color(0xFF00F6FF),
        ledClip = Color(0xFFFF007A),
        knobRingActive = Color(0xFFFF00C8),
        knobRingTrack = Color(0xFF1D223B),
        knobCapOuter = Color(0xFF090A14),
        knobCapInner = Color(0xFF181C30),
        knobPointer = Color(0xFF00F6FF),
        meterGood = Color(0xFF00F6FF),
        meterWarn = Color(0xFFFF00C8),
        meterPeak = Color(0xFFFF0055),
        isLightSurface = false,
        cornerRadiusDp = 4f,
        fontFamily = FontFamily.Monospace
    )
    RackSkin.CAR_AUDIO_SPL -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.CAR_SPL,
        rackBg = Color(0xFF060608),
        panelTop = Color(0xFF171A21),
        panelMid = Color(0xFF0F1117),
        panelBottom = Color(0xFF090A0E),
        railTop = Color(0xFF1E293B),
        railBottom = Color(0xFF0F172A),
        screwOuter = Color(0xFF94A3B8),
        screwSlot = Color(0xFF0F172A),
        accentPrimary = Color(0xFF22FF66),
        accentSecondary = Color(0xFFFF1E38),
        textPrimary = Color(0xFFFFFFFF),
        textMuted = Color(0xFFCBD5E1),
        displayBg = Color(0xFF030805),
        displayBorder = Color(0xFF22FF66),
        ledOn = Color(0xFF22FF66),
        ledClip = Color(0xFFFF1E38),
        knobRingActive = Color(0xFF22FF66),
        knobRingTrack = Color(0xFF27303F),
        knobCapOuter = Color(0xFF11141B),
        knobCapInner = Color(0xFF2C3340),
        knobPointer = Color(0xFFFF1E38),
        meterGood = Color(0xFF22FF66),
        meterWarn = Color(0xFFFACC15),
        meterPeak = Color(0xFFFF1E38),
        isLightSurface = false,
        cornerRadiusDp = 5f
    )
    RackSkin.GOLD_MASTER_EDITION -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.GOLD_PIANO,
        rackBg = Color(0xFF070605),
        panelTop = Color(0xFF181512),
        panelMid = Color(0xFF100E0C),
        panelBottom = Color(0xFF090807),
        railTop = Color(0xFF6B5322),
        railBottom = Color(0xFF33260E),
        screwOuter = Color(0xFFFFD670),
        screwSlot = Color(0xFF231A09),
        accentPrimary = Color(0xFFFFCF5C),
        accentSecondary = Color(0xFFD4A024),
        textPrimary = Color(0xFFFFF6DE),
        textMuted = Color(0xFFCBB88B),
        displayBg = Color(0xFF0A0805),
        displayBorder = Color(0xFFD4A024),
        ledOn = Color(0xFFFFCF5C),
        ledClip = Color(0xFFFF3344),
        knobRingActive = Color(0xFFFFCF5C),
        knobRingTrack = Color(0xFF3A2F1B),
        knobCapOuter = Color(0xFF191510),
        knobCapInner = Color(0xFFB38728),
        knobPointer = Color(0xFFFFF0C2),
        meterGood = Color(0xFFFFCF5C),
        meterWarn = Color(0xFFF97316),
        meterPeak = Color(0xFFFF3344),
        isLightSurface = false,
        cornerRadiusDp = 8f,
        fontFamily = FontFamily.Serif
    )
    RackSkin.MILITARY_TACTICAL_FIELD -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.TACTICAL_STENCIL,
        rackBg = Color(0xFF11150F),
        panelTop = Color(0xFF333C2B),
        panelMid = Color(0xFF272F21),
        panelBottom = Color(0xFF1D2318),
        railTop = Color(0xFF2B3123),
        railBottom = Color(0xFF171B13),
        screwOuter = Color(0xFF6E775E),
        screwSlot = Color(0xFF141810),
        accentPrimary = Color(0xFFB4F042),
        accentSecondary = Color(0xFFF59E0B),
        textPrimary = Color(0xFFE7ECD9),
        textMuted = Color(0xFF9CA88B),
        displayBg = Color(0xFF12180E),
        displayBorder = Color(0xFF6B7D52),
        ledOn = Color(0xFFB4F042),
        ledClip = Color(0xFFFF3B30),
        knobRingActive = Color(0xFFF59E0B),
        knobRingTrack = Color(0xFF3F4934),
        knobCapOuter = Color(0xFF1C2117),
        knobCapInner = Color(0xFF424C37),
        knobPointer = Color(0xFFB4F042),
        meterGood = Color(0xFFB4F042),
        meterWarn = Color(0xFFF59E0B),
        meterPeak = Color(0xFFEF4444),
        isLightSurface = false,
        cornerRadiusDp = 2f,
        fontFamily = FontFamily.Monospace
    )
    RackSkin.CRYSTAL_GLASSMORPHISM -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.CRYSTAL_GLASS,
        rackBg = Color(0xFF0A1024),
        panelTop = Color(0xFF1E2D52),
        panelMid = Color(0xFF152242),
        panelBottom = Color(0xFF101936),
        railTop = Color(0xFF2A3B6A),
        railBottom = Color(0xFF162040),
        screwOuter = Color(0xFFA5F3FC),
        screwSlot = Color(0xFF1E293B),
        accentPrimary = Color(0xFF5EEAD4),
        accentSecondary = Color(0xFF818CF8),
        textPrimary = Color(0xFFF0FDFA),
        textMuted = Color(0xFFA5B4FC),
        displayBg = Color(0xFF080E21),
        displayBorder = Color(0xFF5EEAD4),
        ledOn = Color(0xFF5EEAD4),
        ledClip = Color(0xFFFB7185),
        knobRingActive = Color(0xFF5EEAD4),
        knobRingTrack = Color(0xFF334475),
        knobCapOuter = Color(0xFF162140),
        knobCapInner = Color(0xFF3B518B),
        knobPointer = Color(0xFFA5F3FC),
        meterGood = Color(0xFF5EEAD4),
        meterWarn = Color(0xFFA78BFA),
        meterPeak = Color(0xFFFB7185),
        isLightSurface = false,
        cornerRadiusDp = 12f
    )
    RackSkin.RETRO_SYNTHWAVE_84 -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.SYNTHWAVE_84,
        rackBg = Color(0xFF0F041E),
        panelTop = Color(0xFF281042),
        panelMid = Color(0xFF1D0A33),
        panelBottom = Color(0xFF130524),
        railTop = Color(0xFF3D1563),
        railBottom = Color(0xFF1A0730),
        screwOuter = Color(0xFFFF5EBF),
        screwSlot = Color(0xFF18052A),
        accentPrimary = Color(0xFFFF7A18),
        accentSecondary = Color(0xFFFF2AA8),
        textPrimary = Color(0xFFFFE7FA),
        textMuted = Color(0xFFE879F9),
        displayBg = Color(0xFF100422),
        displayBorder = Color(0xFFFF2AA8),
        ledOn = Color(0xFF22D3EE),
        ledClip = Color(0xFFFF2A55),
        knobRingActive = Color(0xFFFF7A18),
        knobRingTrack = Color(0xFF4C1D7A),
        knobCapOuter = Color(0xFF1A0830),
        knobCapInner = Color(0xFF42186E),
        knobPointer = Color(0xFFFFD60A),
        meterGood = Color(0xFF22D3EE),
        meterWarn = Color(0xFFFF7A18),
        meterPeak = Color(0xFFFF2AA8),
        isLightSurface = false,
        cornerRadiusDp = 6f,
        fontFamily = FontFamily.Monospace
    )
    RackSkin.HIGH_CONTRAST_DAYLIGHT -> RackSkinStyle(
        skin = skin,
        textureKind = SkinTextureKind.DAYLIGHT_MATTE,
        rackBg = Color(0xFFE2E8F0),
        panelTop = Color(0xFFFFFFFF),
        panelMid = Color(0xFFF8FAFC),
        panelBottom = Color(0xFFE2E8F0),
        railTop = Color(0xFF1E293B),
        railBottom = Color(0xFF0F172A),
        screwOuter = Color(0xFF0F172A),
        screwSlot = Color(0xFFFFFFFF),
        accentPrimary = Color(0xFF0055FF),
        accentSecondary = Color(0xFFD90429),
        textPrimary = Color(0xFF090D16),
        textMuted = Color(0xFF334155),
        displayBg = Color(0xFF090D16),
        displayBorder = Color(0xFF0055FF),
        ledOn = Color(0xFF00C853),
        ledClip = Color(0xFFD90429),
        knobRingActive = Color(0xFF0055FF),
        knobRingTrack = Color(0xFF94A3B8),
        knobCapOuter = Color(0xFF0F172A),
        knobCapInner = Color(0xFFFFFFFF),
        knobPointer = Color(0xFF0055FF),
        meterGood = Color(0xFF00C853),
        meterWarn = Color(0xFFFF8F00),
        meterPeak = Color(0xFFD90429),
        isLightSurface = true,
        cornerRadiusDp = 4f
    )
}

@Composable
fun rememberAnimatedSkinStyle(skin: RackSkin): RackSkinStyle {
    val target = resolveSkinStyle(skin)
    val rackBg by animateColorAsState(target.rackBg, label = "rackBg")
    val panelTop by animateColorAsState(target.panelTop, label = "panelTop")
    val panelMid by animateColorAsState(target.panelMid, label = "panelMid")
    val panelBottom by animateColorAsState(target.panelBottom, label = "panelBottom")
    val accentPrimary by animateColorAsState(target.accentPrimary, label = "accentPrimary")
    val accentSecondary by animateColorAsState(target.accentSecondary, label = "accentSecondary")
    return target.copy(
        rackBg = rackBg,
        panelTop = panelTop,
        panelMid = panelMid,
        panelBottom = panelBottom,
        accentPrimary = accentPrimary,
        accentSecondary = accentSecondary
    )
}

@Composable
fun RackHardwarePanel(
    style: RackSkinStyle,
    modifier: Modifier = Modifier,
    highlightBorder: Color? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(style.cornerRadiusDp.dp)
    val borderColor = highlightBorder ?: style.accentPrimary.copy(alpha = if (style.isLightSurface) 0.45f else 0.35f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, borderColor, shape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawSkinSurfaceTexture(style)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            content()
        }
    }
}

fun DrawScope.drawSkinSurfaceTexture(style: RackSkinStyle) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(listOf(style.panelTop, style.panelMid, style.panelBottom)),
        size = size
    )

    when (style.textureKind) {
        SkinTextureKind.BRUSHED_ALUMINUM -> {
            val step = 6f
            var y = 2f
            while (y < h) {
                drawLine(
                    color = Color.White.copy(alpha = if ((y.toInt() % 12) == 0) 0.18f else 0.07f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
                y += step
            }
        }
        SkinTextureKind.CARBON_WEAVE -> {
            val step = 12f
            var x = -h
            while (x < w + h) {
                drawLine(
                    color = Color.White.copy(alpha = 0.045f),
                    start = Offset(x, 0f),
                    end = Offset(x + h, h),
                    strokeWidth = 3f
                )
                drawLine(
                    color = Color.Black.copy(alpha = 0.25f),
                    start = Offset(x + 6f, 0f),
                    end = Offset(x + 6f - h, h),
                    strokeWidth = 2f
                )
                x += step
            }
        }
        SkinTextureKind.WALNUT_VINTAGE -> {
            // Champagne brushed aluminum faceplate + subtle walnut side edge
            drawRect(
                color = Color(0xFF4E2A12),
                topLeft = Offset.Zero,
                size = Size(8f, h)
            )
            drawRect(
                color = Color(0xFF4E2A12),
                topLeft = Offset(w - 8f, 0f),
                size = Size(8f, h)
            )
            var y = 4f
            while (y < h) {
                drawLine(Color.Black.copy(alpha = 0.04f), Offset(8f, y), Offset(w - 8f, y), 1f)
                y += 8f
            }
        }
        SkinTextureKind.CYBER_HOLO -> {
            val grid = 22f
            var gx = 0f
            while (gx < w) {
                drawLine(style.accentPrimary.copy(alpha = 0.06f), Offset(gx, 0f), Offset(gx, h), 1f)
                gx += grid
            }
            var gy = 0f
            while (gy < h) {
                drawLine(style.accentSecondary.copy(alpha = 0.06f), Offset(0f, gy), Offset(w, gy), 1f)
                gy += grid
            }
        }
        SkinTextureKind.CAR_SPL -> {
            // Diagonal racing stripe accent at top-right
            val stripe = Path().apply {
                moveTo(w * 0.72f, 0f)
                lineTo(w * 0.80f, 0f)
                lineTo(w * 0.72f, h)
                lineTo(w * 0.64f, h)
                close()
            }
            drawPath(stripe, style.accentSecondary.copy(alpha = 0.14f))
        }
        SkinTextureKind.GOLD_PIANO -> {
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, style.accentPrimary.copy(alpha = 0.65f), Color.Transparent)),
                start = Offset(0f, 2f),
                end = Offset(w, 2f),
                strokeWidth = 2f
            )
        }
        SkinTextureKind.TACTICAL_STENCIL -> {
            // Corner tactical brackets
            val len = 14f
            val c = style.accentPrimary.copy(alpha = 0.45f)
            drawLine(c, Offset(4f, 4f), Offset(4f + len, 4f), 1.5f)
            drawLine(c, Offset(4f, 4f), Offset(4f, 4f + len), 1.5f)
            drawLine(c, Offset(w - 4f, h - 4f), Offset(w - 4f - len, h - 4f), 1.5f)
            drawLine(c, Offset(w - 4f, h - 4f), Offset(w - 4f, h - 4f - len), 1.5f)
        }
        SkinTextureKind.CRYSTAL_GLASS -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.accentPrimary.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.15f, h * 0.2f),
                    radius = w * 0.45f
                ),
                radius = w * 0.45f,
                center = Offset(w * 0.15f, h * 0.2f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.accentSecondary.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.8f),
                    radius = w * 0.45f
                ),
                radius = w * 0.45f,
                center = Offset(w * 0.85f, h * 0.8f)
            )
        }
        SkinTextureKind.SYNTHWAVE_84 -> {
            var y = h * 0.4f
            while (y < h) {
                drawLine(style.accentSecondary.copy(alpha = 0.12f), Offset(0f, y), Offset(w, y), 1f)
                y += 10f
            }
        }
        SkinTextureKind.DAYLIGHT_MATTE -> {
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(1f, 1f),
                size = Size(w - 2f, h - 2f),
                cornerRadius = CornerRadius(4f, 4f),
                style = Stroke(width = 1.5f)
            )
        }
    }

    // Specular top bevel highlight
    drawLine(
        color = Color.White.copy(alpha = if (style.isLightSurface) 0.7f else 0.14f),
        start = Offset(6f, 1.5f),
        end = Offset(w - 6f, 1.5f),
        strokeWidth = 1.2f
    )
}

fun DrawScope.drawRackScrew(center: Offset, radius: Float, style: RackSkinStyle) {
    drawCircle(color = style.screwOuter, radius = radius, center = center)
    drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = radius, center = center, style = Stroke(1.2f))
    drawLine(
        color = style.screwSlot,
        start = Offset(center.x - radius * 0.58f, center.y - radius * 0.25f),
        end = Offset(center.x + radius * 0.58f, center.y + radius * 0.25f),
        strokeWidth = 1.8f
    )
}

@Composable
fun SkinsGallerySheet(
    currentSkin: RackSkin,
    onSelectSkin: (RackSkin) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable { onClose() }
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0F17))
                .border(1.2.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                .clickable(enabled = false) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SKINS & APARIENCIA EN VIVO (10)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Cambio instantáneo sin interrupción ni cortes DSP",
                        color = Color(0xFF94A3B8),
                        fontSize = 9.5.sp
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(RackSkin.entries) { skinOption ->
                    val s = resolveSkinStyle(skinOption)
                    val selected = skinOption == currentSkin
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF111827))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) s.accentPrimary else Color(0xFF1F2937),
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { onSelectSkin(skinOption) }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Miniature Live Hardware Preview Strip
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .border(0.8.dp, s.accentPrimary.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawSkinSurfaceTexture(s)
                                drawCircle(s.knobCapOuter, radius = 9f, center = Offset(24f, size.height * 0.5f))
                                drawCircle(s.accentPrimary, radius = 9f, center = Offset(24f, size.height * 0.5f), style = Stroke(2.2f))
                                drawCircle(s.knobCapOuter, radius = 9f, center = Offset(50f, size.height * 0.5f))
                                drawCircle(s.accentSecondary, radius = 9f, center = Offset(50f, size.height * 0.5f), style = Stroke(2.2f))
                                drawRoundRect(
                                    color = s.displayBg,
                                    topLeft = Offset(size.width * 0.48f, 6f),
                                    size = Size(size.width * 0.45f, size.height - 12f),
                                    cornerRadius = CornerRadius(3f, 3f)
                                )
                                for (b in 0 until 7) {
                                    val bx = size.width * 0.52f + b * 7f
                                    val bh = (6f + ((b * 5) % 14)).coerceAtMost(size.height - 16f)
                                    drawRect(
                                        color = if (b < 5) s.meterGood else s.meterWarn,
                                        topLeft = Offset(bx, size.height - 8f - bh),
                                        size = Size(4.5f, bh)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = skinOption.displayName,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = skinOption.tagline,
                                    color = Color(0xFF94A3B8),
                                    fontSize = 7.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Activo",
                                    tint = s.accentPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
