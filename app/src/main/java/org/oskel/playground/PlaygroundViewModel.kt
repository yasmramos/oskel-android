package org.oskel.playground

import android.app.Application
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.oskel.playground.engine.EngineHost
import org.oskel.playground.ui.Samples

/**
 * The session's state and the only owner of the engine host.
 *
 * A view model, not a composable, because the session must survive a
 * configuration change: the manifest keeps rotation in place, but the process
 * can still be recreated, and the engine must not be rebuilt just because the
 * screen was.
 */
class PlaygroundViewModel(app: Application) : AndroidViewModel(app) {

    enum class Engine { Loading, Ready, Failed }

    enum class Kind { Out, Err, Note }

    enum class Notice { Incomplete, Exited, Restarted, Failed }

    data class Line(val text: String, val kind: Kind)

    data class UiState(
        val engine: Engine = Engine.Loading,
        val lines: List<Line> = emptyList(),
        val running: Boolean = false,
        val slow: Boolean = false,
        val truncated: Boolean = false,
        val notice: Notice? = null,
    )

    var state by mutableStateOf(UiState())
        private set

    private val prefs = app.getSharedPreferences("playground", Application.MODE_PRIVATE)
    private val host = EngineHost(app)
    private var watchdog: Job? = null

    init {
        host.onEvent = ::onEvent
    }

    fun attach(view: WebView) {
        // A released host forgets its listener; a recreated view re-registers it.
        host.onEvent = ::onEvent
        host.attach(view)
    }

    fun detach() {
        watchdog?.cancel()
        host.release()
    }

    fun savedSource(): String = prefs.getString(KEY_SOURCE, null) ?: Samples.first().code

    fun saveSource(source: String) {
        prefs.edit().putString(KEY_SOURCE, source).apply()
    }

    fun run(source: String) {
        if (state.running || state.engine != Engine.Ready) return
        state = state.copy(running = true, slow = false, notice = null)
        host.run(source)
        watchdog?.cancel()
        watchdog = viewModelScope.launch {
            delay(SLOW_AFTER_MS)
            if (state.running) state = state.copy(slow = true)
        }
    }

    fun clear() {
        state = state.copy(lines = emptyList(), truncated = false)
    }

    /**
     * Discards the session. This is also the stop button: the engine runs on
     * the page's thread, so a program that never returns cannot be interrupted
     * from outside it -- replacing the page is what ends it.
     */
    fun restart() {
        watchdog?.cancel()
        host.restart(kill = state.running)
        state = UiState(engine = Engine.Loading, notice = Notice.Restarted)
    }

    private fun onEvent(event: EngineHost.Event) {
        when (event) {
            is EngineHost.Event.Ready ->
                state = state.copy(engine = Engine.Ready, notice = null)

            is EngineHost.Event.Output ->
                append(event.text, if (event.isError) Kind.Err else Kind.Out)

            is EngineHost.Event.Done -> {
                watchdog?.cancel()
                state = state.copy(
                    running = false,
                    slow = false,
                    notice = when (event.status) {
                        1 -> Notice.Incomplete
                        2 -> Notice.Exited
                        else -> null
                    },
                )
            }

            is EngineHost.Event.Failure -> {
                watchdog?.cancel()
                state = state.copy(
                    engine = Engine.Failed,
                    running = false,
                    slow = false,
                    notice = Notice.Failed,
                )
                append(event.message, Kind.Err)
            }
        }
    }

    private fun append(text: String, kind: Kind) {
        val body = text.trimEnd('\n')
        if (body.isEmpty()) return
        val next = state.lines + Line(body, kind)
        val overflow = next.size > MAX_LINES
        state = state.copy(
            lines = if (overflow) next.takeLast(MAX_LINES) else next,
            truncated = state.truncated || overflow,
        )
    }

    override fun onCleared() {
        detach()
        super.onCleared()
    }

    private companion object {
        const val KEY_SOURCE = "source"
        const val MAX_LINES = 400
        const val SLOW_AFTER_MS = 8_000L
    }
}
