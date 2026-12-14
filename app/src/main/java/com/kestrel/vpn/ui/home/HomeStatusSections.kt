package com.kestrel.vpn.ui.home

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.kestrel.vpn.ui.components.SlideToConnect
import com.kestrel.vpn.ui.components.TrafficSparkline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.PowerSettingsNew
import com.kestrel.vpn.ui.theme.KestrelRose
import com.kestrel.vpn.ui.theme.KestrelOfflineRed
import com.kestrel.vpn.ui.theme.KestrelTeal
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.kestrel.vpn.R
import com.kestrel.vpn.domain.model.ConnectionStatus
import com.kestrel.vpn.domain.model.HuntPhase
import com.kestrel.vpn.engine.hunt.HuntUiProgress
import com.kestrel.vpn.engine.scheduler.ScanUiState
import com.kestrel.vpn.ui.components.AuroraBackground
import com.kestrel.vpn.ui.components.ExpandableErrorCard
import com.kestrel.vpn.ui.components.GlassCard
import com.kestrel.vpn.ui.components.HudValue
import com.kestrel.vpn.ui.components.HudCard
import com.kestrel.vpn.ui.components.liquidGlass
import com.kestrel.vpn.ui.components.GlassIconButton
import com.kestrel.vpn.ui.components.GradientButton
import com.kestrel.vpn.ui.components.OfflineBanner
import com.kestrel.vpn.ui.components.PowerButton
import com.kestrel.vpn.ui.components.StatTile
import com.kestrel.vpn.ui.components.TierBadge
import com.kestrel.vpn.ui.components.statusAccent
import com.kestrel.vpn.ui.util.LocaleFormatters
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.kestrel.vpn.ui.components.IconTile

@Composable
internal fun ConnectedStats(state: HomeUiState, rxHistory: List<Long>, txHistory: List<Long>) {
    val conn = state.connection
    val accent = statusAccent(conn.status)
    val violet = MaterialTheme.colorScheme.secondary
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HudCard(label = stringResource(R.string.stat_speed), accent = accent, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ArrowDownward, null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(4.dp))
                HudValue(LocaleFormatters.formatLiveRate(conn.rxBytesPerSec), size = 28)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.ArrowUpward, null, tint = violet, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                HudValue(LocaleFormatters.formatLiveRate(conn.txBytesPerSec), size = 16)
            }
            Spacer(Modifier.height(10.dp))
            TrafficSparkline(
                down = rxHistory.toList(),
                up = txHistory.toList(),
                downColor = accent,
                upColor = violet,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HudCard(label = stringResource(R.string.stat_uptime), accent = accent, modifier = Modifier.weight(1f)) {
                HudValue(LocaleFormatters.formatDuration(conn.durationSeconds), size = 20)
            }
            HudCard(label = stringResource(R.string.stat_latency), accent = accent, modifier = Modifier.weight(1f)) {
                HudValue(LocaleFormatters.formatPing(conn.activeServer?.result?.pingMs), size = 20)
            }
        }
        HudCard(label = stringResource(R.string.stat_data), accent = violet, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ArrowDownward, null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                HudValue(LocaleFormatters.formatBytes(conn.totalRxBytes), size = 18)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.ArrowUpward, null, tint = violet, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                HudValue(LocaleFormatters.formatBytes(conn.totalTxBytes), size = 18)
            }
        }
    }
}

@Composable
internal fun ScanStatusStrip(state: HomeUiState) {
    val scan = state.scanState
    val hunt = state.huntProgress
    val offline = scan is ScanUiState.PausedOffline || hunt.isPausedOffline
    val searching = state.isSearching
    val running = scan is ScanUiState.Running || offline || searching
    val total = state.totalConfigs
    val tested = when (scan) {
        is ScanUiState.Running -> scan.totalTestedOverall
        is ScanUiState.PausedOffline -> scan.totalTestedOverall
        else -> 0
    }
    val accent = if (offline) KestrelRose else MaterialTheme.colorScheme.primary
    val progress by animateFloatAsState(
        if (total > 0) (tested.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f,
        tween(500),
        label = "scan_progress"
    )
    AnimatedVisibility(
        visible = running,
        enter = fadeIn(tween(300)) + expandVertically(tween(350, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(300, easing = FastOutSlowInEasing))
    ) {
        Column {
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = if (offline) {
                            stringResource(R.string.scan_offline_paused)
                        } else if (searching) {
                            stringResource(if (state.isTestingServer) R.string.home_testing_server else R.string.home_searching_best)
                        } else {
                            stringResource(
                                R.string.scan_testing_progress,
                                LocaleFormatters.formatNumber(tested),
                                LocaleFormatters.formatNumber(total)
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    if (searching && !offline) {
                        // Quick search stops as soon as a fast server is found, so no "x / total" counter here.
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                    } else if (!offline && total > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
