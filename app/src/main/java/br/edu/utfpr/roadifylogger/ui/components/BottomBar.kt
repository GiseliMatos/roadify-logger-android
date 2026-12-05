package br.edu.utfpr.roadifylogger.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.edu.utfpr.roadifylogger.ui.theme.RoadifyLoggerTheme
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import br.edu.utfpr.roadifylogger.R
import androidx.compose.ui.text.style.TextAlign



enum class BottomBarItem(
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    DASHBOARD(R.string.nav_drive_dashboard, Icons.Filled.Speed),
    CONFIGURACOES(
        R.string.nav_settings,
        Icons.Filled.Settings
    ),
    SENSORES(
        R.string.nav_dashboard,
        Icons.Filled.Sensors
    ),
    ARQUIVOS(
        R.string.nav_files,
        Icons.Filled.Folder
    )
}

@Composable
fun SideNavigation(
    selectedItem: BottomBarItem,
    onItemSelected: (BottomBarItem) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.width(64.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                .selectableGroup().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            BottomBarItem.entries.forEach { item ->
                val selected = item == selectedItem
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onItemSelected(item) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon, contentDescription = stringResource(item.labelRes),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun BottomBar(
    selectedItem: BottomBarItem,
    onItemSelected: (BottomBarItem) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ){
        BottomBarItem.entries.forEach { item ->
            val selected = item == selectedItem

            NavigationBarItem(
                selected = selected,
                onClick = { onItemSelected(item) },
                icon = {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = stringResource(item.labelRes)
                    )
                },
                label = {
                    Text(
                        text = stringResource(item.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AppBottomBarPreview() {
    RoadifyLoggerTheme {
        BottomBar(
            selectedItem = BottomBarItem.SENSORES,
            onItemSelected = {}
        )
    }
}
