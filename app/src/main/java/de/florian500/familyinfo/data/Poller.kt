package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * One polling loop for every periodically refreshed topic: fetch immediately, then every
 * `delayMs()`. The error policy is injected — keep the last value (stale data is better than
 * an empty tile) or replace it with a hidden state.
 */
class Poller<T>(
    private val initial: T,
    private val delayMs: () -> Long,
    private val fetch: suspend () -> T,
    private val onError: (Exception, T) -> T,
) {
    private val _value = MutableStateFlow(initial)
    val value: StateFlow<T> = _value

    private var job: Job? = null

    /** Seed the state without fetching (e.g. Loading, NoLocation). */
    fun set(value: T) {
        _value.value = value
    }

    /** Restart the loop: a previous loop is cancelled so two never run at once. */
    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            while (true) {
                tick()
                delay(delayMs())
            }
        }
    }

    /** One immediate fetch outside the loop (e.g. after the user toggles the weather mode). */
    fun refresh(scope: CoroutineScope) {
        scope.launch { tick() }
    }

    private suspend fun tick() {
        _value.value = try {
            fetch()
        } catch (e: Exception) {
            Log.e("Poller", "fetch failed", e)
            onError(e, _value.value)
        }
    }
}
