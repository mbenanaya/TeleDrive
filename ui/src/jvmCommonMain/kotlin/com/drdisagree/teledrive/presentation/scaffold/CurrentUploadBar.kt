package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.data.repository.CurrentUpload
import com.drdisagree.teledrive.data.repository.CurrentUploadObserver
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.transfers
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun rememberCurrentUpload(): State<CurrentUpload?> {
    val observer = koinInject<CurrentUploadObserver>()
    return remember(observer) { observer.observe() }.collectAsState(null)
}

/** Bar across the top of the app showing the file being uploaded right now. */
@Composable
internal fun CurrentUploadBar(upload: CurrentUpload?, modifier: Modifier = Modifier) {
    // Keep the last value so the bar does not go blank while it animates out.
    var shown by remember { mutableStateOf<CurrentUpload?>(null) }
    upload?.let { shown = it }
    var queueOpen by remember { mutableStateOf(false) }
    if (queueOpen) UploadQueueScreen(onDismiss = { queueOpen = false })

    AnimatedVisibility(
        visible = upload != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val current = shown ?: return@AnimatedVisibility
        val fraction by animateFloatAsState(current.progress)
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = current.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = UploadGreen
                    )
                    IconButton(onClick = { queueOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = stringResource(Res.string.transfers),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                current.localPath?.let { PathLine(Icons.Filled.Folder, it) }
                PathLine(Icons.Filled.CloudUpload, current.targetPath)
                LinearProgressIndicator(
                    progress = { fraction },
                    color = UploadGreen,
                    trackColor = UploadGreen.copy(alpha = 0.24f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                )
                current.next?.let { next ->
                    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 6.dp))
                    PathLine(Icons.Filled.Schedule, next.name)
                    next.localPath?.let { PathLine(Icons.Filled.Folder, it) }
                    PathLine(Icons.Filled.CloudUpload, next.targetPath)
                }
            }
        }
    }
}

@Composable
internal fun PathLine(icon: ImageVector, path: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = path,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis
        )
    }
}

internal val UploadGreen = Color(0xFF43A047)
