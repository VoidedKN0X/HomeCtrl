package com.vknxworks.homectrl

import android.content.Context
import android.net.Uri
import android.util.Log
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.await
import com.vknxworks.homectrl.data.ha.httpClient
import com.vknxworks.homectrl.ui.Net
import com.vknxworks.homectrl.ui.errorText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

/**
 * Debug builds only (never reached in a release: BuildConfig.DEBUG is false there and R8 drops this): checks of
 * how HomeCtrl behaves when Android blocks its network in the background. `homectrl://debug/bgpost?url=…&mode=old|new&wait=8`
 * waits, then POSTs a form to a public echo address the way the sign-in exchanges its code: "old" straight
 * away (as 0.1.0 did, while HomeCtrl may be behind other apps), "new" through [Net.inFront]. Results go to logcat
 * (tag HomeCtrlTest).
 */
object DebugHooks {
    fun run(context: Context, uri: Uri) {
        if (!BuildConfig.DEBUG || uri.path?.trim('/') != "bgpost") return
        val url = uri.getQueryParameter("url") ?: return
        val mode = uri.getQueryParameter("mode") ?: "new"
        val wait = (uri.getQueryParameter("wait")?.toLongOrNull() ?: 8) * 1000
        val c = context.applicationContext.container
        c.appScope.launch {
            Log.w("HomeCtrlTest", "bgpost: waiting ${wait / 1000} s (mode $mode)")
            delay(wait)
            Log.w("HomeCtrlTest", "bgpost: resumed=${Net.resumed.value} blocked=${Net.blocked.value} online=${Net.online.value}")
            suspend fun post(): Int = withContext(Dispatchers.IO) {
                try {
                    httpClient(null, 20).newCall(Request.Builder().url(url).post(FormBody.Builder().add("grant_type", "authorization_code").add("code", "test").build()).build()).await().use { it.code }
                } catch (e: Exception) {
                    throw ApiError.from(e)
                }
            }
            val r = runCatching { if (mode == "old") post() else Net.inFront { post() } }
            r.onSuccess { Log.w("HomeCtrlTest", "bgpost: done, HTTP $it, resumed=${Net.resumed.value}") }
                .onFailure { Log.w("HomeCtrlTest", "bgpost: failed: ${it.javaClass.simpleName} → \"${errorText(it)}\"") }
        }
    }
}
