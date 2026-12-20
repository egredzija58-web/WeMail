package com.egredzija.wemail.data

/** Pravila za dolazne mailove i prepoznavanje obavijesti/newslettera. */
object Rules {
    private val BULK_LOCAL = Regex("^(no-?reply|do-?not-?reply|newsletters?|news|notifications?|notify|info|marketing|mailer|updates?|promo(tions)?|offers?|deals|alerts?|digest|hello|team|support)([._+-].*)?$")

    /** Obavijest ili newsletter: oznaka s poslužitelja ili tipična adresa pošiljatelja. */
    fun isBulk(c: Conversation): Boolean {
        if (c.bulk) return true
        val inc = c.messages.filter { !it.mine }
        if (inc.isEmpty() || c.group) return false
        return inc.all { BULK_LOCAL.matches(it.from.email.substringBefore("@").lowercase()) }
    }

    private fun fold(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd')

    fun matches(r: Rule, c: Conversation): Boolean {
        if (!r.on || r.text.isBlank()) return false
        val q = fold(r.text.trim())
        return when (r.field) {
            "subject" -> fold(c.subject).contains(q)
            else -> c.messages.any { m -> !m.mine && (fold(m.from.email).contains(q) || fold(m.from.name).contains(q)) }
        }
    }

    /** Primijeni pravila na razgovore; vraća id-eve koje ne treba javljati obaviješću. */
    fun apply(store: Store, ids: Collection<String>): Set<String> {
        val rules = store.value.settings.rules.filter { it.on }
        if (rules.isEmpty()) return emptySet()
        val silent = mutableSetOf<String>()
        for (id in ids) {
            val c = store.value.conversations.find { it.id == id } ?: continue
            if (c.folder != "inbox") continue
            for (r in rules.filter { matches(it, c) }) {
                runCatching {
                    when (r.action) {
                        "archive" -> { store.moveConv(id, "archive"); silent += id }
                        "spam" -> { store.moveConv(id, "spam"); silent += id }
                        "trash" -> { store.deleteConv(id); silent += id }
                        "read" -> { store.setUnread(id, false); silent += id }
                        "mute" -> { store.updateConv(id) { it.copy(muted = true) }; silent += id }
                        "bulk" -> store.updateConv(id) { it.copy(bulk = true) }
                        "pin" -> store.updateConv(id) { it.copy(pinned = true) }
                        "shade" -> store.updateConv(id) { it.copy(shade = r.shade) }
                    }
                }
            }
        }
        return silent
    }
}
