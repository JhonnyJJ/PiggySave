// build.gradle.kts di root: dichiara i plugin ma non li applica qui
// (apply false). Vengono applicati nei moduli, cioe' in app/build.gradle.kts.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
