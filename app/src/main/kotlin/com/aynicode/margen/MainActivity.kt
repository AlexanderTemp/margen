package com.aynicode.margen

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val model: MargenModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val page = state.look.page(isSystemInDarkTheme())
            val dark = page.dark
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(state.message) {
                snackbar.showSnackbar(state.message ?: return@LaunchedEffect)
                model.dismiss()
            }
            MargenTheme(page, state.look.system, state.look.accent) {
                Surface(Modifier.fillMaxSize()) {
                    Box {
                        AnimatedContent(
                            state.open,
                            transitionSpec = {
                                (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut()
                            },
                            label = "screen",
                        ) { book ->
                            if (book == null) LibraryScreen(state, model)
                            else ReaderScreen(book, state, model)
                        }
                        SnackbarHost(
                            snackbar,
                            Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                        )
                    }
                }
            }
        }
    }

    /** Not onStart: a quick trip to another app comes back without it. */
    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    override fun onPause() {
        super.onPause()
        model.flush()
    }
}
