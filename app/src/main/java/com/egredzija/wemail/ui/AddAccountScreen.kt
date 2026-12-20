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
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.mail.GoogleSignInState
import com.egredzija.wemail.mail.Crypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.egredzija.wemail.mail.MailSync
import com.egredzija.wemail.mail.gmailProfileEmail
import com.egredzija.wemail.mail.rememberGoogleSignIn

private val PROVIDER_COLORS = mapOf(
    Provider.GMAIL to 0xFFEA4335, Provider.OUTLOOK to 0xFF1C71D8, Provider.YAHOO to 0xFF7764D8, Provider.IMAP to 0xFF77767B
)

/**
 * Dodavanje računa.
 * Gmail: Google račun s telefona (Google Play usluge) ili prijava u pregledniku (OAuth, račun ne mora biti na telefonu).
 * Yahoo, Outlook i drugi: IMAP + SMTP s lozinkom (za Yahoo i Outlook lozinka za aplikacije); lozinka se sprema šifrirano.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddAccountScreen(store: Store, back: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val state by store.state.collectAsState()
    val sign = remember { GoogleSignInState() }
    var accId by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<Provider?>(null) }

    fun nextColor() = ACCOUNT_COLORS.firstOrNull { c -> store.value.accounts.none { it.color == c } } ?: ACCOUNT_COLORS[store.value.accounts.size % ACCOUNT_COLORS.size]
    fun baseName(email: String) = email.substringBefore("@").replaceFirstChar { it.uppercase() }.take(14)
    suspend fun firstSync(id: String) {
        accId = id; syncing = true
        try { MailSync.syncAccount(ctx.applicationContext, store, id) }
        catch (e: Exception) { sign.error = t("Račun je dodan, ali prva sinkronizacija nije uspjela: {0}", e.message) }
        syncing = false
        com.egredzija.wemail.sync.PushService.refresh(ctx, restart = true)
        // Potpis iz Gmaila (ako postoji) preuzme se odmah.
        runCatching { MailSync.importSignature(ctx.applicationContext, store, id) }
    }

    val startPhone = rememberGoogleSignIn(sign) { picked, token ->
        val email = runCatching { gmailProfileEmail(token) }.getOrElse { throw Exception(t("Gmail nije dostupan: {0}", it.message)) }
        if (!email.equals(picked, true)) throw Exception(t("Google je vratio drugi račun ({0}).", email))
        val existing = store.value.accounts.find { it.email.equals(email, true) }
        val acc = existing?.also { store.updateAccount(it.id) { a -> a.copy(needsAuth = false, auth = "gis") } }
            ?: store.addAccount(baseName(email), email, Provider.GMAIL, nextColor()) { it.copy(auth = "gis") } ?: throw Exception(t("Račun se ne može dodati."))
        firstSync(acc.id)
    }

    fun startBrowser() {
        sign.error = null; sign.busy = true
        scope.launch {
            try {
                val (email, refresh, _) = com.egredzija.wemail.mail.OAuthBrowser.signIn(ctx)
                val enc = withContext(Dispatchers.IO) { Crypto.encrypt(refresh) }
                val existing = store.value.accounts.find { it.email.equals(email, true) }
                val acc = existing?.also { store.updateAccount(it.id) { a -> a.copy(needsAuth = false, auth = "browser", secret = enc) } }
                    ?: store.addAccount(baseName(email), email, Provider.GMAIL, nextColor()) { it.copy(auth = "browser", secret = enc) } ?: throw Exception(t("Račun se ne može dodati."))
                sign.busy = false
                firstSync(acc.id)
            } catch (e: Exception) { sign.error = e.message ?: t("Prijava nije uspjela."); sign.busy = false }
        }
    }

    /** Outlook / Hotmail / Microsoft 365: prijava u pregledniku, pa IMAP i SMTP s tokenom. */
    fun startMicrosoft(hint: String? = null) {
        sign.error = null; sign.busy = true
        scope.launch {
            try {
                val ms = com.egredzija.wemail.mail.MsOAuth
                val (email, refresh, _) = ms.signIn(ctx, hint)
                val enc = withContext(Dispatchers.IO) { Crypto.encrypt(refresh) }
                fun Account.ms() = copy(auth = "ms", secret = enc, needsAuth = false, imapHost = ms.IMAP_HOST, imapPort = 993,
                    smtpHost = ms.SMTP_HOST, smtpPort = 587, user = "")
                withContext(Dispatchers.IO) { com.egredzija.wemail.mail.ImapMail.test(Account("probe", "", email, Provider.OUTLOOK, 0).ms()) }
                val existing = store.value.accounts.find { it.email.equals(email, true) }
                val acc = existing?.also { store.updateAccount(it.id) { a -> a.ms() } }
                    ?: store.addAccount(baseName(email), email, Provider.OUTLOOK, nextColor()) { it.ms() } ?: throw Exception(t("Račun se ne može dodati."))
                sign.busy = false
                firstSync(acc.id)
            } catch (e: Exception) { sign.error = e.message ?: t("Prijava nije uspjela."); sign.busy = false }
        }
    }

    Column(Modifier.fillMaxSize().background(wm.bg).imePadding()) {
        HeaderBar(if (accId == null) (form?.label ?: t("Dodaj račun")) else t("Račun je dodan"), null,
            start = { if (!sign.busy) IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag")) { if (form != null && accId == null) form = null else back() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                sign.busy || syncing -> {
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = wm.accentText)
                        Text(if (syncing) t("Preuzimanje mailova…") else t("Prijava…"), color = wm.fg, fontSize = 15.sp)
                        if (!syncing && form == null) Text(t("Dovrši prijavu u pregledniku, pa se vrati u WeMail."), color = wm.dim, fontSize = 13.sp)
                    }
                }
                accId == null && form == null -> {
                    Text(t("Odaberi vrstu računa"), color = wm.dim, fontSize = 13.sp)
                    // Gmail: dva načina prijave
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card).border(1.dp, wm.accentText, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SolidBadge("Gmail", Color(PROVIDER_COLORS.getValue(Provider.GMAIL)), 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Gmail", color = wm.fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(Provider.GMAIL.note, color = wm.dim, fontSize = 12.sp)
                            }
                        }
                        PillButton(t("Google račun s telefona"), modifier = Modifier.fillMaxWidth()) { startPhone(null) }
                        PillButton(t("Prijava u pregledniku"), primary = false, modifier = Modifier.fillMaxWidth()) { startBrowser() }
                    }
                    Provider.entries.filter { it != Provider.GMAIL }.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(14.dp))
                                .clickable { sign.error = null; form = p }.padding(12.dp),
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
                    sign.error?.let { Text(it, color = wm.error, fontSize = 13.sp) }
                    Text(t("„Google račun s telefona” koristi račun koji je već dodan na telefon. „Prijava u pregledniku” otvara Googleovu stranicu za prijavu, pa račun ne mora biti na telefonu. Lozinku za Gmail nikad ne upisuješ u WeMail. Dok Google ne potvrdi aplikaciju, prikaže upozorenje „Google nije potvrdio ovu aplikaciju” → Napredno → Idi na WeMail."),
                        color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                accId == null -> {
                    if (form == Provider.OUTLOOK && com.egredzija.wemail.mail.MsOAuth.configured) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card).border(1.dp, wm.accentText, RoundedCornerShape(14.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(t("Outlook.com, Hotmail, Live i Microsoft 365"), color = wm.fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(t("Otvara se Microsoftova stranica za prijavu. Lozinku upisuješ samo Microsoftu, ne u WeMail."), color = wm.dim, fontSize = 12.sp)
                            PillButton(t("Prijava Microsoft računom"), modifier = Modifier.fillMaxWidth()) { startMicrosoft() }
                        }
                        Text(t("Poslovni Exchange s lozinkom:"), color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    ImapForm(store, form!!, sign, onAdded = { id -> scope.launch { firstSync(id) } }, onMicrosoft = { startMicrosoft(it) })
                }
                else -> {
                    val acc = state.accounts.find { it.id == accId }
                    if (acc != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SolidBadge(acc.name, Color(acc.color), 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(acc.email, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(t("{0} · {1} razgovora preuzeto", acc.provider.label, state.conversations.count { it.accountId == acc.id }), color = wm.dim, fontSize = 12.sp)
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

/** Obrazac za IMAP račun (Yahoo, Outlook ili vlastiti poslužitelj). */
@Composable
private fun ImapForm(store: Store, p: Provider, sign: GoogleSignInState, onAdded: (String) -> Unit, onMicrosoft: (String) -> Unit = {}) {
    val wm = LocalWm.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var imapHost by remember { mutableStateOf(p.imapHost) }
    var imapPort by remember { mutableStateOf("993") }
    var smtpHost by remember { mutableStateOf(p.smtpHost) }
    var smtpPort by remember { mutableStateOf(p.smtpPort.toString()) }
    var testing by remember { mutableStateOf(false) }
    val custom = p == Provider.IMAP
    // Automatsko traženje postavki prema adresi (samo za „Drugi”).
    var auto by remember { mutableStateOf<com.egredzija.wemail.mail.AutoConfig.Result?>(null) }
    var looking by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    val domain = email.substringAfter("@", "").lowercase()
    if (custom) androidx.compose.runtime.LaunchedEffect(domain) {
        auto = null; looking = false
        if (!domain.contains(".") || domain.substringAfterLast(".").length < 2) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        looking = true
        val res = com.egredzija.wemail.mail.AutoConfig.lookup(email)
        looking = false; auto = res
        if (res.kind == com.egredzija.wemail.mail.AutoConfig.Kind.OK) {
            imapHost = res.imapHost; imapPort = res.imapPort.toString(); smtpHost = res.smtpHost; smtpPort = res.smtpPort.toString()
            if (res.localUser && user.isBlank()) user = email.substringBefore("@")
        } else if (res.kind == com.egredzija.wemail.mail.AutoConfig.Kind.NONE) manual = true
    }

    Text(when (p) {
        Provider.YAHOO -> t("Yahoo traži lozinku za aplikacije: Yahoo račun → Sigurnost računa → Generiraj lozinku za aplikaciju. Običnu lozinku Yahoo ne prihvaća.")
        Provider.OUTLOOK -> if (com.egredzija.wemail.mail.MsOAuth.configured) t("Samo za poslužitelje koji još dopuštaju IMAP s lozinkom.")
            else t("Microsoft je za Outlook.com i Hotmail isključio prijavu lozinkom preko IMAP-a. Takvi računi trebaju Microsoft prijavu (kao Google prijava za Gmail), koja se tek dodaje. Poslovni Exchange poslužitelji s uključenim IMAP-om mogu raditi i ovako.")
        else -> t("Upiši adresu i lozinku, a WeMail sam pronađe postavke poslužitelja. Ako ih ne pronađe, upiši ih ručno.")
    }, color = wm.dim, fontSize = 12.sp)
    Field(t("Adresa e-pošte"), email, KeyboardType.Email) { email = it.trim() }
    Field(if (custom) t("Lozinka") else t("Lozinka za aplikacije"), pass, KeyboardType.Password, secret = true) { pass = it }
    if (custom) {
        val a = auto
        val (msg, col) = when {
            looking -> t("Tražim postavke za {0}…", domain) to wm.dim
            a == null -> null to wm.dim
            a.kind == com.egredzija.wemail.mail.AutoConfig.Kind.OK -> t("Postavke pronađene ({0}): IMAP {1}:{2}, SMTP {3}:{4}", a.source, a.imapHost, a.imapPort, a.smtpHost, a.smtpPort) to wm.success
            a.kind == com.egredzija.wemail.mail.AutoConfig.Kind.GMAIL -> t("Ovo je Google adresa. Vrati se i odaberi Gmail.") to wm.error
            a.kind == com.egredzija.wemail.mail.AutoConfig.Kind.MICROSOFT -> t("Ovo je Microsoft adresa (Outlook/Hotmail ili Microsoft 365). Microsoft traži svoju prijavu, koja se tek dodaje.") to wm.error
            a.kind == com.egredzija.wemail.mail.AutoConfig.Kind.POP_ONLY -> t("Ovaj pružatelj nudi samo POP3. WeMail zasad radi s IMAP-om.") to wm.error
            else -> t("Postavke nisu pronađene, upiši ih ručno.") to wm.dim
        }
        if (msg != null) Text(msg, color = col, fontSize = 13.sp)
        if (a?.kind == com.egredzija.wemail.mail.AutoConfig.Kind.MICROSOFT && com.egredzija.wemail.mail.MsOAuth.configured)
            PillButton(t("Prijava Microsoft računom"), modifier = Modifier.fillMaxWidth()) { onMicrosoft(email) }
        Text(if (manual) t("Sakrij postavke poslužitelja") else t("Postavke poslužitelja"), color = wm.accentText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { manual = !manual }.padding(vertical = 6.dp))
    }
    if (custom && manual) {
        Field(t("Korisničko ime (ako nije adresa)"), user, KeyboardType.Text) { user = it.trim() }
        Field(t("IMAP poslužitelj"), imapHost, KeyboardType.Uri) { imapHost = it.trim() }
        Field(t("IMAP port"), imapPort, KeyboardType.Number) { imapPort = it.filter(Char::isDigit) }
        Field(t("SMTP poslužitelj"), smtpHost, KeyboardType.Uri) { smtpHost = it.trim() }
        Field(t("SMTP port"), smtpPort, KeyboardType.Number) { smtpPort = it.filter(Char::isDigit) }
    }
    sign.error?.let { Text(it, color = wm.error, fontSize = 13.sp) }
    val ok = email.contains("@") && pass.isNotEmpty() && imapHost.isNotBlank() && smtpHost.isNotBlank() && !testing
    PillButton(if (testing) t("Provjera prijave…") else t("Prijavi se"), enabled = ok, modifier = Modifier.fillMaxWidth()) {
        testing = true; sign.error = null
        scope.launch {
            try {
                val acc = withContext(Dispatchers.IO) {
                    val probe = com.egredzija.wemail.data.Account("probe", "", email, p, 0, auth = "password",
                        imapHost = imapHost, imapPort = imapPort.toIntOrNull() ?: 993, smtpHost = smtpHost, smtpPort = smtpPort.toIntOrNull() ?: 465,
                        user = user, secret = Crypto.encrypt(pass))
                    com.egredzija.wemail.mail.ImapMail.test(probe)
                    probe
                }
                if (store.value.accounts.any { it.email.equals(email, true) }) throw Exception(t("Taj račun je već dodan."))
                val color = ACCOUNT_COLORS.firstOrNull { c -> store.value.accounts.none { it.color == c } } ?: ACCOUNT_COLORS[store.value.accounts.size % ACCOUNT_COLORS.size]
                val added = store.addAccount(if (p == Provider.IMAP) email.substringAfter("@").substringBefore(".").replaceFirstChar { it.uppercase() } else p.label,
                    email, p, color) { it.copy(auth = "password", imapHost = acc.imapHost, imapPort = acc.imapPort, smtpHost = acc.smtpHost, smtpPort = acc.smtpPort, user = acc.user, secret = acc.secret) }
                    ?: throw Exception(t("Račun se ne može dodati."))
                pass = ""
                onAdded(added.id)
            } catch (e: com.egredzija.wemail.mail.NeedsAuth) {
                sign.error = t("Prijava odbijena: provjeri adresu i lozinku.")
            } catch (e: Exception) {
                val m = e.message ?: e.javaClass.simpleName
                sign.error = if (m.contains("No login methods", true) || m.contains("AUTHENTICATE", true))
                    t("Poslužitelj ne prihvaća prijavu lozinkom. Za Outlook i Hotmail treba Microsoft prijava.")
                else t("Spajanje nije uspjelo: {0}", m)
            }
            testing = false
        }
    }
}

/** Gumb „Prijavi se ponovno” za račun kojem je istekla dozvola ili je promijenjena lozinka. */
@Composable
fun ReauthButton(store: Store, accountId: String, label: String = t("Prijavi se ponovno")) {
    val ctx = LocalContext.current
    val wm = LocalWm.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sign = remember { GoogleSignInState() }
    var askPass by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }
    val acc = store.value.accounts.find { it.id == accountId } ?: return
    val startPhone = rememberGoogleSignIn(sign) { _, _ ->
        store.updateAccount(accountId) { it.copy(needsAuth = false) }
        runCatching { MailSync.syncAccount(ctx.applicationContext, store, accountId) }
    }
    PillButton(if (sign.busy) t("Prijava…") else label, enabled = !sign.busy) {
        when (acc.auth) {
            "browser" -> { sign.busy = true; sign.error = null; scope.launch {
                try {
                    val (email, refresh, _) = com.egredzija.wemail.mail.OAuthBrowser.signIn(ctx, acc.email)
                    if (!email.equals(acc.email, true)) throw Exception(t("Google je vratio drugi račun ({0}).", email))
                    val enc = withContext(Dispatchers.IO) { Crypto.encrypt(refresh) }
                    store.updateAccount(accountId) { it.copy(secret = enc, needsAuth = false) }
                    runCatching { MailSync.syncAccount(ctx.applicationContext, store, accountId) }
                } catch (e: Exception) { sign.error = e.message }
                sign.busy = false
            } }
            "password" -> askPass = true
            "ms" -> { sign.busy = true; sign.error = null; scope.launch {
                try {
                    val (email, refresh, _) = com.egredzija.wemail.mail.MsOAuth.signIn(ctx, acc.email)
                    if (!email.equals(acc.email, true)) throw Exception(t("Microsoft je vratio drugi račun ({0}).", email))
                    val enc = withContext(Dispatchers.IO) { Crypto.encrypt(refresh) }
                    store.updateAccount(accountId) { it.copy(secret = enc, needsAuth = false) }
                    runCatching { MailSync.syncAccount(ctx.applicationContext, store, accountId) }
                } catch (e: Exception) { sign.error = e.message }
                sign.busy = false
            } }
            else -> startPhone(acc.email)
        }
    }
    sign.error?.let { Text(it, color = wm.error, fontSize = 12.sp) }
    if (askPass) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askPass = false; pass = "" },
        title = { Text(acc.email) },
        text = { Field(if (acc.provider == Provider.IMAP) t("Lozinka") else t("Lozinka za aplikacije"), pass, KeyboardType.Password, secret = true) { pass = it } },
        confirmButton = { androidx.compose.material3.TextButton(enabled = pass.isNotEmpty(), onClick = {
            val p = pass; askPass = false; pass = ""; sign.busy = true
            scope.launch {
                try {
                    val enc = withContext(Dispatchers.IO) { Crypto.encrypt(p).also { com.egredzija.wemail.mail.ImapMail.test(acc.copy(secret = it)) } }
                    store.updateAccount(accountId) { it.copy(secret = enc, needsAuth = false) }
                    runCatching { MailSync.syncAccount(ctx.applicationContext, store, accountId) }
                } catch (e: Exception) { sign.error = t("Prijava odbijena: provjeri adresu i lozinku.") }
                sign.busy = false
            }
        }) { Text(t("Prijavi se")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { askPass = false; pass = "" }) { Text(t("Odustani")) } }
    )
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, secret: Boolean = false, onChange: (String) -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = wm.dim, fontSize = 12.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(keyboardType = type),
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
    }
}
