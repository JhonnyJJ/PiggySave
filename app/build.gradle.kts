plugins {
    alias(libs.plugins.android.application)
    // NB: da AGP 9 il plugin 'org.jetbrains.kotlin.android' NON va piu' applicato:
    // il supporto Kotlin e' integrato dentro AGP. Se lo aggiungi, la build fallisce.
    alias(libs.plugins.kotlin.compose)   // compilatore Compose (serve ancora)
    alias(libs.plugins.ksp)              // genera il codice di Room a compile time
}

android {
    namespace = "com.matteo.spese"

    // compileSdk = con quali API compili. Le librerie AndroidX recenti
    // pretendono la 37. Non c'entra con i telefoni su cui l'app girera':
    // quello lo decide minSdk.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.matteo.spese"

        // minSdk 26 = Android 8.0. Copre oltre il 95% dei dispositivi in giro
        // e ti da' accesso alle API moderne di data/ora (java.time).
        minSdk = 26

        // targetSdk = a quali comportamenti di sistema l'app dichiara di essere
        // gia' adeguata. Il Play Store impone di tenerlo aggiornato.
        targetSdk = 37

        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            // R8 rimuove il codice non usato e offusca: APK piu' piccolo.
            // Obbligatorio di fatto se un giorno pubblichi sul Play Store.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // Permette di avere installate insieme la versione di sviluppo
            // e quella "vera", senza che si sovrascrivano.
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Da AGP 9 il jvmTarget di Kotlin eredita da targetCompatibility qui sopra:
    // non serve piu' il blocco kotlinOptions/compilerOptions per allinearli.

    buildFeatures {
        compose = true
    }
}

// Fa scrivere a Room lo schema del database su file: serve per le migrazioni.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)   // collectAsStateWithLifecycle
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)

    // Il BOM va importato con platform(): da solo non aggiunge nulla,
    // decide solo QUALI versioni useranno le righe compose qui sotto.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)     // 'ksp', non 'implementation': genera codice

    implementation(libs.androidx.datastore.preferences)

    // Solo nelle build di debug: alimenta l'anteprima delle @Preview in Android Studio.
    debugImplementation(libs.androidx.ui.tooling)

    // Test JVM: si lanciano con .\gradlew test, non serve un dispositivo.
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
