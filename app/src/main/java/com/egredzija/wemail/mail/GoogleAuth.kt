package com.egredzija.wemail.mail

import com.egredzija.wemail.i18n.t
import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Google prijava preko Google Identity Services (AuthorizationClient).
 * OAuth klijent (Android, paket + SHA-1 ključa) je u Google Cloud projektu „WeMail” (wemail-518210);
 * client ID nije potreban u kodu, Google ga prepozna po potpisu aplikacije.
 */
object GoogleAuth {
    const val SCOPE = "https://mail.google.com/"
    const val CLIENT_ID = "886535338359-dd9mdvd091897007878fiv2t7pl8l2j6.apps.googleusercontent.com"

    fun request(email: String): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .setAccount(Account(email, "com.google"))
        .build()

    /** Token bez ikakvog prozora. null = treba ponovna prijava. Ne zvati na glavnoj niti. */
    fun tokenBlocking(ctx: Context, email: String): String? {
        val r = Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request(email)), 30, TimeUnit.SECONDS)
        return if (r.hasResolution()) null else r.accessToken
    }
}

/** Stanje prijave za ekran (Dodaj račun / Prijavi se ponovno). */
class GoogleSignInState {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

/**
 * Tijek prijave: 1) Android izbornik Google računa na telefonu, 2) Googleov prozor za dozvolu (Gmail),
 * 3) [onToken] s adresom i tokenom. Vraća funkciju koja pokreće prijavu (s poznatom adresom preskače 1. korak).
 */
@Composable
fun rememberGoogleSignIn(state: GoogleSignInState, onToken: suspend (email: String, token: String) -> Unit): (String?) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingEmail by remember { mutableStateOf<String?>(null) }

    fun finish(email: String, r: AuthorizationResult) {
        val token = r.accessToken
        if (token == null) { state.busy = false; state.error = t("Google nije vratio dozvolu."); return }
        scope.launch {
            try { onToken(email, token) } catch (e: Exception) { state.error = e.message ?: t("Greška pri prijavi.") }
            state.busy = false
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val email = pendingEmail
        if (res.resultCode != Activity.RESULT_OK || email == null) { state.busy = false; state.error = t("Prijava je otkazana."); return@rememberLauncherForActivityResult }
        runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data) }
            .onSuccess { finish(email, it) }
            .onFailure { state.busy = false; state.error = it.message ?: t("Prijava nije uspjela.") }
    }

    fun authorize(email: String) {
        pendingEmail = email
        Identity.getAuthorizationClient(ctx).authorize(GoogleAuth.request(email))
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) consent.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                else finish(email, r)
            }
            .addOnFailureListener { state.busy = false; state.error = it.message ?: t("Prijava nije uspjela.") }
    }

    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (res.resultCode != Activity.RESULT_OK || email == null) { state.busy = false; return@rememberLauncherForActivityResult }
        authorize(email)
    }

    return { email ->
        state.error = null; state.busy = true
        if (email != null) authorize(email)
        else chooser.launch(
            AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
        )
    }
}

/** Gmail adresa prijavljenog računa (provjera da token radi). */
suspend fun gmailProfileEmail(token: String): String = withContext(Dispatchers.IO) { GmailApi(token).profileEmail() }
