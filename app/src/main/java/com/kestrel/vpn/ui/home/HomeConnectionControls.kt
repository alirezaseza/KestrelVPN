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
internal fun ServerPickerCard(state: HomeUiState, accent: Color, onClick: () -> Unit) {
    val active = state.connection.activeServer
    val lastGood = state.lastGoodKey
    val server = active ?: state.bestServer
    val title: String? = when {
        active != null -> state.nameOf(active.config)
        lastGood != null -> state.nameOfKey(lastGood)
        server != null -> state.nameOf(server.config)
        else -> null
    }
    val caption: String? = when {
        active != null -> active.config.protocol.name + " / " + active.config.transport.name
        lastGood != null -> stringResource(R.string.home_last_good)
        server != null -> stringResource(R.string.home_ready_best)
        else -> null
    }
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 68.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(icon = Icons.Rounded.Dns, accent = accent, size = 42)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (title != null) {
                    Text(
                        text = caption.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = stringResource(R.string.nav_servers),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (server != null && lastGood == null || active != null) {
                Spacer(modifier = Modifier.width(8.dp))
                (active ?: server)?.let { TierBadge(tier = it.tier) }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ProtectionChips() {
    val labels = listOf(
        stringResource(R.string.chip_dns_encrypted),
        stringResource(R.string.chip_ipv6_tunneled),
        stringResource(R.string.chip_no_direct_probe)
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEach { label ->
            Row(
                modifier = Modifier
                    .liquidGlass(CircleShape, tint = com.kestrel.vpn.ui.theme.KestrelEmerald, strength = 0.9f, elevation = false)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, null, tint = com.kestrel.vpn.ui.theme.KestrelEmerald, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(text = label, maxLines = 1, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
internal fun ConnectButton(status: ConnectionStatus, searching: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val connected = status == ConnectionStatus.CONNECTED
    val working = searching || status == ConnectionStatus.CONNECTING ||
        status == ConnectionStatus.FAILING_OVER ||
        status == ConnectionStatus.DISCONNECTING
    val spec = tween<Color>(500, easing = FastOutSlowInEasing)
    val colorA by animateColorAsState(
        when {
            working -> com.kestrel.vpn.ui.theme.KestrelAmber
            connected -> KestrelRose
            else -> KestrelTeal
        },
        spec, label = "connect_btn_a"
    )
    val colorB by animateColorAsState(
        when {
            working -> com.kestrel.vpn.ui.theme.KestrelAmber.copy(alpha = 0.8f)
            connected -> KestrelRose.copy(alpha = 0.8f)
            else -> Color(0xFF5B8CFF)
        },
        spec, label = "connect_btn_b"
    )
    val content by animateColorAsState(if (working) Color(0xFF2A1A00) else Color.White, tween(400), label = "connect_btn_content")
    val btnAlpha by animateFloatAsState(if (enabled) 1f else 0.55f, tween(300), label = "connect_btn_alpha")
    val label = if (searching) stringResource(R.string.home_searching_best) else when (status) {
        ConnectionStatus.CONNECTED -> stringResource(R.string.vpn_action_disconnect)
        ConnectionStatus.CONNECTING -> stringResource(R.string.home_status_connecting)
        ConnectionStatus.FAILING_OVER -> stringResource(R.string.home_status_switching)
        ConnectionStatus.DISCONNECTING -> stringResource(R.string.home_status_disconnecting)
        else -> stringResource(R.string.home_action_connect)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .graphicsLayer { alpha = btnAlpha }
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.horizontalGradient(listOf(colorA, colorB)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Crossfade(targetState = working, animationSpec = tween(300), label = "connect_btn_icon") { isWorking ->
                if (isWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = content)
                } else {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = content, modifier = Modifier.size(26.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(180)) },
            label = "connect_btn_label"
        ) { text ->
            Text(text = text, color = content, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
