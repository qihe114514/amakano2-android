package cn.amakanotwo.qihe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                GlasmioTheme {
                    val controller: AndroidController = viewModel()
                    val state = controller.state.collectAsStateWithLifecycle().value
                    GlasmioBackdropHost(
                        modifier = Modifier.fillMaxSize(),
                        sampledContent = {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(ambientBackground),
                            )
                        },
                        overlayContent = {
                            AmakanoApp(
                                state = state,
                                controller = controller,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                            )
                        },
                    )
                }
            }
        }
    }
}

private val ambientBackground = Brush.linearGradient(
    colors = listOf(
        Color(0xFF111523),
        Color(0xFF252035),
        Color(0xFF422A3A),
        Color(0xFF171925),
    ),
)
