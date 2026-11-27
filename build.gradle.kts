// Top-level build file: plugins are declared here (not applied) so every module shares one classpath.
// AGP 9 ships built-in Kotlin support, so org.jetbrains.kotlin.android is intentionally NOT used.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
