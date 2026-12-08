package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.stt.SttFeatureConfig
import com.example.stt.VoiceNoteSttScreen
import com.example.ui.HomeScreen
import com.example.ui.ReaderScreen
import com.example.ui.VersionsScreen
import com.example.ui.VoceViewModel
import com.example.ui.VoicesSheet
import com.example.ui.theme.VoceTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ROUTE_HOME = "home"
private const val ROUTE_READER = "reader"
private const val ROUTE_STT = "stt"
private const val ROUTE_VERSIONS = "versions"

private sealed interface PendingShareEvent {
    data class SharedText(val text: String) : PendingShareEvent
    data class SharedAudio(val uri: Uri) : PendingShareEvent
}

class MainActivity : ComponentActivity() {

    private val viewModel: VoceViewModel by viewModels()
    private val _pendingShare = MutableStateFlow<PendingShareEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            VoceTheme {
                VoceApp(
                    viewModel = viewModel,
                    pendingShareFlow = _pendingShare.asStateFlow(),
                    onConsumeShare = { _pendingShare.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshVoices()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type.orEmpty()

        when {
            mime.startsWith("text/") -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (!sharedText.isNullOrBlank()) {
                    _pendingShare.value = PendingShareEvent.SharedText(sharedText)
                }
            }
            SttFeatureConfig.ENABLE_VOICE_STT_MODULE &&
                (mime.startsWith("audio/") || mime == "application/ogg") -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    _pendingShare.value = PendingShareEvent.SharedAudio(uri)
                }
            }
        }
    }
}

@Composable
private fun VoceApp(
    viewModel: VoceViewModel,
    pendingShareFlow: kotlinx.coroutines.flow.StateFlow<PendingShareEvent?>,
    onConsumeShare: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()

    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val openModelStatuses by viewModel.openModelStatuses.collectAsStateWithLifecycle()
    val sttState by viewModel.sttState.collectAsStateWithLifecycle()
    val versionsUiState by viewModel.versionsUiState.collectAsStateWithLifecycle()
    val pendingShare by pendingShareFlow.collectAsStateWithLifecycle()

    var showVoicesSheet by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Foreground notification works gracefully whether granted or denied */ }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(pendingShare) {
        when (val event = pendingShare) {
            is PendingShareEvent.SharedText -> {
                ensureNotificationPermission()
                viewModel.startReading(event.text)
                navController.navigate(ROUTE_READER) {
                    launchSingleTop = true
                }
                onConsumeShare()
            }
            is PendingShareEvent.SharedAudio -> {
                if (SttFeatureConfig.ENABLE_VOICE_STT_MODULE) {
                    viewModel.importSharedAudio(event.uri)
                    navController.navigate(ROUTE_STT) {
                        launchSingleTop = true
                    }
                }
                onConsumeShare()
            }
            null -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME
    ) {
        composable(ROUTE_HOME) {
            HomeScreen(
                inputText = inputText,
                playbackState = playbackState,
                onTextChange = viewModel::updateInputText,
                onStartReading = {
                    ensureNotificationPermission()
                    viewModel.startReading()
                    navController.navigate(ROUTE_READER) {
                        launchSingleTop = true
                    }
                },
                onResumeReader = {
                    navController.navigate(ROUTE_READER) {
                        launchSingleTop = true
                    }
                },
                onOpenVoices = { showVoicesSheet = true },
                onOpenStt = {
                    if (SttFeatureConfig.ENABLE_VOICE_STT_MODULE) {
                        navController.navigate(ROUTE_STT) { launchSingleTop = true }
                    }
                },
                onOpenVersions = {
                    navController.navigate(ROUTE_VERSIONS) { launchSingleTop = true }
                }
            )
        }

        composable(ROUTE_READER) {
            ReaderScreen(
                playbackState = playbackState,
                fontSizeSp = prefs.readerFontSizeSp,
                onNavigateBack = { navController.popBackStack() },
                onTogglePlayPause = viewModel::togglePlayPause,
                onPrevious = viewModel::previousSegment,
                onNext = viewModel::nextSegment,
                onSeekToSegment = viewModel::seekToSegment,
                onPreviewSpeed = viewModel::previewSpeechRate,
                onCommitSpeed = viewModel::setSpeechRate,
                onChangeFontSize = viewModel::setReaderFontSize,
                onOpenVoices = { showVoicesSheet = true }
            )
        }

        if (SttFeatureConfig.ENABLE_VOICE_STT_MODULE) {
            composable(ROUTE_STT) {
                VoiceNoteSttScreen(
                    state = sttState,
                    onNavigateBack = { navController.popBackStack() },
                    onImportAudioUri = viewModel::importSharedAudio,
                    onToggleAudioPlayback = viewModel::toggleSttAudioPlayback,
                    onCycleAudioSpeed = viewModel::cycleSttAudioSpeed,
                    onTranscribeFile = viewModel::transcribeImportedAudio,
                    onToggleLiveMic = viewModel::toggleLiveMic,
                    onTranscriptChange = viewModel::updateSttTranscript,
                    onClearAll = viewModel::clearStt,
                    onSendTranscriptToReader = { transcript ->
                        ensureNotificationPermission()
                        viewModel.startReading(transcript)
                        navController.navigate(ROUTE_READER) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(ROUTE_VERSIONS) {
            VersionsScreen(
                uiState = versionsUiState,
                onNavigateBack = { navController.popBackStack() },
                onCheckUpdates = viewModel::checkGitHubUpdates
            )
        }
    }

    if (showVoicesSheet) {
        VoicesSheet(
            playbackState = playbackState,
            downloadStatuses = openModelStatuses,
            onDismiss = { showVoicesSheet = false },
            onSelectVoice = viewModel::selectVoice,
            onPreviewVoice = viewModel::previewVoice,
            onSelectEngine = viewModel::selectEngine,
            onDownloadOpenModel = viewModel::downloadOpenModel,
            onCancelDownload = viewModel::cancelOpenModelDownload,
            onDeleteOpenModel = viewModel::deleteOpenModel
        )
    }
}
