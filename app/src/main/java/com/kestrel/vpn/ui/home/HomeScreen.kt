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
fun HomeScreen(
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Re-check real internet every few seconds while this screen is visible (drives the red offline theme).
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            viewModel.watchConnectivity()
        }
    }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                HomeEffect.RequestVpnPermission -> {
                    val intent = VpnService.prepare(context)
                    if (intent != null) {
                        vpnPermissionLauncher.launch(intent)
                    } else {
                        viewModel.onVpnPermissionResult(true)
                    }
                }
            }
        }
    }

    // While the Connect search runs the VPN itself is still DISCONNECTED; show it as 'connecting' (yellow) anyway.
    val status = if (state.isSearching && state.connection.status == ConnectionStatus.DISCONNECTED) {
        ConnectionStatus.CONNECTING
    } else {
        state.connection.status
    }
    val rxHistory = remember { mutableStateListOf<Long>() }
    val txHistory = remember { mutableStateListOf<Long>() }
    LaunchedEffect(state.connection.durationSeconds, status) {
        if (status == ConnectionStatus.CONNECTED) {
            rxHistory.add(state.connection.rxBytesPerSec)
            txHistory.add(state.connection.txBytesPerSec)
            while (rxHistory.size > 40) rxHistory.removeAt(0)
            while (txHistory.size > 40) txHistory.removeAt(0)
        } else {
            rxHistory.clear()
            txHistory.clear()
        }
    }
    val connected = status == ConnectionStatus.CONNECTED
    val busy = status == ConnectionStatus.CONNECTING ||
        status == ConnectionStatus.FAILING_OVER ||
        status == ConnectionStatus.DISCONNECTING
    val accent by animateColorAsState(
        if (state.isRed) KestrelOfflineRed else statusAccent(status),
        tween(900),
        label = "home_accent"
    )
    val bannerMessage = state.friendlyErrorRes?.let { stringResource(it) } ?: state.serviceNoticeText
    // Keep the last message so the banner can fade out without its text vanishing first.
    val lastBanner = remember { mutableStateOf("") }
    if (!bannerMessage.isNullOrBlank()) lastBanner.value = bannerMessage
    AuroraBackground(status = status, offline = state.isRed) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)
                ) {
                    ScanStatusStrip(state = state)
                    ConnectButton(
                        status = status,
                        searching = state.isSearching,
                        enabled = state.isSearching || (status != ConnectionStatus.DISCONNECTING &&
                            (!state.isDeviceOffline || state.connection.isActiveOrTransitioning)),
                        onClick = viewModel::onPowerButtonClicked
                    )
                }
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Box(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                HomeHeader(onOpenSettings = onOpenSettings)
            }
            PullToRefreshBox(
                isRefreshing = state.isRefreshingSubscription,
                onRefresh = { viewModel.refreshSubscription(force = true) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Content is centred in the free space: no big empty gap under the server card when standing by.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    AnimatedVisibility(
                        visible = state.isDeviceOffline,
                        enter = fadeIn(tween(300)) + expandVertically(tween(350, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(200)) + shrinkVertically(tween(300, easing = FastOutSlowInEasing))
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            OfflineBanner(visible = true)
                        }
                    }
                    AnimatedVisibility(
                        visible = !bannerMessage.isNullOrBlank(),
                        enter = fadeIn(tween(300)) + expandVertically(tween(350, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(200)) + shrinkVertically(tween(300, easing = FastOutSlowInEasing))
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            ExpandableErrorCard(
                                friendlyMessage = lastBanner.value,
                                technicalDetail = state.errorDetail,
                                onDismiss = viewModel::clearError
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val peakRx = (rxHistory.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
                    val ringLevel = if (connected) {
                        (state.connection.rxBytesPerSec / peakRx).coerceIn(0.04f, 1f)
                    } else 0f
                    val ringSize by animateDpAsState(
                        if (connected) 250.dp else 300.dp,
                        tween(600, easing = FastOutSlowInEasing),
                        label = "ring_size"
                    )
                    Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
                        com.kestrel.vpn.ui.components.TelemetryRing(
                            level = ringLevel,
                            accent = accent,
                            busy = busy,
                            modifier = Modifier.fillMaxSize()
                        )
                        RadarView(
                            status = status,
                            servers = state.radarServers,
                            activeKey = state.connection.activeServer?.config?.canonicalKey,
                            bestKey = state.bestServer?.config?.canonicalKey,
                            modifier = Modifier.size(ringSize * 0.815f),
                            onHubClick = if (state.isSearching || status != ConnectionStatus.DISCONNECTING) viewModel::onPowerButtonClicked else null
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .liquidGlass(CircleShape, tint = accent, strength = 0.8f, elevation = false)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = status,
                            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
                            label = "status_chip"
                        ) { st ->
                            Text(
                                text = when (st) {
                                    ConnectionStatus.CONNECTED -> "● SECURE LINK"
                                    ConnectionStatus.CONNECTING -> "◌ HANDSHAKE"
                                    ConnectionStatus.FAILING_OVER -> "⟳ REROUTING"
                                    ConnectionStatus.DISCONNECTING -> "◌ CLOSING"
                                    ConnectionStatus.ERROR -> "✕ LINK FAULT"
                                    ConnectionStatus.DISCONNECTED -> "○ STANDBY"
                                },
                                fontSize = 11.sp,
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = status,
                        transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
                        label = "status_title"
                    ) { st ->
                        Text(
                            text = when (st) {
                                ConnectionStatus.CONNECTED -> stringResource(R.string.home_status_connected)
                                ConnectionStatus.CONNECTING -> stringResource(R.string.home_status_connecting)
                                ConnectionStatus.FAILING_OVER -> stringResource(R.string.home_status_switching)
                                ConnectionStatus.DISCONNECTING -> stringResource(R.string.home_status_disconnecting)
                                ConnectionStatus.DISCONNECTED,
                                ConnectionStatus.ERROR -> stringResource(R.string.home_status_not_protected)
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    ServerPickerCard(state = state, accent = accent, onClick = onOpenServers)
                    AnimatedVisibility(
                        visible = connected,
                        enter = fadeIn(tween(500, delayMillis = 100)) + expandVertically(tween(500, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(250)) + shrinkVertically(tween(400, easing = FastOutSlowInEasing))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(modifier = Modifier.height(14.dp))
                            ProtectionChips()
                            Spacer(modifier = Modifier.height(14.dp))
                            ConnectedStats(state, rxHistory, txHistory)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
            }
        }
    }

    if (state.pendingDisconnectForTest != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDisconnectPrompt,
            title = { Text(text = stringResource(R.string.dialog_disconnect_test_title)) },
            text = { Text(text = stringResource(R.string.dialog_disconnect_test_body)) },
            confirmButton = {
                Button(onClick = viewModel::confirmDisconnectAndRunTest) {
                    Text(text = stringResource(R.string.dialog_disconnect_and_test))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDisconnectPrompt) {
                    Text(text = stringResource(R.string.common_cancel))
                }
            }
        )
    }
    if (state.showHuntSheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissHuntSheet,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            HuntProgressSheetContent(
                progress = state.huntProgress,
                nameOf = state::nameOf,
                onConnectWinner = viewModel::connectToHuntWinner,
                onRestart = viewModel::restartHunt,
                onCancel = viewModel::cancelHunt
            )
        }
    }
}
