package com.nettacker.android

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nettacker.android.ui.AppViewModel
import com.nettacker.android.ui.screens.AiTab
import com.nettacker.android.ui.screens.HistoryTab
import com.nettacker.android.ui.screens.ManualTab
import com.nettacker.android.ui.screens.MatrixSplashScreen
import com.nettacker.android.ui.screens.SettingsTab
import com.nettacker.android.ui.screens.collectAsStateCompat
import com.nettacker.android.ui.theme.MatrixGreen
import com.nettacker.android.ui.theme.MatrixGreenDim
import com.nettacker.android.ui.theme.NettackerTheme
import com.nettacker.android.ui.theme.SurfaceCard
import com.nettacker.android.ui.theme.SurfaceDark
import com.nettacker.android.ui.theme.TextPrimary
import com.nettacker.android.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NettackerTheme {
                Root()
            }
        }
    }
}

@Composable
private fun Root(vm: AppViewModel = viewModel()) {
    val engine by vm.engine.collectAsStateCompat()
    val splashReady by vm.splashReady.collectAsStateCompat()
    val splashProgress by vm.splashProgress.collectAsStateCompat()
    val toast by vm.toast.collectAsStateCompat()
    val context = LocalContext.current

    var showSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        vm.prepareEngine()
    }

    // Splash: minimal 2 detik, maksimal 4 detik (atau lebih cepat bila siap), lalu fade.
    LaunchedEffect(showSplash) {
        if (showSplash) {
            val start = System.currentTimeMillis()
            // tunggu minimal 2 detik
            delay(2000)
            // tunggu sisanya sampai siap, maksimal total 4 detik
            val remaining = 4000L - (System.currentTimeMillis() - start)
            if (remaining > 0) {
                withTimeoutOrNull(remaining) {
                    while (!splashReady) delay(50)
                }
            }
            showSplash = false
        }
    }

    LaunchedEffect(toast) {
        val t = toast ?: return@LaunchedEffect
        Toast.makeText(context, t.text, if (t.isError) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        vm.clearToast()
    }

    Crossfade(
        targetState = showSplash,
        animationSpec = tween(durationMillis = 500),
        label = "splash_to_main"
    ) { splash ->
        if (splash) {
            MatrixSplashScreen(
                progress = splashProgress,
                ready = splashReady,
                onSkip = { showSplash = false }
            )
        } else {
            MainScaffold(vm, engine.ready)
        }
    }
}

@Composable
private fun MainScaffold(vm: AppViewModel, engineReady: Boolean) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val showDisclaimer by vm.showDisclaimer.collectAsStateCompat()

    Scaffold(
        containerColor = Color(0xFF050805),
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, tonalElevation = 0.dp) {
                val items = listOf(
                    Triple("AI", Icons.Default.AutoAwesome, 0),
                    Triple("Manual", Icons.Default.MenuBook, 1),
                    Triple("Riwayat", Icons.Default.History, 2),
                    Triple("Pengaturan", Icons.Default.Settings, 3)
                )
                items.forEach { (label, icon, idx) ->
                    NavigationBarItem(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        icon = { Icon(icon, label) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = if (tab == idx) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black,
                            selectedTextColor = MatrixGreen,
                            indicatorColor = MatrixGreen,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> AiTab(vm, onOpenSettings = { tab = 3 })
                1 -> ManualTab(vm)
                2 -> HistoryTab(vm)
                else -> SettingsTab(vm)
            }
        }
    }

    // Dialog peringatan sebelum scan pertama
    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { vm.dismissDisclaimer() },
            containerColor = SurfaceCard,
            title = { Text("Peringatan Penggunaan", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Scan hanya boleh dijalankan pada target milik Anda sendiri atau target yang Anda memiliki izin tertulis untuk mengujinya. " +
                        "Pemindaian tanpa izin dapat melanggar hukum.",
                    color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.acceptDisclaimerAndRetry() },
                    colors = ButtonDefaults.buttonColors(containerColor = MatrixGreen, contentColor = Color.Black)
                ) {
                    Text("Saya mengerti", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissDisclaimer() }) {
                    Text("Batal", color = TextSecondary)
                }
            }
        )
    }
}
