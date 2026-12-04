package br.edu.utfpr.roadifylogger.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Only navigation and actions; page titles no longer consume vertical space. */
@Composable
fun CompactActionsBar(
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            navigationIcon()
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}
