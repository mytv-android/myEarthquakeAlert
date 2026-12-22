package com.github.mytv.myearthquakealert.wear

import android.content.Context
import android.util.Log
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.harness.HarnessWearRelay
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Relays myHarness questions sent by the watch to the phone's configured model. The callback
 * runs on a Data Layer worker thread and blocks while the agent loop runs, keeping the
 * binding alive; replies are short text plus tool status, never API keys.
 */
class WearHarnessService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.HARNESS_ASK) return
        val nodeId = event.sourceNodeId ?: return
        val reply: (WireHarnessReply) -> Unit = { payload ->
            WearBridge.sendHarnessReply(applicationContext, nodeId, payload)
        }
        val ask = WearCodec.decodeHarnessAsk(event.data)
        if (ask == null) {
            reply(
                WireHarnessReply(
                    requestId = "invalid",
                    state = WireHarnessReply.STATE_ERROR,
                    error = "请求格式无效",
                    sentAt = System.currentTimeMillis(),
                ),
            )
            return
        }
        val app = applicationContext as? MyEarthQuakeAlertApp ?: return
        try {
            runBlocking(Dispatchers.IO) {
                HarnessWearRelay.answer(app, ask, reply)
            }
        } catch (e: Exception) {
            Log.w(TAG, "relay failed for ${ask.requestId}", e)
            reply(
                WireHarnessReply(
                    requestId = ask.requestId,
                    state = WireHarnessReply.STATE_ERROR,
                    error = e.message?.take(240) ?: e.javaClass.simpleName,
                    sentAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private companion object {
        const val TAG = "WearHarnessService"
    }
}
