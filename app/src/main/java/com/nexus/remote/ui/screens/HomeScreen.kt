package com.nexus.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.remote.data.local.RemoteEntity
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ui.components.CategoryIcon
import com.nexus.remote.ui.components.IrStatusChip
import com.nexus.remote.ui.theme.NexusColors
import com.nexus.remote.ui.theme.RemoteTheme
import com.nexus.remote.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onOpenRemote: (Long) -> Unit,
    onAddRemote: (DeviceCategory?) -> Unit,
    onOpenSettings: () -> Unit,
    onCustom: () -> Unit = {}
) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.refreshHardware() }
    val searching = ui.query.isNotBlank()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(NexusColors.Accent, Color(0xFF1B4FA8)))),
                    contentAlignment = Alignment.Center
                ) {
                    CategoryIcon(DeviceCategory.OTHER, Modifier.size(24.dp), Color.White, Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("NEXUS", fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("REMOTE", color = NexusColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Settings") }
            }
        }
        item { IrStatusChip(ui.hardware, onClick = { vm.refreshHardware() }) }
        item {
            OutlinedTextField(
                value = ui.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search your remotes") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (searching) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Filled.Close, "Clear") }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NexusColors.Surface,
                    unfocusedContainerColor = NexusColors.Surface,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = NexusColors.Accent
                )
            )
        }

        if (searching) {
            if (ui.results.isEmpty()) {
                item { Text("No saved remote matches \"${ui.query}\".", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(ui.results, key = { it.id }) { RemoteTile(it, onOpenRemote, Modifier.fillMaxWidth().height(96.dp)) }
            }
        } else {
            if (ui.favorites.isNotEmpty()) {
                item { Header("Favorites") }
                item { RemoteRow(ui.favorites, onOpenRemote) }
            }
            if (ui.recent.isNotEmpty()) {
                item { Header("Recently used") }
                item { RemoteRow(ui.recent, onOpenRemote) }
            }
            if (ui.loaded && ui.remotes.isEmpty()) {
                item { EmptyHint { onAddRemote(null) } }
            } else if (ui.remotes.isNotEmpty()) {
                item { Header("All remotes") }
                item { RemoteRow(ui.remotes, onOpenRemote) }
            }
            item { Header("Add a device") }
            item { CategoryGrid(onPick = { onAddRemote(it) }) }
            item {
                AddRemoteButton { onAddRemote(null) }
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth()) {
                    Text("Create a custom remote from known codes")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun RemoteRow(remotes: List<RemoteEntity>, onOpen: (Long) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(remotes, key = { it.id }) { RemoteTile(it, onOpen, Modifier.width(150.dp).height(110.dp)) }
    }
}

@Composable
private fun RemoteTile(remote: RemoteEntity, onOpen: (Long) -> Unit, modifier: Modifier) {
    val accent = RemoteTheme.fromId(remote.theme).accent
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(NexusColors.KeyTop, NexusColors.KeyBottom)))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
            .clickable { onOpen(remote.id) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CategoryIcon(DeviceCategory.fromDbId(remote.category), Modifier.size(44.dp), Color.White, accent)
        Column(Modifier.weight(1f, fill = false)) {
            Text(remote.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(DeviceCategory.fromDbId(remote.category).label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryGrid(onPick: (DeviceCategory) -> Unit) {
    val categories = DeviceCategory.values().toList()
    // Fixed 3 columns; the grid sits inside a LazyColumn item so it gets an explicit height.
    val rows = (categories.size + 2) / 3
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height((rows * 124).dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false
    ) {
        items(categories) { cat ->
            Column(
                modifier = Modifier
                    .aspectRatio(0.88f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(NexusColors.KeyTop, NexusColors.KeyBottom)))
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(22.dp))
                    .clickable { onPick(cat) }
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CategoryIcon(cat, Modifier.size(50.dp))
                Spacer(Modifier.height(8.dp))
                Text(cat.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

@Composable
private fun AddRemoteButton(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(NexusColors.Accent, Color(0xFF2468D8))))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Add, null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text("Add new remote", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun EmptyHint(onAdd: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(NexusColors.Surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("No remotes yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Pick a device type below. The setup wizard sends real test signals from your phone's IR blaster until your device reacts.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Start setup", color = NexusColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onAdd).padding(vertical = 6.dp))
    }
}
