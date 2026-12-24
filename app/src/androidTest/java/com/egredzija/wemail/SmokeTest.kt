package com.egredzija.wemail

import android.Manifest
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.AttKind
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Message
import com.egredzija.wemail.data.Person
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.mail.GmailParse
import com.egredzija.wemail.ui.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import org.junit.runner.RunWith
import java.io.File

/** Prolazi glavne ekrane bez mreže (račun i mailovi su ubačeni izravno) i sprema snimke zaslona. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val notif: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WeMailApp
    private val shots get() = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }

    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(400)
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        File(shots, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitText(text: String, ms: Long = 8000) =
        compose.waitUntil(ms) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun reset(lang: String = "hr") {
        app.store.update { it.copy(accounts = emptyList(), conversations = emptyList(),
            settings = it.settings.copy(syncOnLaunch = false, syncMinutes = 0, lang = lang, blocked = emptyList(), onboarded = true)) }
        com.egredzija.wemail.ui.LayerFx.enabled = false
    }

    private fun seed() {
        val acc = Account("t1", "Osobni", "ja@gmail.com", Provider.GMAIL, 0xFFE95420)
        val me = Person("Ja", acc.email, 0xFF3584E4)
        val ana = Person("Ana Kovač", "ana@example.com", 0xFF9141AC)
        val ivo = Person("Ivo Horvat", "ivo@example.com", 0xFF2190A4)
        val now = System.currentTimeMillis()
        fun msg(id: String, p: Person, mine: Boolean, min: Int, body: String, att: List<Attachment> = emptyList(), q: String = "", qf: String = "") =
            Message(id, p, mine, listOf("x@example.com"), now - min * 60_000L, body, quote = q, quoteFrom = qf, attachments = att)
        val convs = listOf(
            Conversation("c1", acc.id, "Sastanak u ponedjeljak", "inbox", listOf(
                msg("m1", ana, false, 90, "Može li sastanak u 9? Detalji: https://example.com/plan"),
                msg("m2", me, true, 60, "Može, vidimo se.", q = "Može li sastanak u 9?", qf = "Ana Kovač"),
                msg("m3", ivo, false, 10, "I ja dolazim.", att = listOf(Attachment("plan.pdf", AttKind.PDF, "120 KB", remoteMsg = "m3", remoteId = "a1", mime = "application/pdf")))
            ), unread = true, group = true, remote = "r1"),
            Conversation("c2", acc.id, "Račun za studeni", "inbox", listOf(msg("m4", ivo, false, 300, "Račun je u prilogu.")), unread = false, remote = "r2"),
            Conversation("c3", acc.id, "Arhivirano", "archive", listOf(msg("m5", ana, false, 3000, "Staro.")), unread = false, remote = "r3")
        )
        app.store.update { it.copy(accounts = listOf(acc), conversations = convs) }
    }

    @Before fun clearShots() { shots.listFiles()?.forEach { if (it.name.startsWith("x")) it.delete() } }

    @Test fun t1_emptyStartAndAddAccount() {
        reset()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800) // početni zaslon (sat testa ide ručno)
            waitText("Dobro došao u WeMail")
            shot("01_prazno")
            compose.onNodeWithText("Dodaj račun").performClick()
            waitText("Odaberi vrstu računa")
            shot("02_dodaj_racun")
            waitText("Prijava u pregledniku")
            compose.onNodeWithText("Yahoo").performClick()
            waitText("Lozinka za aplikacije")
            shot("02b_yahoo_obrazac")
        }
    }

    @Test fun t2_inboxThreadMenuSettings() {
        reset(); seed()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800) // početni zaslon (sat testa ide ručno)
            waitText("Sastanak u ponedjeljak")
            waitText("Nepročitani")
            shot("03_lista")
            compose.onNodeWithText("Račun za studeni").performTouchInput { longClick() }
            waitText("Premjesti u mapu")
            shot("04_izbornik")
            compose.onNodeWithText("Premjesti u mapu").performClick()
            waitText("Neželjena pošta")
            shot("05_mape")
            androidx.test.espresso.Espresso.pressBack()
            compose.waitForIdle()
            compose.onNodeWithText("Sastanak u ponedjeljak").performClick()
            waitText("Poruke")
            shot("06_razgovor_poruke")
            assertTrue("otvaranje označi pročitano", app.store.value.conversations.first { it.id == "c1" }.unread.not())
            compose.onNodeWithText("Cijeli mailovi").performClick()
            waitText("je napisao/la")
            shot("07_razgovor_cijeli")
            compose.onNodeWithContentDescription("Izbornik razgovora").performClick()
            waitText("Kopiraj tekst maila")
            shot("08_izbornik_maila")
            androidx.test.espresso.Espresso.pressBack()
            androidx.test.espresso.Espresso.pressBack()
            compose.waitForIdle()
            waitText("Pročitani")
            compose.onNodeWithContentDescription("Mape i računi").performClick()
            waitText("Postavke")
            shot("09_mape_izbornik")
            compose.onNodeWithText("Postavke").performClick()
            waitText("Jezik")
            shot("10_postavke")
            compose.onNodeWithText("English").performClick()
            waitText("Language")
            shot("11_postavke_en")
            compose.onAllNodesWithText("Blocked senders", substring = true).fetchSemanticsNodes().isNotEmpty().let { assertTrue(it) }
            androidx.test.espresso.Espresso.pressBack()
            waitText("Read ·")
            shot("12_lista_en")
            compose.onNodeWithText("New mail").performClick()
            waitText("Subject")
            shot("13_novi_mail_en")
        }
        assertEquals("en", app.store.value.settings.lang)
        reset("hr")
    }

    @Test fun t4_manyAccountsTabs() {
        reset(); seed()
        val extra = (2..6).map { i -> Account("t$i", "Račun $i", "r$i@example.com", Provider.YAHOO, 0xFF3584E4 + i * 0x101010L, auth = "password") }
        app.store.update { it.copy(accounts = it.accounts + extra) }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Sastanak u ponedjeljak")
            shot("14_puno_racuna")
            compose.onNodeWithText("Račun 6").performClick()
            compose.mainClock.advanceTimeBy(1000)
            shot("15_zadnja_kartica")
        }
        reset()
    }

    @Test fun t5_batteryPrompt() {
        reset(); seed()
        app.store.update { it.copy(settings = it.settings.copy(syncMinutes = 30, batteryAsked = false)) }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Rad u pozadini")
            shot("16_baterija")
            compose.onNodeWithText("Ne sada").performClick()
            compose.mainClock.advanceTimeBy(500)
            assertTrue(app.store.value.settings.batteryAsked)
        }
        reset()
    }

    /** Pronalaženje postavki za razne pružatelje i što njihovi IMAP poslužitelji nude za prijavu. Izvještaj ide u shots/racuni.txt. */
    @Test fun t6_accountProviders() {
        val list = listOf("ivan@gmail.com", "ivan@hotmail.com", "ivan@outlook.com", "ivan@live.com", "ivan@yahoo.com", "ivan@icloud.com",
            "ivan@aol.com", "ivan@gmx.net", "ivan@web.de", "ivan@zoho.com", "ivan@fastmail.com", "ivan@yandex.com", "ivan@mail.ru",
            "ivan@t-com.hr", "ivan@net.hr", "ivan@email.t-com.hr", "ivan@inet.hr", "ivan@vip.hr", "ivan@protonmail.com", "ivan@posteo.de",
            "ivan@mailbox.org", "ivan@seznam.cz", "ivan@wp.pl", "ivan@libero.it", "ivan@orange.fr", "ivan@freenet.de", "ivan@t-online.de",
            "ivan@comcast.net", "ivan@btinternet.com", "ivan@unizg.hr", "ivan@fer.hr", "ivan@github.com")
        val sb = StringBuilder("adresa | vrsta | izvor | IMAP | SMTP | prijava (IMAP AUTH)\n")
        kotlinx.coroutines.runBlocking {
            for (e in list) {
                val r = runCatching { kotlinx.coroutines.withTimeout(40_000) { com.egredzija.wemail.mail.AutoConfig.lookup(e) } }
                    .getOrElse { com.egredzija.wemail.mail.AutoConfig.Result(com.egredzija.wemail.mail.AutoConfig.Kind.NONE, source = "timeout") }
                val cap = if (r.kind == com.egredzija.wemail.mail.AutoConfig.Kind.OK && r.imapPort == 993) com.egredzija.wemail.mail.AutoConfig.capabilities(r.imapHost, r.imapPort)
                    else if (r.kind == com.egredzija.wemail.mail.AutoConfig.Kind.MICROSOFT) com.egredzija.wemail.mail.AutoConfig.capabilities("outlook.office365.com", 993) else "-"
                sb.append("$e | ${r.kind} | ${r.source} | ${r.imapHost}:${r.imapPort}${if (r.localUser) " (user=lokalni dio)" else ""} | ${r.smtpHost}:${r.smtpPort} | $cap\n")
            }
        }
        File(shots, "racuni.txt").writeText(sb.toString())
        assertTrue(sb.contains("ivan@gmail.com | GMAIL"))
        assertTrue(sb.contains("ivan@hotmail.com | MICROSOFT"))
    }

    @Test fun t7_recipientChips() {
        reset(); seed()
        app.store.update { st -> st.copy(conversations = st.conversations.map { c -> if (c.id != "c2") c else
            c.copy(messages = c.messages.map { it.copy(body = "Račun je u prilogu. Za pitanja piši na marko@firma.hr") }) }) }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Novi mail")
            compose.onNodeWithText("Novi mail").performClick()
            compose.mainClock.advanceTimeBy(800)
            val field = compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0]
            field.performTextInput("ana@example.com,")
            compose.mainClock.advanceTimeBy(300)
            waitText("Ana Kovač")
            field.performTextInput("krivo@,")
            compose.mainClock.advanceTimeBy(300)
            waitText("krivo@")
            field.performTextInput("iv")
            compose.mainClock.advanceTimeBy(300)
            waitText("ivo@example.com")
            shot("17_primatelji")
            compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextClearance()
            compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("mark")
            compose.mainClock.advanceTimeBy(300)
            waitText("marko@firma.hr")
        }
        reset()
    }

    @Test fun t8_multiSelect() {
        reset(); seed()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Sastanak u ponedjeljak")
            compose.onNodeWithContentDescription("Označi više mailova").performClick()
            compose.mainClock.advanceTimeBy(400)
            compose.onNodeWithText("Sastanak u ponedjeljak").performClick()
            compose.mainClock.advanceTimeBy(400)
            waitText("Označeno: 1")
            shot("18_oznacavanje")
            compose.onNodeWithContentDescription("Radnje za označene").performClick()
            compose.mainClock.advanceTimeBy(800)
            waitText("Odznači sve")
            shot("19_radnje")
            compose.onNodeWithText("Odznači sve").performClick()
            compose.mainClock.advanceTimeBy(800)
            waitText("Svi mailovi")
        }
        reset()
    }

    @Test fun t11_layers() {
        reset(); seed()
        com.egredzija.wemail.ui.LayerFx.enabled = true
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Sastanak u ponedjeljak")
            compose.onNodeWithText("Sastanak u ponedjeljak").performClick()
            Thread.sleep(150); compose.mainClock.advanceTimeBy(120)
            shot("23_sloj_ulaz")
            compose.mainClock.advanceTimeBy(600); Thread.sleep(400)
            shot("24_sloj_razgovor")
        }
        com.egredzija.wemail.ui.LayerFx.enabled = false
        reset()
    }

    @Test fun t10_share() {
        reset(); seed()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            compose.runOnUiThread {
                com.egredzija.wemail.ui.ShareIn.pending = com.egredzija.wemail.ui.ShareIn.Shared(
                    listOf(com.egredzija.wemail.data.Attachment("Racun.pdf", com.egredzija.wemail.data.AttKind.FILE, "12 KB", mime = "application/pdf", local = "content://x/Racun.pdf")), "", "")
            }
            compose.mainClock.advanceTimeBy(500)
            waitText("Pošalji e-poštom")
            shot("21_dijeli")
            compose.onAllNodesWithText("Novi mail").onLast().performClick()
            compose.mainClock.advanceTimeBy(800); Thread.sleep(500)
            waitText("Racun.pdf")
            shot("22_dijeli_novi")
        }
        reset()
    }

    @Test fun t9_onboarding() {
        reset(); seed()
        app.store.update { it.copy(settings = it.settings.copy(onboarded = false)) }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.mainClock.advanceTimeBy(2500); Thread.sleep(800)
            waitText("Dobro došli u WeMail")
            shot("20_uvod_1")
            for (i in 2..8) {
                compose.onNodeWithText("Dalje").performClick()
                compose.mainClock.advanceTimeBy(900); Thread.sleep(300)
                shot("20_uvod_$i")
            }
            compose.onNodeWithText("Započni").performClick()
            compose.mainClock.advanceTimeBy(600)
            assertTrue(app.store.value.settings.onboarded)
        }
        reset()
    }

    @Test fun t3_gmailParse() {
        fun b64(s: String) = Base64.encodeToString(s.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)
        fun hdr(vararg p: Pair<String, String>) = JSONArray().apply { p.forEach { put(JSONObject().put("name", it.first).put("value", it.second)) } }
        val m1 = JSONObject().put("id", "g1").put("internalDate", "1700000000000").put("labelIds", JSONArray(listOf("INBOX", "UNREAD")))
            .put("payload", JSONObject().put("mimeType", "multipart/mixed").put("headers", hdr("From" to "Ana Kovač <ana@example.com>", "To" to "ja@gmail.com", "Subject" to "Pozdrav", "Message-ID" to "<a1@x>"))
                .put("parts", JSONArray()
                    .put(JSONObject().put("mimeType", "multipart/alternative").put("parts", JSONArray()
                        .put(JSONObject().put("mimeType", "text/html").put("filename", "").put("body", JSONObject().put("data", b64("<p>Bok <b>Ivo</b>,</p><p>evo plana.</p>"))))))
                    .put(JSONObject().put("mimeType", "application/pdf").put("filename", "plan.pdf").put("body", JSONObject().put("attachmentId", "att1").put("size", 2048)))))
        val m2 = JSONObject().put("id", "g2").put("internalDate", "1700000600000").put("labelIds", JSONArray(listOf("SENT")))
            .put("payload", JSONObject().put("mimeType", "text/plain").put("headers", hdr("From" to "ja@gmail.com", "To" to "ana@example.com", "Subject" to "Re: Pozdrav"))
                .put("body", JSONObject().put("data", b64("Hvala!\n\nDana 1. 1. Ana Kovač je napisao/la:\n> Bok Ivo"))))
        val th = JSONObject().put("id", "T1").put("historyId", "55").put("messages", JSONArray().put(m1).put(m2))
        val acc = Account("a", "Osobni", "ja@gmail.com", Provider.GMAIL, 0)
        val c = GmailParse.conversation(acc, th)
        assertNotNull(c); c!!
        assertEquals("a:T1", c.id); assertEquals("inbox", c.folder); assertTrue(c.unread); assertEquals("Pozdrav", c.subject)
        assertEquals(2, c.messages.size)
        assertEquals("Ana Kovač", c.messages[0].from.name)
        assertTrue(c.messages[0].body, c.messages[0].body.contains("Bok Ivo"))
        assertEquals("plan.pdf", c.messages[0].attachments.single().name)
        assertEquals("<a1@x>", c.messages[0].rfcId)
        assertTrue(c.messages[1].mine)
        assertEquals("Hvala!", c.messages[1].body)
        assertTrue(c.messages[1].quote.contains("Bok Ivo"))
    }
}
