package com.proaudiorack.dsp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proaudiorack.dsp.engine.OutputProfile
import com.proaudiorack.dsp.engine.RackSkin

@Composable
fun SideDrawerSheet(
    viewModel: RackViewModel,
    onOpenSkinsGallery: () -> Unit,
    onClose: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onRequestExportFilePick: () -> Unit
) {
    val params by viewModel.params.collectAsState()
    val shizukuCap by viewModel.isShizukuCapturing.collectAsState()
    val fallbackCap by viewModel.isFallbackCapturing.collectAsState()
    val isExporting by viewModel.isOfflineExporting.collectAsState()
    val exportPct by viewModel.offlineProgressPct.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable { onClose() }
        )

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(310.dp)
                .background(Color(0xFF0C0F14))
                .border(0.8.dp, Color(0xFF334155))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CONTROLES & HARDWARE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Infinix HOT 40 Pro • 90/120 Hz Float32", color = Color(0xFF94A3B8), fontSize = 8.5.sp)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                }
            }

            // SKINS & APARIENCIA (10 Live Skins)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF131820))
                    .border(0.8.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SKINS & APARIENCIA (10)", color = Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "VER GALERÍA",
                        color = Color(0xFF00E5FF),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.clickable { onOpenSkinsGallery() }
                    )
                }
                RackSkin.entries.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        pair.forEach { skinOpt ->
                            val active = params.rackSkin == skinOpt
                            val s = resolveSkinStyle(skinOpt)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (active) s.accentPrimary.copy(alpha = 0.22f) else Color(0xFF0B0F17))
                                    .border(1.dp, if (active) s.accentPrimary else Color(0xFF334155), RoundedCornerShape(5.dp))
                                    .clickable { viewModel.setRackSkin(skinOpt) }
                                    .padding(vertical = 7.dp, horizontal = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = skinOpt.displayName,
                                    color = if (active) Color.White else Color(0xFFCBD5E1),
                                    fontSize = 7.2.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Perfiles Rápidos + Hardware
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF131820))
                    .border(0.8.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("PERFIL DE SALIDA & SEGURIDAD", color = Color(0xFFCBD5E1), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutputProfile.entries.forEach { prof ->
                        val active = params.outputProfile == prof
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) Color(0xFF083344) else Color(0xFF0B0F17))
                                .border(0.8.dp, if (active) Color(0xFF00E5FF) else Color(0xFF334155), RoundedCornerShape(5.dp))
                                .clickable { viewModel.setOutputProfile(prof) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(prof.label, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Modo Car / Studio Always-On", color = Color.White, fontSize = 9.sp)
                    Switch(checked = params.alwaysOnCarMode, onCheckedChange = { viewModel.toggleAlwaysOnCarMode() })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bloqueo Anti-Toques (Candado)", color = Color.White, fontSize = 9.sp)
                    Switch(checked = params.rackLocked, onCheckedChange = { viewModel.toggleRackLock() })
                }
            }

            // Exportación Offline & TV LG ThinQ
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF131820))
                    .border(0.8.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("EXPORTACIÓN OFFLINE & TV LG THINQ", color = Color(0xFFCBD5E1), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1D4ED8))
                        .clickable(enabled = !isExporting) { viewModel.exportCurrentTrackOffline() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isExporting) "Procesando $exportPct%..." else "Exportar pista actual procesada",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF161B24))
                        .border(0.8.dp, Color(0xFF334155), RoundedCornerShape(6.dp))
                        .clickable(enabled = !isExporting) { onRequestExportFilePick() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Elegir archivo y exportar", color = Color(0xFFE2E8F0), fontSize = 9.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio en vivo TV LG ThinQ", color = Color.White, fontSize = 9.sp)
                    Switch(checked = params.lgTvModeEnabled, onCheckedChange = { viewModel.setLgTvMode(it) })
                }
            }

            // Audio Global & Shizuku
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF131820))
                    .border(0.8.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("AUDIO GLOBAL (YOUTUBE / SPOTIFY)", color = Color(0xFFCBD5E1), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (shizukuCap) Color(0xFF064E3B) else Color(0xFF1E293B))
                            .clickable { viewModel.activateShizukuCapture() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (shizukuCap) "Shizuku ON" else "Shizuku", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (fallbackCap) Color(0xFF083344) else Color(0xFF1E293B))
                            .clickable { onRequestMediaProjection() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (fallbackCap) "Captura ON" else "MediaProj", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
