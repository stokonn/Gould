plugins {
    id("com.android.application") version "9.5.3" apply false
    // No org.jetbrains.kotlin.android: AGP 9 built-in Kotlin compiles :app, and
    // these top-level Kotlin plugin declarations (>= 2.2.10) align KGP to 2.4.21.
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    // KSP versions are decoupled from Kotlin since 2.3.0; there is no KSP 2.4.0.
    id("com.google.devtools.ksp") version "2.3.14" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.4.21" apply false
}
