# WeMail: bez refleksije, zadana pravila su dovoljna.
-keep class com.egredzija.wemail.sync.SyncWorker { *; }

# JavaMail (IMAP/SMTP) koristi refleksiju za poslužitelje i MIME vrste.
-keep class com.sun.mail.** { *; }
-keep class javax.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class myjava.awt.datatransfer.** { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.security.**
-dontwarn com.sun.mail.**
-dontwarn javax.activation.**

# Most JavaScript → aplikacija (uređivač maila).
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
-keepattributes JavascriptInterface
