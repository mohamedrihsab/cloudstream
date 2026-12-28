package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField

data class CommandAction(
    val id: String,
    val title: String,
    val subtitle: String,
    val shortcut: String? = null,
    val onExecute: () -> Unit,
)

@Composable
fun CommandPaletteDialog(
    actions: List<CommandAction>,
    onSearchQuery: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val filtered = remember(actions, query) {
        val q = query.trim()
        val base = if (q.isEmpty()) {
            actions
        } else {
            actions.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.subtitle.contains(q, ignoreCase = true)
            }
        }
        if (q.isNotEmpty()) {
            listOf(
                CommandAction(
                    id = "quick-search-$q",
                    title = "Search for \"$q\"",
                    subtitle = "Run fast search across active providers",
                    shortcut = "Enter",
                    onExecute = { onSearchQuery(q) },
                )
            ) + base
        } else {
            base
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Command Palette",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                StatusPill("Ctrl+Shift+P")
            }
        },
        text = {
            Column(
                modifier = Modifier.width(500.dp),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                BlackTextField(
                    value = query,
                    placeHolder = "Type a command or search title...",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    onValueChange = { query = it },
                )
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
                    ) {
                        items(filtered, key = { it.id }) { cmd ->
                            Surface(
                                shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) {
                                        onDismiss()
                                        cmd.onExecute()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cmd.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = cmd.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    cmd.shortcut?.let { StatusPill(it) }
                                }
                            }
                        }
                    }
                    DesktopVerticalScrollbar(
                        listState = listState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        },
        confirmButton = {
            BlackButton(text = "Close", onClick = onDismiss)
        },
    )
}
