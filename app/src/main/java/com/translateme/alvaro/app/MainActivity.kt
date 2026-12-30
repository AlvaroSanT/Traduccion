package com.translateme.alvaro.app

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.translateme.alvaro.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var userMessages: UserMessages

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barStyle = transparentBarStyle()
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    AppRoot(state, userMessages, viewModel::onVocabularyLeft)
                }
            }
        }
        keepSplashWhileLoading()
    }

    /** También al cambiar el idioma del dispositivo con la app abierta: la pantalla se vuelve a crear. */
    override fun onStart() {
        super.onStart()
        viewModel.onAppOpened()
    }

    /** El sistema quita la splash al dibujar el primer fotograma, así que no se dibuja hasta saber qué pila se ve. */
    private fun keepSplashWhileLoading() {
        var isReady = false
        lifecycleScope.launch {
            viewModel.uiState.first { it != AppUiState.Loading }
            isReady = true
        }
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (isReady) content.viewTreeObserver.removeOnPreDrawListener(this)
                    return isReady
                }
            },
        )
    }

    /** `SystemBarStyle.auto` pondría un velo tras los tres botones de navegación. */
    private fun transparentBarStyle(): SystemBarStyle {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (night == Configuration.UI_MODE_NIGHT_YES) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
    }
}
