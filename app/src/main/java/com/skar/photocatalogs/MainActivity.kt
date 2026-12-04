package com.skar.photocatalogs

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4FC3A1),
                    secondary = Color(0xFFF2C14E),
                ),
            ) {
                App()
            }
        }
    }
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    BackHandler(enabled = vm.screen != Screen.Camera) { vm.back() }

    when (val s = vm.screen) {
        Screen.Camera -> CameraScreen(vm)
        Screen.Catalogs -> CatalogsScreen(vm)
        is Screen.Photos -> PhotosScreen(vm, s.catalog)
        is Screen.Viewer -> ViewerScreen(vm, s.catalog, s.startIndex)
    }
}
