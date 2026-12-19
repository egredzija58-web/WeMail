package com.egredzija.wemail.data

import java.util.UUID
import kotlin.random.Random

/**
 * Generator lažnih mailova za testnu verziju 0.0.x.
 * Svaka sinkronizacija doda nekoliko novih mailova; dio njih su odgovori u postojećim razgovorima.
 */
object FakeMail {
    private val PEOPLE = listOf(
        Person("Marko Horvat", "marko.horvat@gmail.com", 0xFFED5B00),
        Person("Ana Kovač", "ana.kovac@kovac-trgovina.hr", 0xFFC64600),
        Person("Ivana Babić", "ivana.babic@gmail.com", 0xFF9141AC),
        Person("Petra Novak", "petra.novak@outlook.com", 0xFF2190A4),
        Person("Tomislav Jurić", "tomislav@tvrtka.hr", 0xFF1C71D8),
        Person("Dario Kos", "dario.kos@tvrtka.hr", 0xFF9141AC),
        Person("Lucija Perić", "racunovodstvo@tvrtka.hr", 0xFF26A269),
        Person("Sara Perić", "sara.peric@yahoo.com", 0xFFD56199),
        Person("Luka Marić", "luka.maric@gmail.com", 0xFF3A944A),
        Person("Maja Radić", "maja.radic@outlook.com", 0xFFC88800),
        Person("Ivan Vuković", "ivan.vukovic@tvrtka.hr", 0xFF6F8396),
        Person("Nina Šarić", "nina.saric@gmail.com", 0xFFE62D42)
    )
    private val SERVICES = listOf(
        Person("HEP", "racuni@hep.hr", 0xFF2190A4),
        Person("GitHub", "noreply@github.com", 0xFF3D3846),
        Person("Konzum klik", "info@konzum.hr", 0xFFC01C28),
        Person("HZZO", "obavijesti@hzzo.hr", 0xFF1C71D8),
        Person("Booking.com", "noreply@booking.com", 0xFF1A5FB4)
    )

    private class Topic(val subject: String, val group: Boolean, val first: String, val replies: List<String>)

    private val TOPICS = listOf(
        Topic("Plan za vikend", true, "Bok svima! Subota u 10 na Sljeme? Ako vrijeme bude dobro, krenuli bismo od žičare i spustili se na ručak.",
            listOf("Ja sam za! Mogu li povesti još jednu osobu?", "Dolazim oko 10:30, imam obavezu ujutro.", "Super. Javite do petka tko još ide, da znam za stol.")),
        Topic("Redizajn web stranice – ponuda", true, "Dobro jutro, kao što smo dogovorili, šaljem zahtjeve za novu web stranicu i okvirni budžet.",
            listOf("Hvala! Prva verzija ponude je u privitku.", "Evo prvih skica naslovnice i stranice proizvoda.", "Sviđa nam se smjer, dvije sitnice sam zaokružila.")),
        Topic("Sastanak u ponedjeljak", true, "Pomaknuli smo sastanak na 9:30, ista soba. Molim potvrdite dolazak.",
            listOf("Potvrđujem, vidimo se.", "Ja kasnim desetak minuta, krenite bez mene.")),
        Topic("Rođendan u nedjelju", true, "Ne zaboravite, počinjemo u 17h kod mene. Ponesite dobro raspoloženje!",
            listOf("Dolazim! Trebam li nešto ponijeti?", "Može kolač, ja ću piće.")),
        Topic("Knjiga koju sam spomenula", false, "Evo naslova knjige o kojoj smo pričale, mislim da će ti se svidjeti.",
            listOf("Hvala, naručila sam je!", "Javi kako ti se čini kad pročitaš.")),
        Topic("Re: Ugovor", false, "Potpisano i skenirano, u privitku.", listOf("Hvala, zaprimljeno.")),
        Topic("Fotke s izleta", true, "Evo nekoliko fotki s izleta, super je bilo!", listOf("Prekrasne su, šaljem i svoje.", "Ova druga mi je najbolja.")),
        Topic("Pitanje oko projekta", false, "Imaš li pet minuta danas da prođemo kroz plan za idući tjedan?", listOf("Može u 14h?", "Odgovara, javim se."))
    )

    private class Notice(val subject: String, val body: String)

    private val NOTICES = listOf(
        Notice("Vaš račun za studeni", "Račun je dostupan u korisničkom pretincu na www.hep.hr. Rok plaćanja je 15 dana."),
        Notice("[wemail] Novi pull request", "Dodana tamna tema za ekran postavki. Pregledaj promjene: https://github.com/egredzija58-web/WeMail/pulls"),
        Notice("Narudžba je dostavljena", "Hvala na kupnji! Ocijenite dostavu."),
        Notice("Podsjetnik: produljenje osiguranja", "Vaša polica ističe za 14 dana."),
        Notice("Potvrda rezervacije", "Vaša rezervacija je potvrđena. Lokacija: https://maps.google.com/?q=Zagreb Veselimo se vašem dolasku!")
    )

    private val SIGS = listOf("Pozdrav", "Lp", "Srdačan pozdrav", "Hvala")

    private fun attachments(r: Random): List<Attachment> {
        if (r.nextInt(100) > 35) return emptyList()
        val n = 1 + r.nextInt(3)
        val palette = listOf(
            0xFF99C1F1 to 0xFF26A269, 0xFFF9C78B to 0xFF865E3C, 0xFFF6D32D to 0xFFC64600, 0xFFDEDDDA to 0xFF1C71D8
        )
        return (1..n).map {
            when (r.nextInt(6)) {
                0 -> palette.random(r).let { (a, b) -> Attachment("IMG_${2000 + r.nextInt(900)}.jpg", AttKind.IMAGE, "${1 + r.nextInt(3)},${r.nextInt(10)} MB", a, b) }
                1 -> palette.random(r).let { (a, b) -> Attachment("Skica-${1 + r.nextInt(9)}.png", AttKind.PNG, "${200 + r.nextInt(900)} KB", a, b) }
                2 -> Attachment("Video-${r.nextInt(99)}.mp4", AttKind.VIDEO, "${5 + r.nextInt(30)} MB", 0xFF3D3846, 0xFFC64600, duration = "${r.nextInt(3)}:${(10 + r.nextInt(49))}")
                3 -> Attachment(listOf("Ponuda", "Ruta", "Predracun", "Zahtjevi").random(r) + ".pdf", AttKind.PDF, "${100 + r.nextInt(900)} KB",
                    pages = List(1 + r.nextInt(4)) { i -> if (i == 0) "Sadržaj" else "Poglavlje $i" })
                4 -> Attachment("Tablica-${2026 + r.nextInt(2)}.xlsx", AttKind.SHEET, "${50 + r.nextInt(200)} KB")
                else -> Attachment("Dokument.docx", AttKind.DOC, "${80 + r.nextInt(300)} KB")
            }
        }
    }

    /**
     * Doda nove lažne mailove. [count] koliko po računu.
     * Vraća nove poruke kao (razgovor, poruka) radi obavijesti.
     */
    fun generate(store: Store, accountIds: List<String>, perAccount: IntRange, r: Random = Random.Default): List<Pair<Conversation, Message>> {
        val out = mutableListOf<Pair<Conversation, Message>>()
        store.update { s ->
            var convs = s.conversations
            val blocked = s.settings.blocked.map { it.email.lowercase() }.toSet()
            fun Person.isBlocked() = email.lowercase() in blocked
            val accounts = s.accounts.filter { it.id in accountIds }
            for (acc in accounts) {
                repeat(perAccount.random(r)) {
                    val now = System.currentTimeMillis() - r.nextLong(0, 90_000)
                    val existing = convs.filter { it.accountId == acc.id && it.folder == "inbox" && !it.messages.all { m -> m.mine } }
                    val doReply = existing.isNotEmpty() && r.nextInt(100) < 35
                    if (doReply) {
                        val c = existing.random(r)
                        val topic = TOPICS.find { it.subject == c.subject }
                        val pool = (c.participants.filter { !it.email.equals(acc.email, true) } + PEOPLE.shuffled(r).take(1)).filter { !it.isBlocked() }
                        if (pool.isEmpty()) return@repeat
                        val sender = pool.random(r)
                        val prev = c.last
                        val text = topic?.replies?.random(r) ?: "Vraćam se na ovo – što kažete?"
                        val msg = Message(UUID.randomUUID().toString(), sender, false, listOf(acc.email), now,
                            text, "${SIGS.random(r)},\n${sender.name.substringBefore(' ')}",
                            prev.body.take(140), prev.from.name, attachments(r))
                        val updated = c.copy(messages = c.messages + msg, unread = true)
                        convs = listOf(updated) + convs.filter { it.id != c.id }
                        out += updated to msg
                    } else if (r.nextInt(100) < 25) {
                        val svc = SERVICES.random(r)
                        val n = NOTICES.random(r)
                        val msg = Message(UUID.randomUUID().toString(), svc, false, listOf(acc.email), now, n.body, svc.name)
                        val bl = svc.isBlocked()
                        val c = Conversation(UUID.randomUUID().toString(), acc.id, n.subject, if (bl) "spam" else "inbox", listOf(msg), unread = !bl)
                        convs = listOf(c) + convs
                        if (!bl) out += c to msg
                    } else {
                        val t = TOPICS.random(r)
                        val sender = PEOPLE.random(r)
                        val others = if (t.group) PEOPLE.filter { it != sender }.shuffled(r).take(1 + r.nextInt(3)).map { it.name } else emptyList()
                        val msg = Message(UUID.randomUUID().toString(), sender, false, listOf(acc.email) + others, now,
                            t.first, "${SIGS.random(r)},\n${sender.name}", attachments = attachments(r))
                        val bl = sender.isBlocked()
                        val c = Conversation(UUID.randomUUID().toString(), acc.id, t.subject, if (bl) "spam" else "inbox", listOf(msg), unread = !bl, group = t.group)
                        convs = listOf(c) + convs
                        if (!bl) out += c to msg
                    }
                }
            }
            s.copy(conversations = convs.take(200))
        }
        return out
    }
}
