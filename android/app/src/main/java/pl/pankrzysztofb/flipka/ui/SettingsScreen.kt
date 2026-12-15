package pl.pankrzysztofb.flipka.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.pankrzysztofb.flipka.data.model.AppPreferences
import pl.pankrzysztofb.flipka.ui.components.FlipkaPill
import pl.pankrzysztofb.flipka.ui.components.PillTone
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: FlipkaUiState,
    onBack: () -> Unit,
    onDailyLimitChange: (Int) -> Unit,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onStickyNotificationChange: (Boolean) -> Unit,
    onReminderTimeChange: (Int, Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTriggerNotificationNow: () -> Unit,
    onCatalogBaseUrlSave: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val prefs = state.preferences
    var customLimitText by remember(prefs.dailyNewLimit) {
        mutableStateOf(prefs.dailyNewLimit.toString())
    }
    var catalogUrlText by remember(prefs.catalogBaseUrl) {
        mutableStateOf(prefs.catalogBaseUrl)
    }
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = prefs.reminderHour,
            initialMinute = prefs.reminderMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = FlipkaColors.BgElevated,
            title = {
                Text("Godzina przypomnienia", color = FlipkaColors.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                TimePicker(state = timeState)
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTimePicker = false
                        onReminderTimeChange(timeState.hour, timeState.minute)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FlipkaColors.Accent,
                        contentColor = Color(0xFF1A1400)
                    )
                ) {
                    Text("Zapisz", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Anuluj", color = FlipkaColors.TextSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = FlipkaColors.BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FlipkaColors.BgBase,
                    titleContentColor = FlipkaColors.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Wstecz",
                            tint = FlipkaColors.TextPrimary
                        )
                    }
                },
                title = {
                    Text("Ustawienia", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Android Notifications (core feature!)
            SettingsCard(title = "Powiadomienia i kropka na ikonie") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Przypomnienie o fiszkach na dziś",
                            color = FlipkaColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        )
                        Text(
                            text = "Pokazuje powiadomienie i kropkę na ikonie aplikacji, dopóki masz fiszki do nauki. Znika automatycznie po ukończeniu limitu.",
                            color = FlipkaColors.Muted,
                            fontSize = 12.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = prefs.notificationsEnabled,
                        onCheckedChange = onNotificationsEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A1400),
                            checkedTrackColor = FlipkaColors.Accent
                        )
                    )
                }

                HorizontalDivider(color = FlipkaColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Uprawnienie Androida", color = FlipkaColors.TextSecondary, fontSize = 13.5.sp)
                    if (state.hasNotificationPermission) {
                        FlipkaPill(text = "✓ Przyznane", tone = PillTone.EMERALD)
                    } else {
                        Button(
                            onClick = onRequestNotificationPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FlipkaColors.Accent,
                                contentColor = Color(0xFF1A1400)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Zezwól", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (prefs.notificationsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Utrzymuj przypięte powiadomienie",
                                color = FlipkaColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Zostaje na pasku i utrzymuje kropkę na ikonie aż skończysz fiszki na dziś.",
                                color = FlipkaColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = prefs.stickyNotification,
                            onCheckedChange = onStickyNotificationChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1400),
                                checkedTrackColor = FlipkaColors.Accent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Codzienna godzina pobudki",
                                color = FlipkaColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "O tej godzinie Flipka sprawdzi fiszki na nowy dzień i wyświetli powiadomienie.",
                                color = FlipkaColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showTimePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FlipkaColors.AccentBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessTime,
                                contentDescription = null,
                                tint = FlipkaColors.AccentBright
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = String.format(Locale.ROOT, "%02d:%02d", prefs.reminderHour, prefs.reminderMinute),
                                color = FlipkaColors.AccentSoft,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onTriggerNotificationNow,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = FlipkaColors.AccentBright
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Wyślij / odśwież powiadomienie teraz",
                            color = FlipkaColors.TextPrimary
                        )
                    }
                }
            }

            // Section 2: Daily New Cards Limit
            SettingsCard(title = "Dzienny limit nowych fiszek") {
                Text(
                    text = "Ogranicza liczbę nowych (nieznanych jeszcze) fiszek dziennie na każdą talię. Zaplanowane powtórki pokazują się zawsze.",
                    color = FlipkaColors.Muted,
                    fontSize = 12.5.sp
                )

                val presets = listOf(5 to "5", 10 to "10", 20 to "20", 30 to "30", 0 to "Bez limitu")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { (value, label) ->
                        FilterChip(
                            selected = prefs.dailyNewLimit == value,
                            onClick = { onDailyLimitChange(value) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlipkaColors.AccentBg,
                                selectedLabelColor = FlipkaColors.AccentSoft
                            )
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = customLimitText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(3)
                            customLimitText = digits
                            digits.toIntOrNull()?.let { onDailyLimitChange(it) }
                        },
                        label = { Text("Własny limit (0 = bez limitu)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = FlipkaColors.BgInput,
                            unfocusedContainerColor = FlipkaColors.BgInput,
                            focusedBorderColor = FlipkaColors.Accent,
                            unfocusedBorderColor = FlipkaColors.Border,
                            focusedTextColor = FlipkaColors.TextPrimary,
                            unfocusedTextColor = FlipkaColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Section 3: GitHub Pages Decks Source
            SettingsCard(title = "Źródło talii (GitHub Pages)") {
                Text(
                    text = "Adres strony GitHub Pages zawierającej folder decks/index.json oraz pliki talii JSON.",
                    color = FlipkaColors.Muted,
                    fontSize = 12.5.sp
                )
                OutlinedTextField(
                    value = catalogUrlText,
                    onValueChange = { catalogUrlText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = FlipkaColors.BgInput,
                        unfocusedContainerColor = FlipkaColors.BgInput,
                        focusedBorderColor = FlipkaColors.Accent,
                        unfocusedBorderColor = FlipkaColors.Border,
                        focusedTextColor = FlipkaColors.TextPrimary,
                        unfocusedTextColor = FlipkaColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCatalogBaseUrlSave(catalogUrlText) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlipkaColors.Accent,
                            contentColor = Color(0xFF1A1400)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Zapisz adres", fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = {
                            catalogUrlText = AppPreferences.DEFAULT_CATALOG_BASE_URL
                            onCatalogBaseUrlSave(AppPreferences.DEFAULT_CATALOG_BASE_URL)
                        }
                    ) {
                        Text("Przywróć domyślny", color = FlipkaColors.TextSecondary)
                    }
                }
            }

            // Section 4: Backup / Restore
            SettingsCard(title = "Kopia zapasowa postępów") {
                Text(
                    text = "Zapisz lub przywróć historię powtórek SRS oraz ustawienia do pliku JSON (przydatne przy zmianie telefonu lub reinstalacji APK).",
                    color = FlipkaColors.Muted,
                    fontSize = 12.5.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Text("Eksportuj JSON", color = FlipkaColors.TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Text("Importuj JSON", color = FlipkaColors.TextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = FlipkaColors.AccentSoft,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            content()
        }
    }
}
