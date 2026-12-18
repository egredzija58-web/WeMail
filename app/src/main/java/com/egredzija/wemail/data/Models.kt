package com.egredzija.wemail.data

/** Vrsta računa. U testnoj verziji prijava je lažna za sve. */
enum class Provider(val label: String, val note: String) {
    GMAIL("Gmail", "Prijava u aplikaciji, bez Google računa na telefonu"),
    OUTLOOK("Outlook / Hotmail", "Microsoft prijava"),
    YAHOO("Yahoo", "Prijava u aplikaciji"),
    IMAP("Drugi (IMAP / POP3)", "Ručne postavke poslužitelja")
}

/** Način obavijesti po računu. Svaki ima svoj Android kanal. */
enum class NotifMode(val label: String, val sub: String) {
    SYSTEM("Sistemski (zadano)", "Zvuk i vibracija kako je podešeno na telefonu"),
    QUIET("Tiho", "Obavijest se prikaže, ali bez zvuka i vibracije"),
    VIBRATE("Samo vibracija", "Bez zvuka, telefon samo zavibrira"),
    SILENT("Nečujno", "Bez skočne obavijesti, samo broj na ikoni aplikacije")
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
    val foldersOpen: Boolean = true
)

enum class AttKind(val ext: String) { IMAGE("JPG"), PNG("PNG"), VIDEO("MP4"), PDF("PDF"), DOC("DOCX"), SHEET("XLSX"), ZIP("ZIP") }

data class Attachment(
    val name: String,
    val kind: AttKind,
    val size: String,
    /** Boje za lažni prikaz slike ili videa. */
    val c1: Long = 0xFF99C1F1,
    val c2: Long = 0xFF26A269,
    val pages: List<String> = emptyList(),
    val duration: String = ""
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
    val attachments: List<Attachment> = emptyList()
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
    val group: Boolean = false
) {
    val last: Message get() = messages.last()
    val participants: List<Person> get() = messages.map { it.from }.distinctBy { it.email }
}

/** VVall-e teme: orange_egro (zadana) i egro_green, svaka u tamnoj i svijetloj verziji. */
/** Nazivi u aplikaciji: gray-orange (VVall-e orange_egro) i dark-green (VVall-e egro_green). */
enum class ThemeFamily(val label: String) { ORANGE_EGRO("gray-orange"), EGRO_GREEN("dark-green") }
enum class ThemeMode(val label: String) { SYSTEM("Sustav"), LIGHT("Svijetla"), DARK("Tamna") }

data class ListLook(
    val style: String = "standard",     // standard | rounded
    val gap: String = "none",           // none | small | medium | large
    val divider: String = "line",       // line | color | none
    val iconSize: String = "medium",    // small | medium | large
    val iconShape: String = "circle"    // circle | square | none
)

data class Settings(
    val family: ThemeFamily = ThemeFamily.ORANGE_EGRO,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "auto",
    val list: ListLook = ListLook(),
    val syncOnLaunch: Boolean = true,
    /** 0 = ručno. */
    val syncMinutes: Int = 30,
    val nightEnabled: Boolean = false,
    val nightFrom: Int = 22 * 60,
    val nightTo: Int = 7 * 60,
    val allTabName: String = "Svi"
)

const val MAX_ACCOUNTS = 3

/** Boje računa i kartica: VVall-e paleta oznaka. */
val ACCOUNT_COLORS = listOf(
    0xFFFF7800, 0xFF3584E4, 0xFF33D17A, 0xFFE01B24, 0xFF33C7DE, 0xFFC061CB, 0xFFF6D32D, 0xFFFF4FA3, 0xFF5E5C64
)
