package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Times and numbers as HomeCtrl shows them. */
object Fmt {
    var zone: () -> ZoneId = { ZoneId.systemDefault() }
    var now: () -> Double = { System.currentTimeMillis() / 1000.0 }

    private fun local(ts: Double) = Instant.ofEpochMilli((ts * 1000).toLong()).atZone(zone())

    fun clock(ts: Double): String = local(ts).let { "%02d:%02d".format(it.hour, it.minute) }

    fun day(ts: Double): String {
        val d = local(ts).toLocalDate()
        val today = LocalDate.now(zone())
        if (d == today) return Tr.t(R.string.today)
        if (d == today.minusDays(1)) return Tr.t(R.string.yesterday)
        return "${d.dayOfMonth} ${month(d.monthValue)}"
    }

    fun month(m: Int): String = Tr.t(
        when (m) {
            1 -> R.string.m_jan
            2 -> R.string.m_feb
            3 -> R.string.m_mar
            4 -> R.string.m_apr
            5 -> R.string.m_may
            6 -> R.string.m_jun
            7 -> R.string.m_jul
            8 -> R.string.m_aug
            9 -> R.string.m_sep
            10 -> R.string.m_oct
            11 -> R.string.m_nov
            else -> R.string.m_dec
        },
    )

    /** "Just now", "5 min ago", "2 h ago", "in 3 min", else the day and time. */
    fun relative(ts: Double): String {
        val d = now() - ts
        if (kotlin.math.abs(d) < 60) return Tr.t(R.string.just_now)
        if (d > 0 && d < 3600) return Tr.f(R.string.min_ago, (d / 60).toLong())
        if (d > 0 && d < 6 * 3600) return Tr.f(R.string.h_ago, (d / 3600).toLong())
        if (d < 0 && -d < 3600) return Tr.f(R.string.in_min, kotlin.math.ceil(-d / 60).toLong())
        return "${day(ts)} ${clock(ts)}"
    }

    /** A number with [decimals] decimals ("15.6"), as Home Assistant writes it in summaries. */
    fun number(v: Double, decimals: Int): String = "%.${decimals}f".format(Locale.ROOT, v)
}
