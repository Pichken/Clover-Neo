package io.github.pichken.detelina

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.pichken.detelina.core.PostHtml
import io.github.pichken.detelina.ui.DetelinaTheme
import io.github.pichken.detelina.ui.MainModel
import io.github.pichken.detelina.ui.ScreenStack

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
                ScreenStack(model, look, effects)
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
