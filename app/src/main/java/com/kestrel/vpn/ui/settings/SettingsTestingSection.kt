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
import com.kestrel.vpn.data.local.UserPreferences

@Composable
internal fun ServerTestingSection(prefs: UserPreferences, blue: Color, violet: Color, viewModel: SettingsViewModel) {
    SettingsSection(
        title = stringResource(R.string.settings_testing),
        icon = Icons.Rounded.Speed,
        accent = blue
    ) {
        SettingsBlock(title = stringResource(R.string.settings_test_speed), icon = Icons.Rounded.Speed, accent = blue) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.testSpeedMode == TestSpeedMode.SLOW,
                    onClick = { viewModel.setTestSpeedMode(TestSpeedMode.SLOW) },
                    label = { Text(stringResource(R.string.test_speed_slow)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.testSpeedMode == TestSpeedMode.MEDIUM,
                    onClick = { viewModel.setTestSpeedMode(TestSpeedMode.MEDIUM) },
                    label = { Text(stringResource(R.string.test_speed_medium)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.testSpeedMode == TestSpeedMode.FAST,
                    onClick = { viewModel.setTestSpeedMode(TestSpeedMode.FAST) },
                    label = { Text(stringResource(R.string.test_speed_fast)) }
                )
            }
            Text(
                text = stringResource(
                    when (prefs.testSpeedMode) {
                        TestSpeedMode.SLOW -> R.string.test_speed_slow_desc
                        TestSpeedMode.MEDIUM -> R.string.test_speed_medium_desc
                        TestSpeedMode.FAST -> R.string.test_speed_fast_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        SettingsDivider()
        SettingsBlock(title = stringResource(R.string.settings_mobile_mode), icon = Icons.Rounded.SignalCellularAlt, accent = blue) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.mobileTestMode == TestMode.PING_ONLY,
                    onClick = { viewModel.setMobileTestMode(TestMode.PING_ONLY) },
                    label = { Text(stringResource(R.string.test_mode_ping_only)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.mobileTestMode == TestMode.PING_AND_SPEED,
                    onClick = { viewModel.setMobileTestMode(TestMode.PING_AND_SPEED) },
                    label = { Text(stringResource(R.string.test_mode_ping_speed)) }
                )
            }
        }
        SettingsDivider()
        SettingsBlock(title = stringResource(R.string.settings_wifi_mode), icon = Icons.Rounded.Wifi, accent = blue) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.wifiTestMode == TestMode.PING_ONLY,
                    onClick = { viewModel.setWifiTestMode(TestMode.PING_ONLY) },
                    label = { Text(stringResource(R.string.test_mode_ping_only)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.wifiTestMode == TestMode.PING_AND_SPEED,
                    onClick = { viewModel.setWifiTestMode(TestMode.PING_AND_SPEED) },
                    label = { Text(stringResource(R.string.test_mode_ping_speed)) }
                )
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.settings_data_saver),
            subtitle = stringResource(R.string.settings_data_saver_desc),
            icon = Icons.Rounded.DataUsage,
            accent = KestrelEmerald,
            checked = prefs.dataSaver,
            onCheckedChange = viewModel::setDataSaver
        )
        SettingsDivider()
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Drag locally, save once when the finger lifts (one DataStore write instead of dozens).
            var payloadDraft by remember(prefs.speedPayloadKb) { mutableStateOf(prefs.speedPayloadKb.toFloat()) }
            Text(
                text = stringResource(
                    R.string.settings_speed_payload,
                    LocaleFormatters.formatPayloadMb(payloadDraft.roundToInt())
                ),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = payloadDraft,
                onValueChange = { payloadDraft = it },
                onValueChangeFinished = { viewModel.setSpeedPayloadKb(payloadDraft.roundToInt()) },
                valueRange = SPEED_PAYLOAD_MIN_KB.toFloat()..SPEED_PAYLOAD_MAX_KB.toFloat(),
                // 10 KB per step: 0.20, 0.21 ... 0.50 MB
                steps = (SPEED_PAYLOAD_MAX_KB - SPEED_PAYLOAD_MIN_KB) / 10 - 1
            )
        }
        SettingsDivider()
        SettingsBlock(title = stringResource(R.string.settings_preconnect), icon = Icons.Rounded.Speed, accent = violet) {
            Text(
                text = stringResource(R.string.settings_preconnect_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.preConnectCheck == PreConnectCheck.AUTO,
                    onClick = { viewModel.setPreConnectCheck(PreConnectCheck.AUTO) },
                    label = { Text(stringResource(R.string.preconnect_auto)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.preConnectCheck == PreConnectCheck.PING_ONLY,
                    onClick = { viewModel.setPreConnectCheck(PreConnectCheck.PING_ONLY) },
                    label = { Text(stringResource(R.string.test_mode_ping_only)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.preConnectCheck == PreConnectCheck.PING_AND_SPEED,
                    onClick = { viewModel.setPreConnectCheck(PreConnectCheck.PING_AND_SPEED) },
                    label = { Text(stringResource(R.string.test_mode_ping_speed)) }
                )
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.settings_min_speed),
            subtitle = stringResource(R.string.settings_min_speed_desc),
            icon = Icons.Rounded.Speed,
            accent = KestrelAmber,
            checked = prefs.minSpeedEnabled,
            onCheckedChange = viewModel::setMinSpeedEnabled
        )
        if (prefs.minSpeedEnabled) {
            // kbit/s: 0.05 ... 10 Mbit/s, fine steps at the low end where it matters most (default 0.2).
            val levels = remember {
                listOf(
                    50, 100, 150, 200, 250, 300, 350, 400, 450, 500,
                    600, 700, 800, 900, 1000, 1250, 1500, 1750, 2000,
                    2500, 3000, 4000, 5000, 7500, 10000
                )
            }
            val savedIdx = levels.indices.minByOrNull { kotlin.math.abs(levels[it] - prefs.minSpeedKbps) } ?: 0
            var idxDraft by remember(savedIdx) { mutableStateOf(savedIdx.toFloat()) }
            val shownIdx = idxDraft.roundToInt().coerceIn(0, levels.lastIndex)
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    text = stringResource(
                        R.string.settings_min_speed_value,
                        LocaleFormatters.formatMbit(levels[shownIdx])
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = idxDraft,
                    onValueChange = { idxDraft = it },
                    onValueChangeFinished = { viewModel.setMinSpeedKbps(levels[idxDraft.roundToInt().coerceIn(0, levels.lastIndex)]) },
                    valueRange = 0f..levels.lastIndex.toFloat(),
                    steps = levels.size - 2
                )
            }
        }
        SettingsDivider()
        SettingsBlock(title = stringResource(R.string.settings_fingerprint), icon = Icons.Rounded.Tune, accent = violet) {
            Text(
                text = stringResource(R.string.settings_fingerprint_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "",
                    onClick = { viewModel.setFingerprintOverride("") },
                    label = { Text(stringResource(R.string.fingerprint_from_link)) }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "chrome",
                    onClick = { viewModel.setFingerprintOverride("chrome") },
                    label = { Text("chrome") }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "firefox",
                    onClick = { viewModel.setFingerprintOverride("firefox") },
                    label = { Text("firefox") }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "safari",
                    onClick = { viewModel.setFingerprintOverride("safari") },
                    label = { Text("safari") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "ios",
                    onClick = { viewModel.setFingerprintOverride("ios") },
                    label = { Text("ios") }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "edge",
                    onClick = { viewModel.setFingerprintOverride("edge") },
                    label = { Text("edge") }
                )
                FilterChip(
                    colors = com.kestrel.vpn.ui.components.kestrelChipColors(),
                    selected = prefs.fingerprintOverride == "random",
                    onClick = { viewModel.setFingerprintOverride("random") },
                    label = { Text("random") }
                )
            }
        }
    }
}
