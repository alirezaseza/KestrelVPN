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
internal fun RoutingPrivacySection(prefs: UserPreferences, blue: Color, violet: Color, viewModel: SettingsViewModel, onOpenSplitTunnel: () -> Unit) {
    SettingsSection(
        title = stringResource(R.string.settings_routing),
        icon = Icons.Rounded.Shield,
        accent = blue
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_bypass_iran),
            subtitle = stringResource(R.string.settings_bypass_iran_desc),
            icon = Icons.Rounded.Public,
            accent = KestrelEmerald,
            checked = prefs.bypassIran,
            onCheckedChange = viewModel::setBypassIran
        )
        SettingsDivider()
        SettingsRow(
            title = stringResource(R.string.settings_split_tunnel),
            subtitle = stringResource(
                when (prefs.splitMode) {
                    SplitMode.OFF -> R.string.split_mode_off
                    SplitMode.EXCLUDE -> R.string.split_mode_exclude
                    SplitMode.INCLUDE -> R.string.split_mode_include
                }
            ),
            icon = Icons.Rounded.CallSplit,
            accent = violet,
            showChevron = true,
            onClick = onOpenSplitTunnel
        )
        SettingsDivider()
        val exitIp by viewModel.exitIp.collectAsState()
        val checking by viewModel.checkingExitIp.collectAsState()
        SettingsRow(
            title = stringResource(R.string.settings_leak_check),
            subtitle = exitIp?.let { stringResource(R.string.settings_leak_check_result, it) }
                ?: stringResource(R.string.settings_leak_check_desc),
            icon = Icons.Rounded.Radar,
            accent = KestrelAmber,
            enabled = !checking,
            onClick = viewModel::checkExitIp
        )
        SettingsDivider()
        val ctxKs = androidx.compose.ui.platform.LocalContext.current
        SettingsRow(
            title = stringResource(R.string.settings_killswitch),
            subtitle = stringResource(R.string.settings_killswitch_desc),
            icon = Icons.Rounded.Lock,
            accent = KestrelRose,
            showChevron = true,
            onClick = {
                runCatching {
                    ctxKs.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        )
    }
}
