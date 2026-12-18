package com.egredzija.wemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.ACCOUNT_COLORS
import com.egredzija.wemail.data.FakeMail
import com.egredzija.wemail.data.MAX_ACCOUNTS
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.data.Store
import kotlinx.coroutines.delay

private val PROVIDER_COLORS = mapOf(
    Provider.GMAIL to 0xFFEA4335, Provider.OUTLOOK to 0xFF1C71D8, Provider.YAHOO to 0xFF7764D8, Provider.IMAP to 0xFF77767B
)

/** Lažni postupak dodavanja računa (testna verzija). Ništa se ne šalje na internet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddAccountScreen(store: Store, back: () -> Unit) {
    val wm = LocalWm.current
    val state by store.state.collectAsState()
    var step by remember { mutableIntStateOf(0) }  // 0 izbor, 1 podaci, 2 povezivanje, 3 gotovo
    var provider by remember { mutableStateOf(Provider.GMAIL) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var accId by remember { mutableStateOf<String?>(null) }
    val full = state.accounts.size >= MAX_ACCOUNTS && accId == null

    Column(Modifier.fillMaxSize().background(wm.bg).imePadding()) {
        HeaderBar(
            when (step) { 0 -> "Dodaj račun"; 1 -> provider.label; 2 -> "Povezivanje"; else -> "Račun je dodan" },
            "Testna verzija · lažna prijava",
            start = { if (step != 2) IconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Natrag") { if (step == 1) step = 0 else back() } }
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                full -> {
                    Text("Dodano je najviše $MAX_ACCOUNTS računa.", color = wm.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Testna verzija dopušta do $MAX_ACCOUNTS računa. Ukloni jedan u Postavkama ako želiš dodati drugi.", color = wm.dim, fontSize = 14.sp)
                    PillButton("Natrag", modifier = Modifier.fillMaxWidth(), onClick = back)
                }
                step == 0 -> {
                    Text("Odaberi vrstu računa (${state.accounts.size} od $MAX_ACCOUNTS)", color = wm.dim, fontSize = 13.sp)
                    Provider.entries.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card)
                                .border(1.dp, if (p == Provider.GMAIL) wm.accentText else wm.border, RoundedCornerShape(14.dp))
                                .clickable { provider = p; step = 1 }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SolidBadge(p.label, Color(PROVIDER_COLORS.getValue(p)), 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.label, color = wm.fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(p.note, color = wm.dim, fontSize = 12.sp)
                            }
                        }
                    }
                    Text("U ovoj verziji prijava je lažna: upiši bilo koju adresu, lozinka se ne provjerava i ne sprema.", color = wm.dim, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp))
                }
                step == 1 -> {
                    Field("Adresa e-pošte", email, KeyboardType.Email) { email = it }
                    Field("Lozinka (lažna, ne sprema se)", password, KeyboardType.Password, secret = true) { password = it }
                    if (provider == Provider.IMAP) Field("IMAP poslužitelj", server, KeyboardType.Uri) { server = it }
                    Spacer(Modifier.height(6.dp))
                    PillButton("Prijavi se", enabled = email.contains("@"), modifier = Modifier.fillMaxWidth()) { password = ""; step = 2 }
                }
                step == 2 -> {
                    LaunchedEffect(Unit) {
                        for (i in 1..3) { progress = i; delay(700) }
                        val color = ACCOUNT_COLORS.firstOrNull { c -> store.value.accounts.none { it.color == c } } ?: ACCOUNT_COLORS.first()
                        val name = when (provider) {
                            Provider.GMAIL -> "Osobni"; Provider.OUTLOOK -> "Outlook"; Provider.YAHOO -> "Yahoo"; Provider.IMAP -> "Posao"
                        }.let { n -> if (store.value.accounts.any { it.name == n }) "$n ${store.value.accounts.size + 1}" else n }
                        val acc = store.addAccount(name, email, provider, color)
                        if (acc != null) { accId = acc.id; FakeMail.generate(store, listOf(acc.id), 3..5) }
                        step = 3
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = wm.accentText)
                        listOf("Povezivanje s poslužiteljem…", "Provjera prijave…", "Preuzimanje mapa…").forEachIndexed { i, t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (progress > i + 1) Icon(Icons.Outlined.Check, null, tint = wm.accentText, modifier = Modifier.size(18.dp))
                                else Box(Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(t, color = if (progress >= i + 1) wm.fg else wm.dim, fontSize = 14.sp)
                            }
                        }
                    }
                }
                else -> {
                    val acc = state.accounts.find { it.id == accId }
                    if (acc != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SolidBadge(acc.name, Color(acc.color), 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(acc.email, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("${acc.provider.label} · dodano nekoliko lažnih mailova", color = wm.dim, fontSize = 12.sp)
                            }
                        }
                        Field("Naziv kartice na dnu", acc.name, KeyboardType.Text) { v -> store.updateAccount(acc.id) { it.copy(name = v) } }
                        Text("Boja kartice", color = wm.dim, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ACCOUNT_COLORS.forEach { c ->
                                Box(Modifier.size(34.dp).clip(CircleShape).border(2.dp, if (acc.color == c) wm.fg else Color.Transparent, CircleShape)
                                    .padding(3.dp).clip(CircleShape).background(fit(Color(c), Color.White, Color.Black))
                                    .clickable(role = Role.RadioButton) { store.updateAccount(acc.id) { it.copy(color = c) } })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PillButton("Gotovo", modifier = Modifier.fillMaxWidth(), onClick = back)
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, secret: Boolean = false, onChange: (String) -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = wm.dim, fontSize = 12.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(keyboardType = type),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
    }
}
