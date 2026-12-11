package com.tapetelo.nada

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tapetelo.nada.data.ThemeMode
import com.tapetelo.nada.ui.NadaApp
import com.tapetelo.nada.ui.theme.NadaAmber
import com.tapetelo.nada.ui.theme.NadaBurntOrange
import com.tapetelo.nada.ui.theme.NadaTheme
import com.tapetelo.nada.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Entry point of Nada Player.
 *
 * Requests the audio permission (READ_MEDIA_AUDIO on API 33+,
 * READ_EXTERNAL_STORAGE below) plus POST_NOTIFICATIONS on API 33+ so the
 * playback notification can be shown. The MediaController connection to
 * [PlaybackService] lives in [PlayerViewModel].
 *
 * The user's Theme setting (Dark / Light / System) is resolved here and
 * applied to the whole UI; changing it recomposes colors only — the
 * ViewModel (and therefore playback, queue, and scroll state) is kept.
 */
class MainActivity : ComponentActivity() {

    /**
     * Counts "open Now Playing" requests arriving via intent (media
     * notification taps). A counter (not a boolean) so repeated taps
     * while the app is already open each trigger the navigation.
     */
    private val openNowPlayingRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOpenNowPlayingIntent(intent)
        // Full edge-to-edge: the app draws behind transparent system
        // bars so its own backgrounds (theme colors, the Now Playing
        // cover gradient) flow under the status and navigation bars.
        // Interactive content stays inside the safe-drawing insets in
        // Compose, so nothing tappable hides under the bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val viewModel: PlayerViewModel = viewModel()
            val openNowPlayingSignal by openNowPlayingRequests.collectAsState()
            val settings by viewModel.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            NadaTheme(darkTheme = darkTheme) {
                // The bars themselves stay transparent (edge-to-edge);
                // the app backgrounds draw behind them. Only the window
                // background (visible before Compose draws, e.g. at
                // launch) is matched to the active theme here. The bar
                // icon appearance is adapted per screen in NadaApp:
                // theme-based in the library, cover-gradient-based in
                // Now Playing.
                val view = LocalView.current
                val windowBg = MaterialTheme.colorScheme.background
                SideEffect {
                    val activityWindow = (view.context as Activity).window
                    activityWindow.setBackgroundDrawable(
                        ColorDrawable(windowBg.toArgb())
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NadaRoot(
                        viewModel = viewModel,
                        openNowPlayingSignal = openNowPlayingSignal
                    )
                }
            }
        }
    }

    /**
     * With `singleTask` launch mode, tapping the media notification
     * while the app already exists delivers the intent here instead
     * of creating a second activity, so playback and the queue are
     * never reset.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenNowPlayingIntent(intent)
    }

    private fun handleOpenNowPlayingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingRequests.value += 1
        }
    }

    companion object {
        /** Intent extra: open straight into Now Playing (notification tap). */
        const val EXTRA_OPEN_NOW_PLAYING = "open_now_playing"
    }
}

@Composable
private fun NadaRoot(viewModel: PlayerViewModel, openNowPlayingSignal: Int = 0) {
    val context = LocalContext.current

    var hasAudioPermission by remember {
        mutableStateOf(hasAudioPermission(context))
    }
    var permissionAsked by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasAudioPermission = hasAudioPermission(context)
        permissionAsked = true
        if (hasAudioPermission) {
            viewModel.loadLibrary()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            permissionLauncher.launch(requiredPermissions())
        }
    }

    when {
        hasAudioPermission -> NadaApp(
            viewModel = viewModel,
            openNowPlayingSignal = openNowPlayingSignal
        )
        permissionAsked -> PermissionScreen(
            onRequestAgain = { permissionLauncher.launch(requiredPermissions()) }
        )
        else -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Nada Player",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun requiredPermissions(): Array<String> {
    val permissions = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
        permissions.add(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    return permissions.toTypedArray()
}

private fun hasAudioPermission(context: android.content.Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(
        context,
        permission
    ) == PackageManager.PERMISSION_GRANTED
}

/** Shown when the audio permission was denied. */
@Composable
private fun PermissionScreen(
    onRequestAgain: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF17100B)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(NadaAmber, NadaBurntOrange))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Album,
                        contentDescription = null,
                        tint = Color(0xFFF5E9D3),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Let Nada Player spin your music",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Nada Player needs permission to read the music on your device so it can build your library. Your files stay on your device — nothing is uploaded anywhere.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            PermissionRow(
                icon = {
                    Icon(
                        Icons.Filled.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                text = "Audio access — to list and play your songs"
            )
            Spacer(Modifier.height(8.dp))
            PermissionRow(
                icon = {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                text = "Notifications — for playback controls while music plays"
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onRequestAgain,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Grant permission")
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "You can change this later in system Settings → Apps → Nada Player → Permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: @Composable () -> Unit,
    text: String
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column {
            icon()
            Spacer(Modifier.height(2.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
