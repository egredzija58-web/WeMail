package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.TextUnit

private val URL_RE = Regex("""(https?://[^\s<>"]+|www\.[^\s<>"]+)""", RegexOption.IGNORE_CASE)

/** Otvori poveznicu u vanjskoj aplikaciji (preglednik, Karte, YouTube…), nikad unutar WeMaila. */
fun openExternal(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, t("Nema aplikacije koja može otvoriti ovu poveznicu"), Toast.LENGTH_SHORT).show()
    }
}

/** Tekst maila u kojem su web poveznice podcrtane i otvaraju se u vanjskoj aplikaciji. */
@Composable
fun LinkText(text: String, color: Color, fontSize: TextUnit, lineHeight: TextUnit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val linkColor = LocalWm.current.accentText
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var last = 0
            for (m in URL_RE.findAll(text)) {
                val url = m.value.trimEnd('.', ',', ')', '!', '?', ';', ':', '"', '\'')
                val start = m.range.first
                append(text.substring(last, start))
                val href = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
                withLink(LinkAnnotation.Url(href, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))) {
                    openExternal(ctx, href)
                }) { append(url) }
                last = start + url.length
            }
            append(text.substring(last))
        }
    }
    Text(annotated, color = color, fontSize = fontSize, lineHeight = lineHeight, modifier = modifier)
}
