package io.github.pichken.detelina

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.pichken.detelina.core.PostHtml
import io.github.pichken.detelina.ui.CatalogScreen
import io.github.pichken.detelina.ui.CatalogView
import io.github.pichken.detelina.ui.DetelinaTheme
import io.github.pichken.detelina.ui.GalleryScreen
import io.github.pichken.detelina.ui.GalleryView
import io.github.pichken.detelina.ui.HomeView
import io.github.pichken.detelina.ui.MainModel
import io.github.pichken.detelina.ui.ThreadScreen
import io.github.pichken.detelina.ui.ThreadView

class MainActivity : ComponentActivity() {
    private val model: MainModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) open(intent)

        val store = (application as DetelinaApp).store
        setContent {
            val look by store.look.flow.collectAsState()
            val effects by store.effects.flow.collectAsState()
            DetelinaTheme(look, effects) {
                val top = model.stack.lastOrNull()
                BackHandler(enabled = top != null) { model.back() }
                AnimatedContent(
                    targetState = top,
                    transitionSpec = {
                        (fadeIn() + slideInHorizontally { if (targetState == null) 0 else it / 12 }) togetherWith fadeOut()
                    },
                    contentKey = { it?.key },
                    label = "screen",
                ) { screen ->
                    Box(Modifier.fillMaxSize()) {
                        when (screen) {
                            null -> HomeView(model)
                            is CatalogScreen -> CatalogView(model, screen)
                            is ThreadScreen -> ThreadView(model, screen)
                            is GalleryScreen -> GalleryView(model, screen)
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent?) {
        intent?.data?.let { PostHtml.thread(it.toString()) }?.let { model.openThread(it) }
    }

    override fun onStart() {
        super.onStart()
        (application as DetelinaApp).foreground.value = true
    }

    override fun onStop() {
        super.onStop()
        (application as DetelinaApp).foreground.value = false
    }
}
