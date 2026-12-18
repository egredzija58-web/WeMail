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
        // 0.0.x = testna verzija s lažnim računima i mailovima; svaki novi build +1 (0.0.2 … 0.0.99).
        // Prava aplikacija kreće od 0.1.
        versionCode = 17
        versionName = "0.0.10"
    }

    signingConfigs {
        // Samo za testnu (dummy) verziju. Za 0.1 ide pravi ključ iz GitHub secreta, nikad u repozitorij.
        create("dummy") {
            storeFile = file("dummy.keystore")
            storePassword = "wemail-dummy"
            keyAlias = "wemail"
            keyPassword = "wemail-dummy"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("dummy")
        }
        debug {
            signingConfig = signingConfigs.getByName("dummy")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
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
}
