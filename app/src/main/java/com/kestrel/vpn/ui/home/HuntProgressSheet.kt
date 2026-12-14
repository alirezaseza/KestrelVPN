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
internal fun HuntProgressSheetContent(
    progress: HuntUiProgress,
    nameOf: (com.kestrel.vpn.domain.model.ProxyConfig) -> String,
    onConnectWinner: () -> Unit,
    onRestart: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.hunt_mode_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (progress.phase == HuntPhase.COMPLETED && progress.winner != null) {
            val winner = progress.winner
            val winnerName = nameOf(winner.config)
            Text(
                text = stringResource(R.string.hunt_winner_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = winnerName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val pingText = LocaleFormatters.formatPing(winner.result?.pingMs)
                        val speedText = LocaleFormatters.formatApproxSpeedKbps(winner.result?.speedKbps)
                        Text(
                            text = listOfNotNull(pingText, speedText).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TierBadge(tier = winner.tier)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onConnectWinner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = stringResource(R.string.hunt_connect_winner))
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onRestart) {
                Text(text = stringResource(R.string.hunt_run_again))
            }
        } else {
            val roundTitle = when (progress.phase) {
                HuntPhase.ROUND_1_PING -> stringResource(R.string.hunt_round_1_label)
                HuntPhase.ROUND_2_SPEED -> stringResource(R.string.hunt_round_2_label)
                HuntPhase.ROUND_3_FINALS -> stringResource(R.string.hunt_round_3_label)
                else -> stringResource(R.string.hunt_preparing)
            }
            Text(
                text = stringResource(
                    R.string.hunt_round_counter,
                    LocaleFormatters.formatNumber(progress.roundNumber.coerceAtLeast(1)),
                    LocaleFormatters.formatNumber(progress.totalRounds),
                    roundTitle
                ),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            if (progress.isPausedOffline) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.scan_offline_paused),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = KestrelRose
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.hunt_contenders_left,
                    LocaleFormatters.formatNumber(progress.contendersLeft)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            val fraction = if (progress.roundTotal > 0) {
                (progress.testedInRound.toFloat() / progress.roundTotal.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(18.dp))
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = stringResource(R.string.common_cancel))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
