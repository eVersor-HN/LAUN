package com.eversorhn.laun.call

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The calls Android's Telecom hands to Launcher while it is the default phone app, shared between
 * [LauncherInCallService] (which receives them) and [CallActivity] (which shows them).
 */
object CallManager {
    val calls = MutableStateFlow<List<Call>>(emptyList())
    val audio = MutableStateFlow<CallAudioState?>(null)
    /** Bumped on every call state / details change so the UI recomposes. */
    val version = MutableStateFlow(0)
    /** The last call that ended, kept a moment so its "ended" state can be shown. */
    val lastEnded = MutableStateFlow<Call?>(null)
    var service: InCallService? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) { version.value++ }
        override fun onDetailsChanged(call: Call, details: Call.Details) { version.value++ }
    }

    fun add(call: Call) {
        call.registerCallback(callback)
        calls.value = calls.value + call
        version.value++
    }

    fun remove(call: Call) {
        call.unregisterCallback(callback)
        lastEnded.value = call
        calls.value = calls.value - call
        version.value++
    }

    /** The call the screen should be about: ringing first, then the active / dialing one. */
    @Suppress("DEPRECATION")
    fun primary(): Call? {
        val list = calls.value
        return list.firstOrNull { it.state == Call.STATE_RINGING }
            ?: list.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: list.firstOrNull { it.state != Call.STATE_DISCONNECTED }
            ?: list.firstOrNull()
    }

    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    fun setSpeaker(on: Boolean) {
        service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
    }
}
