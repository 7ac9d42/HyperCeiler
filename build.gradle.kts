plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // Keep a single Kotlin plugin version on AGP's built-in Kotlin classpath.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.lsparanoid) apply false
}

// DrvFS 上只保留源码，Linux 的中间文件不与 Windows 构建混用。
providers.gradleProperty("hc.buildRoot").orNull?.let { outputRoot ->
    allprojects {
        layout.buildDirectory.set(file("$outputRoot/build/${path.removePrefix(":").replace(':', '/').ifEmpty { "root" }}"))
    }
}
