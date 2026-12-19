package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.ACCOUNT_COLORS
import com.egredzija.wemail.data.MAX_ACCOUNTS
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.mail.GoogleSignInState
import com.egredzija.wemail.mail.MailSync
import com.egredzija.wemail.mail.gmailProfileEmail
import com.egredzija.wemail.mail.rememberGoogleSignIn

private val PROVIDER_COLORS = mapOf(
    Provider.GMAIL to 0xFFEA4335, Provider.OUTLOOK to 0xFF1C71D8, Provider.YAHOO to 0xFF7764D8, Provider.IMAP to 0xFF77767B
)

/**
 * Dodavanje računa. Gmail: odabir Google računa s telefona → Googleov prozor za dozvolu → prva sinkronizacija.
 * Lozinka se nikad ne upisuje u WeMail.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddAccountScreen(store: Store, back: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val state by store.state.collectAsState()
    val sign = remember { GoogleSignInState() }
    var accId by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    val full = state.accounts.size >= MAX_ACCOUNTS && accId == null

    val start = rememberGoogleSignIn(sign) { picked, token ->
        val email = runCatching { gmailProfileEmail(token) }.getOrElse { throw Exception(t("Gmail nije dostupan: {0}", it.message)) }
        if (!email.equals(picked, true)) throw Exception(t("Google je vratio drugi račun ({0}).", email))
        val existing = store.value.accounts.find { it.email.equals(email, true) }
        val acc = if (existing != null) {
            store.updateAccount(existing.id) { it.copy(needsAuth = false) }; existing
        } else {
            val color = ACCOUNT_COLORS.firstOrNull { c -> store.value.accounts.none { it.color == c } } ?: ACCOUNT_COLORS.first()
            val base = email.substringBefore("@").replaceFirstChar { it.uppercase() }.take(14)
            store.addAccount(base, email, Provider.GMAIL, color) ?: throw Exception(t("Račun se ne može dodati."))
        }
        accId = acc.id
        syncing = true
        try { MailSync.syncAccount(ctx.applicationContext, store, acc.id) }
        catch (e: Exception) { sign.error = t("Račun je dodan, ali prva sinkronizacija nije uspjela: {0}", e.message) }
        syncing = false
    }

    Column(Modifier.fillMaxSize().background(wm.bg).imePadding()) {
        HeaderBar(if (accId == null) t("Dodaj račun") else t("Račun je dodan"), t("Gmail · Google prijava"),
            start = { if (!sign.busy) IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag"), onClick = back) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                full -> {
                    Text(t("Dodano je najviše {0} računa.", MAX_ACCOUNTS), color = wm.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(t("Ukloni jedan u Postavkama ako želiš dodati drugi."), color = wm.dim, fontSize = 14.sp)
                    PillButton(t("Natrag"), modifier = Modifier.fillMaxWidth(), onClick = back)
                }
                sign.busy || syncing -> {
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = wm.accentText)
                        Text(if (syncing) t("Preuzimanje mailova…") else t("Prijava preko Googlea…"), color = wm.fg, fontSize = 15.sp)
                    }
                }
                accId == null -> {
                    Text(t("Odaberi vrstu računa ({0} od {1})", state.accounts.size, MAX_ACCOUNTS), color = wm.dim, fontSize = 13.sp)
                    Provider.entries.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card)
                                .border(1.dp, if (p.ready) wm.accentText else wm.border, RoundedCornerShape(14.dp))
                                .clickable(enabled = p.ready) { start(null) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.background(Color.Transparent)) { SolidBadge(p.label, Color(PROVIDER_COLORS.getValue(p)).copy(alpha = if (p.ready) 1f else 0.4f), 40.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.label, color = if (p.ready) wm.fg else wm.dim, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(p.note, color = wm.dim, fontSize = 12.sp)
                            }
                        }
                    }
                    sign.error?.let { Text(it, color = wm.error, fontSize = 13.sp) }
                    Text(t("Odabereš Google račun s telefona i Google te pita smije li WeMail čitati i slati mail. Lozinku upisuješ samo Googleu, nikad u WeMail. ") +
                        t("Dok je aplikacija u testiranju, Google prikaže upozorenje „Google nije potvrdio ovu aplikaciju” → Nastavi."),
                        color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                else -> {
                    val acc = state.accounts.find { it.id == accId }
                    if (acc != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SolidBadge(acc.name, Color(acc.color), 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(acc.email, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(t("Gmail · {0} razgovora preuzeto", state.conversations.count { it.accountId == acc.id }), color = wm.dim, fontSize = 12.sp)
                            }
                        }
                        sign.error?.let { Text(it, color = wm.error, fontSize = 13.sp) }
                        Field(t("Naziv kartice na dnu"), acc.name, KeyboardType.Text) { v -> store.updateAccount(acc.id) { it.copy(name = v) } }
                        Text(t("Boja kartice"), color = wm.dim, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ACCOUNT_COLORS.forEach { c ->
                                Box(Modifier.size(34.dp).clip(CircleShape).border(2.dp, if (acc.color == c) wm.fg else Color.Transparent, CircleShape)
                                    .padding(3.dp).clip(CircleShape).background(fit(Color(c), Color.White, Color.Black))
                                    .clickable(role = Role.RadioButton) { store.updateAccount(acc.id) { it.copy(color = c) } })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PillButton(t("Gotovo"), modifier = Modifier.fillMaxWidth(), onClick = back)
                    }
                }
            }
        }
    }
}

/** Gumb „Prijavi se ponovno” za račun kojem je istekla Google dozvola. */
@Composable
fun ReauthButton(store: Store, accountId: String, label: String = t("Prijavi se ponovno")) {
    val ctx = LocalContext.current
    val sign = remember { GoogleSignInState() }
    val acc = store.value.accounts.find { it.id == accountId } ?: return
    val start = rememberGoogleSignIn(sign) { _, _ ->
        store.updateAccount(accountId) { it.copy(needsAuth = false) }
        runCatching { MailSync.syncAccount(ctx.applicationContext, store, accountId) }
    }
    PillButton(if (sign.busy) t("Prijava…") else label, enabled = !sign.busy) { start(acc.email) }
    sign.error?.let { Text(it, color = LocalWm.current.error, fontSize = 12.sp) }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, onChange: (String) -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = wm.dim, fontSize = 12.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(keyboardType = type),
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
    }
}
