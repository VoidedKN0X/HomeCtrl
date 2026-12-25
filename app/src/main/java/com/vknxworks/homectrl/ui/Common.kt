package com.vknxworks.homectrl.ui

import android.content.Context
import android.widget.Toast
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.Tr
import kotlinx.coroutines.flow.MutableStateFlow

/** Screen-wide requests. */
object UiState {
    /** A target to open ("entity/light.kitchen", "notifications", "dashboard/x", …), from a link, a shortcut or a notification. */
    val open = MutableStateFlow<String?>(null)
}

fun toast(context: Context, text: String) {
    Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
}

/** An error in words. */
fun errorText(e: Throwable): String {
    if (Net.isBlockedFailure(e)) return Tr.t(R.string.err_net_blocked)
    return withVpn(plainText(e), ApiError.from(e).unreachable)
}

/** With a VPN on, a server that can't be reached may well be the VPN's doing: said with the failure. */
fun withVpn(text: String, unreachable: Boolean = true): String =
    if (unreachable && Net.vpn.value) text + " " + Tr.t(R.string.err_vpn) else text

private fun plainText(e: Throwable): String {
    val a = ApiError.from(e)
    return when (a) {
        is ApiError.Status -> when (a.code) {
            404 -> Tr.t(R.string.err_404)
            403 -> Tr.t(R.string.err_403)
            else -> Tr.f(R.string.err_status, a.code, a.detail.orEmpty()).trim()
        }
        ApiError.Unauthorized -> Tr.t(R.string.err_unauthorized)
        ApiError.SignedOut -> Tr.t(R.string.err_signed_out)
        ApiError.SignInLost -> Tr.t(R.string.err_signin_lost)
        ApiError.StorageBusy -> Tr.t(R.string.err_storage_busy)
        ApiError.NotSaved -> Tr.t(R.string.err_not_saved)
        ApiError.NotHomeAssistant -> Tr.t(R.string.err_not_ha)
        ApiError.UntrustedCertificate -> Tr.t(R.string.err_untrusted)
        ApiError.PinMismatch -> Tr.t(R.string.err_pin_mismatch)
        ApiError.UnknownHost -> Tr.t(R.string.err_unknown_host)
        ApiError.Refused -> Tr.t(R.string.err_refused)
        ApiError.Timeout -> Tr.t(R.string.err_timeout)
        is ApiError.Tls -> Tr.f(R.string.err_tls, a.reason)
        ApiError.Network -> Tr.t(R.string.err_network)
        is ApiError.Unexpected -> Tr.f(R.string.err_unexpected, a.what)
        is ApiError.ChangeRedirected -> Tr.f(R.string.error_change_redirected, a.host)
        ApiError.MaybeDone -> Tr.t(R.string.err_maybe_done)
        ApiError.NoAnswer -> Tr.t(R.string.err_no_answer)
        ApiError.Closed -> Tr.t(R.string.err_closed)
        ApiError.NoRoute -> Tr.t(R.string.err_no_route)
        ApiError.Interrupted -> Tr.t(R.string.err_interrupted)
        ApiError.TooLarge -> Tr.t(R.string.err_too_large)
        is ApiError.RedirectRefused -> Tr.f(R.string.err_redirect, a.host)
        ApiError.Locked -> Tr.t(R.string.err_locked)
        ApiError.NoAddress -> Tr.t(R.string.err_no_address)
        ApiError.NotConnected -> Tr.t(R.string.err_not_connected)
        is ApiError.Text -> a.text
        is ApiError.Ha -> a.text.ifEmpty { Tr.t(R.string.err_ha) }
    }
}
