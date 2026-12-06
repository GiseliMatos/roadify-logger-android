package br.edu.utfpr.roadifylogger.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.RoadifyLoggerApplication

@Composable
fun AppPreferencesSection() {
    val context = LocalContext.current
    val preferences = (context.applicationContext as? RoadifyLoggerApplication)?.container?.appearancePreferences ?: return
    val theme by preferences.theme.collectAsState()
    val accentColor by preferences.accentColor.collectAsState()
    // Read configuration so the picker updates after changing language in Android settings too.
    val configuration = LocalConfiguration.current
    val language = remember(configuration) { AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "" }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_settings_title), style = MaterialTheme.typography.titleMedium)
            PreferencePicker(stringResource(R.string.app_settings_theme), theme,
                listOf("system" to stringResource(R.string.app_settings_system),
                    "light" to stringResource(R.string.app_settings_light),
                    "dark" to stringResource(R.string.app_settings_dark),
                    "oled" to stringResource(R.string.app_settings_oled)), preferences::setTheme)
            PreferencePicker(stringResource(R.string.app_settings_color), accentColor,
                listOf("lilac" to stringResource(R.string.app_color_lilac),
                    "green" to stringResource(R.string.app_color_green),
                    "blue" to stringResource(R.string.app_color_blue)), preferences::setAccentColor)
            PreferencePicker(stringResource(R.string.app_settings_language), language,
                listOf("" to stringResource(R.string.app_settings_system),
                    "pt" to stringResource(R.string.app_language_portuguese),
                    "en" to stringResource(R.string.app_language_english),
                    "es" to stringResource(R.string.app_language_spanish))) { tag ->
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
            Text(stringResource(R.string.app_settings_auto_save), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PreferencePicker(label: String, value: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(options.firstOrNull { it.first == value }?.second ?: options.first().second)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (key, text) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = {
                        expanded = false
                        onSelect(key)
                    })
                }
            }
        }
    }
}
