plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.android.internal"
    compileSdk = 37
    compileSdkMinor = libs.versions.android.sdk.minor.get().toInt()
    buildToolsVersion = libs.versions.android.build.tools.get()

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        create("beta") {
            isMinifyEnabled = false
        }
        create("canary") {
            isMinifyEnabled = false
        }
        debug {
            isMinifyEnabled = false
        }
    }
    lint {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

kotlin.jvmToolchain(25)

dependencies {
    implementation(libs.annotation)
}
