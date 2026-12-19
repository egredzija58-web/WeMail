package com.egredzija.wemail.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t

/** Rad u pozadini: isključenje štednje baterije samo za WeMail, da obavijesti stižu na vrijeme. */
object Battery {
    /** Povećava se pri svakom povratku u aplikaciju, da se stanje ponovno pročita. */
    var tick by mutableIntStateOf(0)

    fun allowed(ctx: Context): Boolean =
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

    @SuppressLint("BatteryLife")
    fun request(ctx: Context) {
        val direct = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
        runCatching { ctx.startActivity(direct) }.recoverCatching {
            ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.recoverCatching {
            ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
        }
    }
}

/** Jednokratni upit nakon dodavanja prvog računa (stil kao prozor sinkronizacije). */
@Composable
fun BatteryPrompt(store: Store) {
    val ctx = LocalContext.current
    val state = store.value
    @Suppress("UNUSED_VARIABLE") val tick = Battery.tick
    if (state.accounts.isEmpty() || state.settings.batteryAsked || state.settings.syncMinutes <= 0) return
    if (Battery.allowed(ctx)) return
    val wm = LocalWm.current
    fun done() = store.settings { it.copy(batteryAsked = true) }
    androidx.compose.ui.window.Dialog(onDismissRequest = { done() }) {
        Column(
            Modifier.width(290.dp).clip(RoundedCornerShape(20.dp)).background(wm.header).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(wm.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.BatteryChargingFull, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(30.dp))
            }
            Text(t("Rad u pozadini"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = wm.fg, textAlign = TextAlign.Center)
            Text(t("Da bi obavijesti o novim mailovima stizale na vrijeme, dopusti WeMailu rad u pozadini. Štednja baterije se isključuje samo za WeMail."),
                fontSize = 13.sp, color = wm.dim, textAlign = TextAlign.Center, lineHeight = 18.sp)
            PillButton(t("Dopusti"), modifier = Modifier.fillMaxWidth()) { done(); Battery.request(ctx) }
            PillButton(t("Ne sada"), primary = false, modifier = Modifier.fillMaxWidth()) { done() }
        }
    }
}
