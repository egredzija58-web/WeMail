package com.egredzija.wemail.data

import com.egredzija.wemail.i18n.t

/**
 * Vrsta računa. Gmail ide preko Gmail API-ja (Google prijava), ostali preko IMAP-a i SMTP-a.
 * Zadani poslužitelji su u [imapHost]/[smtpHost]; za „Drugi” ih upisuje korisnik.
 */
enum class Provider(private val hrLabel: String, private val hrNote: String, val ready: Boolean,
                    val imapHost: String = "", val smtpHost: String = "", val smtpPort: Int = 465) {
    GMAIL("Gmail", "Google prijava (s telefona ili u pregledniku)", true),
    OUTLOOK("Outlook / Hotmail", "Prijava Microsoft računom", true, "outlook.office365.com", "smtp-mail.outlook.com", 587),
    YAHOO("Yahoo", "IMAP · lozinka za aplikacije", true, "imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465),
    IMAP("Drugi (IMAP)", "Bilo koja adresa · postavke se pronađu same", true);

    val label: String get() = t(hrLabel)
    val note: String get() = t(hrNote)
}

/** Način obavijesti po računu. Svaki ima svoj Android kanal. */
enum class NotifMode(private val hrLabel: String, private val hrSub: String) {
    SYSTEM("Sistemski (zadano)", "Zvuk i vibracija kako je podešeno na telefonu"),
    QUIET("Tiho", "Obavijest se prikaže, ali bez zvuka i vibracije"),
    VIBRATE("Samo vibracija", "Bez zvuka, telefon samo zavibrira"),
    SILENT("Nečujno", "Bez skočne obavijesti, samo broj na ikoni aplikacije");

    val label: String get() = t(hrLabel)
    val sub: String get() = t(hrSub)
}

data class Account(
    val id: String,
    /** Naziv kartice na dnu (može se preimenovati). */
    val name: String,
    val email: String,
    val provider: Provider,
    val color: Long,
    val notif: NotifMode = NotifMode.SYSTEM,
    val pinnedFolders: Set<String> = setOf("inbox"),
    /** Jesu li mape računa otvorene u bočnom izborniku (pamti se). */
    val foldersOpen: Boolean = true,
    /** Google traži ponovnu prijavu (istekla ili opozvana dozvola). */
    val needsAuth: Boolean = false,
    /** Gmail: "gis" (Google račun s telefona) ili "browser" (prijava u pregledniku, refresh token). Ostali: "password". */
    val auth: String = "gis",
    /** IMAP/SMTP postavke (za Gmail prazno). smtpPort 465 = SSL, 587 = STARTTLS. */
    val imapHost: String = "", val imapPort: Int = 993,
    val smtpHost: String = "", val smtpPort: Int = 465,
    val user: String = "",
    /** Šifrirano Android Keystoreom: lozinka (IMAP) ili refresh token (Gmail u pregledniku). */
    val secret: String = "",
    /** Potpis (HTML) koji WeMail dodaje u nove mailove i odgovore s ovog računa. */
    val signature: String = "",
    /** Je li potpis već jednom pokušan preuzeti iz Gmaila. */
    val sigImported: Boolean = false,
    /** Vlastite mape (Gmail oznake / IMAP mape); u razgovoru folder = "c:" + naziv. */
    val folders: List<CustomFolder> = emptyList()
) {
    val isImap: Boolean get() = provider != Provider.GMAIL
}

/**
 * Pravilo za dolazne mailove: ako pošiljatelj ili tema sadrže [text], napravi [action].
 * action: archive | spam | read | bulk | pin | mute | shade | trash
 */
/** Vlastita mapa: naziv i id na poslužitelju (Gmail label id; za IMAP naziv mape). */
data class CustomFolder(val name: String, val rid: String) { val id: String get() = "c:$name" }

data class Rule(val id: String, val field: String, val text: String, val action: String, val shade: Long? = null, val on: Boolean = true)


enum class AttKind(val ext: String) { IMAGE("JPG"), PNG("PNG"), VIDEO("MP4"), PDF("PDF"), DOC("DOCX"), SHEET("XLSX"), ZIP("ZIP"), FILE("DAT") }

data class Attachment(
    val name: String,
    val kind: AttKind,
    val size: String,
    /** Boje za lažni prikaz slike ili videa. */
    val c1: Long = 0xFF99C1F1,
    val c2: Long = 0xFF26A269,
    val pages: List<String> = emptyList(),
    val duration: String = "",
    /** Gmail: id poruke i privitka za preuzimanje, te MIME vrsta. */
    val remoteMsg: String = "",
    val remoteId: String = "",
    val mime: String = "",
    /** Content-ID ugrađene slike (cid:) u HTML-u maila; takvi privici se ne prikazuju u popisu. */
    val cid: String = "",
    /** Privitak koji šaljem: content:// adresa datoteke na telefonu. */
    val local: String = ""
)

data class Person(val name: String, val email: String, val color: Long)

data class Message(
    val id: String,
    val from: Person,
    val mine: Boolean,
    val to: List<String>,
    val time: Long,
    val body: String,
    val signature: String = "",
    val quote: String = "",
    val quoteFrom: String = "",
    val attachments: List<Attachment> = emptyList(),
    /** Samo za moje mailove: sending | sent | failed. */
    val status: String = "sent",
    /** Message-ID zaglavlje (za odgovore u istom razgovoru). */
    val rfcId: String = "",
    /** Izvorni HTML maila (za prikaz cijelog maila sa slikama); prazno za čisti tekst. */
    val html: String = ""
)

data class Conversation(
    val id: String,
    val accountId: String,
    val subject: String,
    val folder: String = "inbox",
    val messages: List<Message>,
    val unread: Boolean = true,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val shade: Long? = null,
    val group: Boolean = false,
    /** Gmail thread id i njegov historyId (ako se nije promijenio, ne preuzima se ponovno). */
    val remote: String = "",
    val hist: String = "",
    /** Spremljena skica (samo na telefonu); draftFor = razgovor na koji je odgovor, ili prazno za novi mail. */
    val draft: Boolean = false,
    val draftFor: String = "",
    /** Obavijest ili newsletter (List-Unsubscribe, Gmail kategorije …): grupira se zasebno. */
    val bulk: Boolean = false
) {
    val last: Message get() = messages.last()
    val participants: List<Person> get() = messages.map { it.from }.distinctBy { it.email }
    /** Tko je započeo razgovor (prvi mail koji nije moj). */
    val starter: Person? get() = messages.firstOrNull { !it.mine }?.from
    /** Svi koji su pisali, bez mene. */
    val senders: List<Person> get() = messages.filter { !it.mine }.map { it.from }.distinctBy { it.email.lowercase() }
}

/** Blokirani pošiljatelj. Njegovi mailovi idu u Neželjenu poštu, bez obavijesti. */
data class Blocked(val email: String, val name: String, val time: Long)

/** VVall-e teme: orange_egro (zadana) i egro_green, svaka u tamnoj i svijetloj verziji. */
/** Nazivi u aplikaciji: gray-orange (VVall-e orange_egro) i dark-green (VVall-e egro_green). */
enum class ThemeFamily(val label: String) { ORANGE_EGRO("gray-orange"), EGRO_GREEN("dark-green") }
enum class ThemeMode(private val hrLabel: String) {
    SYSTEM("Sustav"), LIGHT("Svijetla"), DARK("Tamna");

    val label: String get() = t(hrLabel)
}

data class ListLook(
    val style: String = "standard",     // standard | rounded
    val gap: String = "none",           // none | small | medium | large
    val divider: String = "line",       // line | color | none
    val iconSize: String = "medium",    // small | medium | large
    val iconShape: String = "circle",   // circle | square | none
    val textSize: String = "medium"     // small | medium | large | xlarge (naslov, pošiljatelj i pregled)
)

data class Settings(
    val family: ThemeFamily = ThemeFamily.ORANGE_EGRO,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "ubuntu",
    val list: ListLook = ListLook(),
    val syncOnLaunch: Boolean = true,
    /** 0 = ručno. */
    val syncMinutes: Int = 30,
    val nightEnabled: Boolean = false,
    val nightFrom: Int = 22 * 60,
    val nightTo: Int = 7 * 60,
    val allTabName: String = "Svi",
    val blocked: List<Blocked> = emptyList(),
    /** Prvi prikaz otvorenog razgovora: default (kao dosad, Poruke) | chat | full. Gumb u razgovoru i dalje mijenja prikaz. */
    val threadView: String = "default",
    /** Jezik aplikacije: hr (zadano) | en. */
    val lang: String = "hr",
    /** Pri pokretanju provjeri ima li nova verzija na GitHubu. */
    val autoUpdate: Boolean = true,
    /** Redoslijed liste: time (zadano, najnovije prvo) | oldest | account | sender | attachments. */
    val sort: String = "time",
    /** Otvoreni mail: true = web prikaz (HTML kao u pregledniku), false = samo tekst. */
    val mailWeb: Boolean = true,
    /** Upit za rad u pozadini je već prikazan (Dopusti ili Ne sada). */
    val batteryAsked: Boolean = false,
    /** Razgovor: najnoviji mail na vrhu (true) ili na dnu. */
    val newestFirst: Boolean = true,
    /** Ručka bočnog izbornika s mapama: "right" ili "left" rub. */
    val drawerSide: String = "right",
    /** Instant obavijesti: stalna veza (IMAP IDLE) za sve račune. */
    val instant: Boolean = true,
    /** Obavijesti i newsletteri skupljeni u jedan red na vrhu liste. */
    val groupBulk: Boolean = true,
    /** Odjeljci na vrhu liste: sakriveni ili prikazani. */
    val showInbox: Boolean = true, val showPinned: Boolean = true, val showBulk: Boolean = true,
    /** Kada je odjeljak sakriven (za uskličnik „stiglo je nešto novo”). */
    /** Uvod (slajdovi) je već pogledan. */
    val onboarded: Boolean = false,
    /** Animacija slojeva (mape, razgovor, cijeli mail) i njezino trajanje u ms. */
    val layerAnim: Boolean = true,
    val layerAnimMs: Int = 500,
    val inboxHiddenAt: Long = 0, val pinnedHiddenAt: Long = 0, val bulkHiddenAt: Long = 0,
    val rules: List<Rule> = emptyList()
)


/** Zadane boje računa, redom kako se dodaju (kao u gWorku). */
val ACCOUNT_COLORS = listOf(
    0xFF3584E4, 0xFFE95420, 0xFF2EC27E, 0xFF9141AC, 0xFFE62D42, 0xFF2190A4, 0xFFC88800, 0xFFD56199, 0xFF6F8396
)
