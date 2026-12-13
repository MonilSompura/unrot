// Declaring the Compose plugin here also pins the Kotlin version AGP's built-in Kotlin uses.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
