plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.egredzija.wemail"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.egredzija.wemail"
        minSdk = 26
        targetSdk = 35
        // 0.0.x je bila testna verzija s lažnim mailovima. Prava aplikacija (Gmail) kreće od 0.1.0;
        // svaki novi build +1 u zadnjem broju (0.1.1, 0.1.2 …).
        versionCode = 74
        versionName = "0.1.50"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Google „Desktop” OAuth klijent za prijavu u pregledniku (GitHub tajne, ne u repozitoriju).
        buildConfigField("String", "GOOGLE_BROWSER_ID", "\"${System.getenv("GOOGLE_BROWSER_CLIENT_ID") ?: ""}\"")
        buildConfigField("String", "GOOGLE_BROWSER_SECRET", "\"${System.getenv("GOOGLE_BROWSER_CLIENT_SECRET") ?: ""}\"")
    }

    // Pravi ključ dolazi iz GitHub tajni (RELEASE_KEYSTORE_B64, RELEASE_KEY_PASSWORD); nikad nije u repozitoriju.
    // O njegovom SHA-1 otisku ovisi Google prijava (Android OAuth klijent u Google Cloud projektu WeMail).
    val relPw: String? = System.getenv("WEMAIL_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (relPw != null) create("release") {
            storeFile = file(System.getenv("WEMAIL_KEYSTORE") ?: "release.jks")
            storePassword = relPw
            keyAlias = "wemail"
            keyPassword = relPw
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (relPw != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        // JavaMail i aktivacija nose iste licence; jedna kopija je dovoljna.
        resources.excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/NOTICE.txt", "META-INF/LICENSE.txt")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Google prijava (AuthorizationClient) za Gmail.
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    // IMAP i SMTP (Yahoo, Outlook, drugi poslužitelji).
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")

    // Testovi na emulatoru (GitHub Actions, workflow „UI test”).
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
