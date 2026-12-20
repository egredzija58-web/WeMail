@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.egredzija.wemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Person
import com.egredzija.wemail.i18n.t
import java.text.Normalizer

private val EMAIL_RE = Regex("^[^\\s@,;<>\"]+@[^\\s@,;<>\"]+\\.[A-Za-z]{2,}$")

/** "Ana <ana@x.hr>" ili "ana@x.hr" → ana@x.hr */
fun cleanAddr(token: String): String {
    val s = token.trim()
    val inside = Regex("<([^>]+)>").find(s)?.groupValues?.get(1)
    return (inside ?: s).trim().trim('"', '\'')
}

fun isEmail(s: String) = EMAIL_RE.matches(s.trim())

private val ADDR_IN_TEXT = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

/**
 * Sve adrese iz svih mailova: pošiljatelji, primatelji (Za i Kopija) i adrese spomenute u tekstu maila.
 * Poredak: kome sam pisao, pa koliko se često adresa pojavljuje, pa koliko je nedavno.
 */
fun collectContacts(convs: List<com.egredzija.wemail.data.Conversation>, own: Set<String>): List<Person> {
    class C(var name: String, var color: Long?, var score: Int, var last: Long)
    val map = HashMap<String, C>()
    fun put(raw: String, name: String?, color: Long?, w: Int, time: Long) {
        val e = cleanAddr(raw).trimEnd('.').lowercase()
        if (!isEmail(e) || e in own) return
        val c = map.getOrPut(e) { C("", null, 0, 0) }
        if (c.name.isBlank() && !name.isNullOrBlank() && name != "Ja" && !name.contains("@")) c.name = name
        if (c.color == null) c.color = color
        c.score += w; if (time > c.last) c.last = time
    }
    for (cv in convs) for (m in cv.messages) {
        if (!m.mine) put(m.from.email, m.from.name, m.from.color, 3, m.time)
        m.to.forEach { put(it, null, null, if (m.mine) 10 else 1, m.time) }
        for (txt in listOf(m.body, m.quote, m.signature, m.html)) if (txt.contains('@'))
            ADDR_IN_TEXT.findAll(txt).forEach { put(it.value, null, null, 1, m.time) }
    }
    return map.entries.sortedWith(compareByDescending<Map.Entry<String, C>> { it.value.score }.thenByDescending { it.value.last })
        .map { (e, c) -> Person(c.name, e, c.color ?: (0xFF000000 or (e.hashCode().toLong() and 0xFFFFFF))) }
}

private fun fold(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd')

/** Polje primatelja: valjane adrese postaju zaobljeni čipovi (kao u Gmailu), uz prijedloge iz dosadašnjih mailova. */
@Composable
fun RecipientField(label: String, chips: SnapshotStateList<String>, input: String, onInput: (String) -> Unit, people: List<Person>,
                   focus: androidx.compose.ui.focus.FocusRequester? = null) {
    val wm = LocalWm.current
    var focused by remember { mutableStateOf(false) }
    val byEmail = remember(people) { people.associateBy { it.email.lowercase() } }

    fun add(token: String) {
        val a = cleanAddr(token)
        if (a.isNotBlank() && chips.none { it.equals(a, true) }) chips += a
    }
    fun commit() { if (input.isNotBlank()) { add(input); onInput("") } }
    fun change(v: String) {
        // Zarez, točka-zarez i novi red uvijek zatvaraju adresu; razmak samo kad je adresa valjana (da se ime može tražiti).
        val parts = v.split(',', ';', '\n')
        parts.dropLast(1).forEach { if (it.isNotBlank()) add(it) }
        var rest = parts.last()
        if (rest.endsWith(" ") && isEmail(cleanAddr(rest))) { add(rest); rest = "" }
        onInput(rest.trimStart())
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
            Text(label, color = wm.dim, fontSize = 14.sp, modifier = Modifier.width(52.dp).padding(top = 6.dp))
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.toList().forEach { addr ->
                    val ok = isEmail(addr)
                    val p = byEmail[addr.lowercase()]
                    Row(Modifier.clip(RoundedCornerShape(16.dp))
                        .background(if (ok) mix(wm.view, wm.fg, 0.08f) else mix(wm.view, wm.error, 0.15f))
                        .border(1.dp, if (ok) mix(wm.view, wm.fg, 0.14f) else wm.error, RoundedCornerShape(16.dp))
                        // Dodir vraća adresu u polje za ispravak.
                        .clickable { chips.remove(addr); commit(); onInput(addr) }
                        .padding(start = 3.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        SolidBadge((p?.name ?: addr), Color(p?.color ?: (0xFF000000 or (addr.lowercase().hashCode().toLong() and 0xFFFFFF))), 22.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(p?.name?.takeIf { it.isNotBlank() && it != addr } ?: addr, color = if (ok) wm.fg else wm.error, fontSize = 14.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                        Icon(Icons.Filled.Close, t("Ukloni primatelja {0}", addr), tint = wm.dim,
                            modifier = Modifier.padding(start = 2.dp).size(26.dp).clip(RoundedCornerShape(13.dp)).clickable { chips.remove(addr) }.padding(5.dp))
                    }
                }
                BasicTextField(input, ::change, singleLine = true,
                    textStyle = TextStyle(color = wm.fg, fontSize = 15.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { if (input.isNotBlank()) commit() else defaultKeyboardAction(ImeAction.Next) }),
                    cursorBrush = SolidColor(wm.accentText),
                    modifier = Modifier.weight(1f).widthIn(min = 120.dp).padding(vertical = 5.dp)
                        .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                        .onFocusChanged { f -> if (focused && !f.isFocused) commit(); focused = f.isFocused }
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && input.isEmpty() && chips.isNotEmpty()) { chips.removeAt(chips.lastIndex); true } else false
                        })
            }
        }
        // Prijedlozi iz dosadašnjih mailova
        val q = fold(input.trim())
        if (focused && q.isNotEmpty()) {
            val hits = people.filter { p -> chips.none { it.equals(p.email, true) } && (fold(p.name).contains(q) || fold(p.email).contains(q)) }.take(6)
            hits.forEach { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { add(p.email); onInput("") }.padding(start = 52.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SolidBadge(p.name.ifBlank { p.email }, Color(p.color), 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        if (p.name.isNotBlank() && p.name != p.email) Text(p.name, color = wm.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(p.email, color = wm.dim, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
