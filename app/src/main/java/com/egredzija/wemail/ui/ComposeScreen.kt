package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Store

@Composable
fun ComposeScreen(store: Store, args: Screen.Compose, back: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val state by store.state.collectAsState()
    if (state.accounts.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { back() }; return }
    var from by remember { mutableStateOf(args.accountId ?: state.accounts.first().id) }
    var pickFrom by remember { mutableStateOf(false) }
    var to by remember { mutableStateOf(args.to) }
    var subject by remember { mutableStateOf(args.subject) }
    var body by remember { mutableStateOf(args.body) }
    val acc = state.accounts.find { it.id == from } ?: state.accounts.first()
    val canSend = to.isNotBlank()

    Column(Modifier.fillMaxSize().background(wm.view).imePadding()) {
        HeaderBar(t("Novi mail"),
            start = { IconBtn(Icons.Filled.Close, t("Odustani"), onClick = back) },
            end = {
                Box(Modifier.padding(end = 4.dp).height(36.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (canSend) wm.accentFill else mix(wm.header, wm.fg, 0.12f))
                    .clickable(enabled = canSend) {
                        store.newConversation(acc.id, to.trim(), subject.trim(), body.trim())?.let { (cid, mid) ->
                            Outbox.send(store, ctx, Outbox.Item(cid, mid, acc.id, acc.name, to.trim(), subject.trim().ifBlank { t("(bez teme)") }, body.trim(), newConv = true))
                        }
                        back()
                    }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(t("Pošalji"), color = if (canSend) Color.White else wm.dim, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            })
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().clickable { pickFrom = !pickFrom }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Od"), color = wm.dim, fontSize = 14.sp, modifier = Modifier.width(52.dp))
                SolidBadge(acc.name, Color(acc.color), 22.dp)
                Spacer(Modifier.width(8.dp))
                Text("${acc.name} · ${acc.email}", color = wm.fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = wm.dim)
            }
            if (pickFrom) state.accounts.forEach { a ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { from = a.id; pickFrom = false }.padding(start = 52.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SolidBadge(a.name, Color(a.color), 22.dp); Spacer(Modifier.width(8.dp))
                    Text("${a.name} · ${a.email}", color = wm.fg, fontSize = 14.sp)
                }
            }
            Divider()
            Field(t("Za"), to, { to = it })
            Divider()
            Field(t("Tema"), subject, { subject = it }, bold = true)
            Divider()
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(18.dp)) {
            if (body.isEmpty()) Text(t("Napiši poruku…"), color = wm.dim, fontSize = 15.sp)
            BasicTextField(body, { body = it }, textStyle = TextStyle(color = wm.fg, fontSize = 15.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxSize())
        }
        Text(t("Mail se šalje preko Gmaila. 5 sekundi nakon slanja možeš ga poništiti."), color = wm.dim, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().background(wm.header).padding(14.dp))
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, bold: Boolean = false) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = wm.dim, fontSize = 14.sp, modifier = Modifier.width(52.dp))
        BasicTextField(value, onChange, singleLine = true,
            textStyle = TextStyle(color = wm.fg, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.weight(1f))
    }
}
