package com.kestrel.vpn.ui.servers
import androidx.compose.material.icons.rounded.Dns
import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.kestrel.vpn.domain.model.ConnectionStatus
import com.kestrel.vpn.domain.model.ServerTier
import com.kestrel.vpn.ui.components.AuroraBackground
import com.kestrel.vpn.ui.components.GlassCard
import com.kestrel.vpn.ui.theme.KestrelAmber
import com.kestrel.vpn.ui.theme.KestrelEmerald
import com.kestrel.vpn.ui.theme.KestrelRose
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.vpn.R
import com.kestrel.vpn.domain.model.ServerWithResult
import com.kestrel.vpn.ui.components.TierBadge
import com.kestrel.vpn.ui.util.LocaleFormatters
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.kestrel.vpn.ui.theme.KestrelOfflineRed

@Composable
internal fun NoticeBanner(ui: ServerListUiState, onDismiss: () -> Unit) {
    val res = when {
        ui.notice == ServerNotice.NO_PING -> R.string.servers_notice_no_ping
        ui.notice == ServerNotice.TOO_SLOW -> R.string.servers_notice_slow
        ui.notice == ServerNotice.NO_BEST -> R.string.servers_notice_no_best
        ui.deviceOffline || ui.notice == ServerNotice.DEVICE_OFFLINE -> R.string.servers_notice_offline
        else -> null
    }
    AnimatedVisibility(
        visible = res != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        // Keep the last text while the banner animates out.
        val shown = remember { mutableStateOf(res) }
        if (res != null) shown.value = res
        val text = shown.value ?: return@AnimatedVisibility
        androidx.compose.material3.Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onDismiss),
            color = KestrelOfflineRed.copy(alpha = 0.18f),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text(
                text = stringResource(text),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = KestrelOfflineRed
            )
        }
    }
}

@Composable
internal fun AddConfigDialog(
    onDismiss: () -> Unit,
    onAdd: suspend (String) -> Boolean,
    scope: kotlinx.coroutines.CoroutineScope
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.servers_add_title)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    isError = error,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text(stringResource(R.string.servers_add_hint)) },
                    supportingText = if (error) {
                        { Text(stringResource(R.string.servers_add_invalid)) }
                    } else null
                )
                androidx.compose.material3.TextButton(onClick = {
                    clipboard.getText()?.text?.let { text = it; error = false }
                }) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.servers_add_paste))
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = text.isNotBlank(),
                onClick = { scope.launch { if (!onAdd(text)) error = true } }
            ) { Text(stringResource(R.string.servers_add_button)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
