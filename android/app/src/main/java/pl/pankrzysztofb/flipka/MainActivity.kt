package pl.pankrzysztofb.flipka

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.pankrzysztofb.flipka.notifications.FlipkaNotificationManager
import pl.pankrzysztofb.flipka.ui.CatalogScreen
import pl.pankrzysztofb.flipka.ui.FlipkaScreen
import pl.pankrzysztofb.flipka.ui.FlipkaViewModel
import pl.pankrzysztofb.flipka.ui.HomeScreen
import pl.pankrzysztofb.flipka.ui.SettingsScreen
import pl.pankrzysztofb.flipka.ui.StudyScreen
import pl.pankrzysztofb.flipka.ui.components.ResetProgressDialog
import pl.pankrzysztofb.flipka.ui.components.UninstallDeckDialog
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors
import pl.pankrzysztofb.flipka.ui.theme.FlipkaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: FlipkaViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            runCatching {
                val backupJson = viewModel.buildBackupJson()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(backupJson.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (!content.isNullOrBlank()) {
                viewModel.importBackupJson(content)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        handleLaunchIntent(intent)

        setContent {
            FlipkaTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.messages.collect { msg ->
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                BackHandler(enabled = state.screen != FlipkaScreen.HOME) {
                    viewModel.handleBackPress()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (state.screen) {
                        FlipkaScreen.HOME -> HomeScreen(
                            state = state,
                            onOpenDeck = viewModel::openDeck,
                            onOpenCatalog = viewModel::openCatalog,
                            onOpenSettings = viewModel::openSettings,
                            onUpdateDeck = viewModel::updateInstalledDeck,
                            onUninstallDeck = viewModel::promptUninstallDeck,
                            onRequestNotificationPermission = ::requestNotificationPermission
                        )

                        FlipkaScreen.CATALOG -> CatalogScreen(
                            state = state,
                            onBack = viewModel::navigateHome,
                            onRefresh = viewModel::fetchCatalog,
                            onSearchChange = viewModel::setCatalogSearch,
                            onInstall = { meta -> viewModel.installOrUpdateDeck(meta, isUpdate = false) },
                            onUpdate = { meta -> viewModel.installOrUpdateDeck(meta, isUpdate = true) },
                            onOpenDeck = viewModel::openDeck,
                            onUninstallDeck = viewModel::promptUninstallDeck
                        )

                        FlipkaScreen.STUDY -> StudyScreen(
                            state = state,
                            onBack = viewModel::navigateHome,
                            onOpenSettings = viewModel::openSettings,
                            onToggleFilters = viewModel::toggleFiltersDrawer,
                            onToggleVoice = viewModel::toggleVoiceDrawer,
                            onSelectTab = viewModel::setStudyTab,
                            onToggleOnlyDue = viewModel::setOnlyDue,
                            onSearchChange = viewModel::setStudySearch,
                            onSortChange = viewModel::setSortOption,
                            onCategoryChange = viewModel::setCategory,
                            onGroupChange = viewModel::setSelectedGroup,
                            onGroupModeChange = viewModel::setGroupFilterMode,
                            onClearFilters = viewModel::clearStudyFilters,
                            onRequestResetProgress = viewModel::showResetProgressDialog,
                            onSelectVoice = viewModel::selectVoice,
                            onSpeechRateChange = viewModel::setSpeechRate,
                            onAutoplayChange = viewModel::setAutoplay,
                            onFlipCard = viewModel::flipCard,
                            onPrevCard = viewModel::goPrev,
                            onNextCard = viewModel::goNext,
                            onRateCard = viewModel::rateCurrentCard,
                            onSpeakCard = viewModel::speakCard,
                            onAddBonusNewCards = { viewModel.addBonusNewCards(5) },
                            onOpenCardFromList = viewModel::openCardFromList,
                            onToggleCardKnown = viewModel::toggleCardKnownFromList
                        )

                        FlipkaScreen.SETTINGS -> SettingsScreen(
                            state = state,
                            onBack = viewModel::closeSettings,
                            onDailyLimitChange = viewModel::setDailyNewLimit,
                            onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                            onStickyNotificationChange = viewModel::setStickyNotification,
                            onReminderTimeChange = viewModel::setReminderTime,
                            onRequestNotificationPermission = ::requestNotificationPermission,
                            onTriggerNotificationNow = viewModel::triggerNotificationNow,
                            onCatalogBaseUrlSave = viewModel::setCatalogBaseUrl,
                            onExportBackup = { exportBackupLauncher.launch("flipka-backup.json") },
                            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                        )
                    }

                    // Global dialogs
                    state.uninstallTargetDeckId?.let { targetId ->
                        val title = state.homeDecks
                            .firstOrNull { it.record.id == targetId }?.record?.deck?.title ?: targetId
                        UninstallDeckDialog(
                            deckTitle = title,
                            onDismiss = viewModel::dismissUninstallDialog,
                            onConfirm = viewModel::confirmUninstallDeck
                        )
                    }

                    if (state.showResetProgressDialog) {
                        val title = state.activeDeck?.title ?: ""
                        ResetProgressDialog(
                            deckTitle = title,
                            onDismiss = viewModel::dismissResetProgressDialog,
                            onConfirm = viewModel::confirmResetDeckProgress
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = FlipkaColors.BgCardHighlight,
                            contentColor = FlipkaColors.TextPrimary
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val deckId = intent?.getStringExtra(FlipkaNotificationManager.EXTRA_OPEN_DECK_ID)
        if (!deckId.isNullOrBlank()) {
            viewModel.openDeck(deckId)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onNotificationPermissionResult(true)
        }
    }
}
