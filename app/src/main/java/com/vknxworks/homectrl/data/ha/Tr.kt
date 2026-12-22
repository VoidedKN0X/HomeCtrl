package com.vknxworks.homectrl.data.ha

import java.util.Locale

/** Translations for code that has no screen at hand: set once by the app (to Android's resources). */
object Tr {
    var get: (Int) -> String = { "#$it" }
    var fmt: (Int, Array<out Any>) -> String = { id, a -> "#$id ${a.joinToString()}" }
    var language: () -> String = { Locale.getDefault().language }

    fun t(id: Int) = get(id)
    fun f(id: Int, vararg args: Any) = fmt(id, args)
}
