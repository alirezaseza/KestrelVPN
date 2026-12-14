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
internal fun ServerRow(
    item: ServerWithResult,
    name: String,
    onRename: () -> Unit,
    isFavorite: Boolean,
    testing: Boolean,
    failed: Boolean,
    active: Boolean,
    activeLive: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val baseTierColor = when (item.tier) {
        ServerTier.EXCELLENT -> KestrelEmerald
        ServerTier.GOOD -> MaterialTheme.colorScheme.primary
        ServerTier.SLOW -> KestrelAmber
        ServerTier.DEAD -> KestrelRose
        ServerTier.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tierColor by androidx.compose.animation.animateColorAsState(
        when {
            failed -> KestrelOfflineRed
            testing -> KestrelAmber
            else -> baseTierColor
        },
        androidx.compose.animation.core.tween(500),
        label = "row_color"
    )
    val accent = if (activeLive) KestrelEmerald else MaterialTheme.colorScheme.primary
    com.kestrel.vpn.ui.components.KestrelCard(
        modifier = Modifier.fillMaxWidth().then(
            if (active) Modifier.border(2.dp, accent, RoundedCornerShape(20.dp)) else Modifier
        ),
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        onLongClick = onRename
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (active) Modifier.clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha = 0.14f)) else Modifier
                )
                .sizeIn(minHeight = 56.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(tierColor)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val ping = LocaleFormatters.formatPing(item.result?.pingMs)
                val speed = LocaleFormatters.formatApproxSpeedKbps(item.result?.speedKbps)
                    ?: if (item.result?.pingMs != null) "—" else null
                val meta = listOfNotNull(
                    item.config.protocol.wireName.uppercase(),
                    ping,
                    speed
                ).joinToString(" • ")
                Text(
                    text = when {
                        testing -> stringResource(R.string.servers_testing)
                        failed -> stringResource(R.string.servers_status_down)
                        active -> stringResource(
                            if (activeLive) R.string.servers_active_now else R.string.servers_last_used
                        ) + " \u2022 " + meta
                        else -> meta
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) KestrelOfflineRed else if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (testing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = KestrelAmber
                )
            } else if (!failed) {
                TierBadge(tier = item.tier)
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = stringResource(
                        if (isFavorite) R.string.servers_favorite_remove else R.string.servers_favorite_add
                    ),
                    tint = if (isFavorite) KestrelAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
