import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // NB: da AGP 9 il plugin 'org.jetbrains.kotlin.android' NON va piu' applicato:
    // il supporto Kotlin e' integrato dentro AGP. Se lo aggiungi, la build fallisce.
    alias(libs.plugins.kotlin.compose)   // compilatore Compose (serve ancora)
    alias(libs.plugins.kotlin.serialization) // genera il codice del backup JSON
    alias(libs.plugins.ksp)              // genera il codice di Room a compile time
}

/**
 * Le credenziali della chiave di firma, lette da un file fuori da git.
 *
 * Nel file non c'e' la chiave, c'e' solo dove trovarla e come aprirla: il .jks
 * vero sta fuori dal repository (vedi keystore.properties.esempio). Cosi' chi
 * clona il progetto compila lo stesso — la release gli esce non firmata invece
 * di non uscire affatto — e la chiave non finisce nella storia di git, da dove
 * non si toglie piu'.
 */
val fileChiavi = rootProject.file("keystore.properties")
val chiavi = Properties().apply {
    if (fileChiavi.exists()) fileChiavi.inputStream().use { load(it) }
}

/**
 * L'indirizzo del file che annuncia le versioni nuove.
 *
 * Con GitHub Releases si scrive una volta sola e non cambia piu':
 *
 *     https://github.com/UTENTE/REPO/releases/latest/download/aggiornamenti.json
 *
 * `latest/download/` e' una scorciatoia di GitHub che rimanda sempre all'ultima
 * release pubblicata, quindi non c'e' niente da aggiornare qui a ogni versione:
 * basta allegare i due file (aggiornamenti.json e l'APK) alla release nuova.
 *
 * Finche' e' vuota l'app non ha nessun posto a cui chiedere, e la ricerca
 * aggiornamenti resta invisibile e spenta.
 */
val URL_AGGIORNAMENTI =
    "https://github.com/JhonnyJJ/PiggySave/releases/latest/download/aggiornamenti.json"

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

        // versionCode e' il numero che conta: e' l'unica cosa che l'app guarda
        // per decidere se quella pubblicata e' piu' recente di quella
        // installata, e Android rifiuta di installare un APK con un
        // versionCode piu' basso di quello gia' presente. Va aumentato di uno
        // a ogni release, senza saltare indietro mai.
        //
        // versionName e' solo la scritta che legge l'utente.
        versionCode = 10
        versionName = "1.10"

        // Dove l'app va a chiedere se esiste una versione nuova. Finisce in
        // BuildConfig, cioe' dentro l'APK: cambiarla richiede una release, ed
        // e' voluto, perche' e' l'indirizzo da cui l'app accetta di scaricare
        // codice da installare.
        //
        // Lasciarla vuota spegne del tutto la ricerca aggiornamenti: la voce
        // nelle impostazioni non compare e l'app non tocca la rete.
        buildConfigField("String", "URL_AGGIORNAMENTI", "\"$URL_AGGIORNAMENTI\"")
    }

    signingConfigs {
        // Si crea solo se le credenziali ci sono davvero. Crearlo comunque, con
        // i campi vuoti, farebbe fallire assembleRelease con un errore che non
        // dice qual e' il problema.
        if (fileChiavi.exists()) {
            create("release") {
                storeFile = file(chiavi.getProperty("archivio"))
                storePassword = chiavi.getProperty("passwordArchivio")
                keyAlias = chiavi.getProperty("alias")
                keyPassword = chiavi.getProperty("passwordChiave")

                // v2 e v3 firmano il file intero; v1 era la vecchia firma dentro
                // META-INF e serviva solo sotto Android 7. Con minSdk 26 AGP la
                // salta comunque, quindi non la si chiede: chiederla e vederla
                // poi assente in apksigner fa solo perdere tempo a capire
                // perche'.
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            // La firma e' cio' che rende possibile l'aggiornamento: Android
            // installa una versione nuova sopra quella vecchia solo se le due
            // sono firmate dalla stessa chiave. Perdere il .jks vuol dire che
            // chi ha l'app installata dovra' disinstallarla, perdendo i dati.
            signingConfig = signingConfigs.findByName("release")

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
        // Genera la classe BuildConfig. Serve all'app per sapere due cose che
        // solo la build conosce: il proprio versionCode e l'indirizzo da cui
        // chiedere gli aggiornamenti.
        buildConfig = true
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

    // Il backup completo. Sta in 'implementation' e non in un plugin a parte:
    // il plugin genera il codice, questa e' la libreria che lo esegue.
    implementation(libs.kotlinx.serialization.json)

    // Solo nelle build di debug: alimenta l'anteprima delle @Preview in Android Studio.
    debugImplementation(libs.androidx.ui.tooling)

    // Test JVM: si lanciano con .\gradlew test, non serve un dispositivo.
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
