package com.egredzija.wemail.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Jezik aplikacije: "hr" (zadano) ili "en". Promjena odmah osvježi sve ekrane. */
object I18n {
    var lang by mutableStateOf("hr")
}

/** Prevedi hrvatski tekst [hr] na odabrani jezik i umetni [args] na mjesta {0}, {1} … */
fun t(hr: String, vararg args: Any?): String {
    var s = if (I18n.lang == "en") EN[hr] ?: hr else hr
    args.forEachIndexed { i, a -> s = s.replace("{$i}", a?.toString() ?: "") }
    return s
}
