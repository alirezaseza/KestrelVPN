package com.kestrel.vpn.ui.settings
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.kestrel.vpn.ui.components.GlassCard
import com.kestrel.vpn.ui.components.AuroraBackground
import com.kestrel.vpn.domain.model.ConnectionStatus
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.vpn.BuildConfig
import com.kestrel.vpn.R
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shield
import com.kestrel.vpn.data.local.AppThemeMode
import androidx.compose.runtime.remember
import com.kestrel.vpn.data.local.PreConnectCheck
import com.kestrel.vpn.data.local.SPEED_PAYLOAD_MAX_KB
import com.kestrel.vpn.data.local.SPEED_PAYLOAD_MIN_KB
import com.kestrel.vpn.data.local.SplitMode
import com.kestrel.vpn.data.local.TrafficHistoryStore
import com.kestrel.vpn.domain.model.TestMode
import com.kestrel.vpn.domain.model.TestSpeedMode
import com.kestrel.vpn.ui.util.LocaleFormatters
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.GppMaybe
import com.kestrel.vpn.ui.components.SettingsBlock
import com.kestrel.vpn.ui.components.SettingsDivider
import com.kestrel.vpn.ui.components.SettingsRow
import com.kestrel.vpn.ui.components.SettingsSection
import com.kestrel.vpn.ui.components.SettingsStatTile
import com.kestrel.vpn.ui.components.SettingsSwitchRow
import com.kestrel.vpn.ui.theme.KestrelAmber
import com.kestrel.vpn.ui.theme.KestrelEmerald
import com.kestrel.vpn.ui.theme.KestrelRose
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenSplitTunnel: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val todayIndex = TrafficHistoryStore.todayIndex()
    val todayBytes = usage.firstOrNull { it.dayIndex == todayIndex }?.totalBytes ?: 0L
    val weekBytes = usage.filter { it.dayIndex > todayIndex - 7 }.sumOf { it.totalBytes }
    val urlInvalid by viewModel.urlValidationError.collectAsStateWithLifecycle()
    var urlDraft by rememberSaveable(prefs.subscriptionUrl) { mutableStateOf(prefs.subscriptionUrl) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val blue = cs.primary
    val violet = cs.secondary
    AuroraBackground(status = ConnectionStatus.DISCONNECTED, particles = false) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text(text = stringResource(R.string.nav_settings), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // ── Appearance ─────────────────────────────────────────────
                AppearanceSection(prefs = prefs, violet = violet, viewModel = viewModel)

                // ── Data usage ─────────────────────────────────────────────
                DataUsageSection(todayBytes = todayBytes, weekBytes = weekBytes, blue = blue)

                // ── Routing & privacy ──────────────────────────────────────
                RoutingPrivacySection(prefs = prefs, blue = blue, violet = violet, viewModel = viewModel, onOpenSplitTunnel = onOpenSplitTunnel)

                // ── Hunt mode ──────────────────────────────────────────────
                HuntModeSection(viewModel = viewModel, onBack = onBack)

                // ── Server testing ─────────────────────────────────────────
                ServerTestingSection(prefs = prefs, blue = blue, violet = violet, viewModel = viewModel)

                // ── Advanced ───────────────────────────────────────────────
                SettingsSection(
                    title = stringResource(R.string.settings_advanced),
                    icon = Icons.Rounded.Tune,
                    accent = violet
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_reduce_effects),
                        subtitle = stringResource(R.string.settings_reduce_effects_desc),
                        icon = Icons.Rounded.Bolt,
                        accent = KestrelAmber,
                        checked = prefs.reduceEffects,
                        onCheckedChange = viewModel::setReduceEffects
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_allow_insecure),
                        subtitle = stringResource(R.string.settings_allow_insecure_desc),
                        icon = Icons.Rounded.GppMaybe,
                        accent = KestrelRose,
                        checked = prefs.allowInsecureTls,
                        onCheckedChange = viewModel::setAllowInsecureTls
                    )
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = urlDraft,
                                onValueChange = {
                                    urlDraft = it
                                    if (urlInvalid) viewModel.clearUrlValidationError()
                                },
                                label = { Text(stringResource(R.string.settings_sub_url)) },
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                isError = urlInvalid,
                                supportingText = if (urlInvalid) {
                                    { Text(text = stringResource(R.string.settings_sub_url_invalid)) }
                                } else {
                                    null
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.saveSubscriptionUrl(urlDraft) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.common_save))
                            }
                            OutlinedButton(
                                onClick = viewModel::resetSubscriptionUrl,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.settings_reset_default))
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_clear_cache),
                        icon = Icons.Rounded.DeleteSweep,
                        accent = KestrelRose,
                        onClick = { showClearConfirm = true }
                    )
                }

                // ── Support ────────────────────────────────────────────────
                SettingsSection(
                    title = stringResource(R.string.settings_privacy_about),
                    icon = Icons.Rounded.Info,
                    accent = blue
                ) {
                    val clipboardDiag = androidx.compose.ui.platform.LocalClipboardManager.current
                    SettingsRow(
                        title = stringResource(R.string.settings_diag),
                        subtitle = stringResource(R.string.settings_diag_desc),
                        icon = Icons.Rounded.BugReport,
                        accent = KestrelAmber,
                        onClick = {
                            clipboardDiag.setText(
                                androidx.compose.ui.text.AnnotatedString(
                                    com.kestrel.vpn.util.DiagnosticsLog.dump().ifBlank { "(empty)" }
                                )
                            )
                        }
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_privacy_about),
                        subtitle = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        icon = Icons.Rounded.VisibilityOff,
                        accent = blue,
                        showChevron = true,
                        onClick = onOpenPrivacyPolicy
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(text = stringResource(R.string.settings_clear_cache)) },
            text = { Text(text = stringResource(R.string.settings_clear_cache_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearTestCache()
                        showClearConfirm = false
                    }
                ) {
                    Text(text = stringResource(R.string.common_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(text = stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
