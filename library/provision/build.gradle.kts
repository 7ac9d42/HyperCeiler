plugins {
    alias(libs.plugins.android.library)
}
android {

    namespace = "com.sevtinge.hyperceiler.provision"
    compileSdk = 37
    compileSdkMinor = libs.versions.android.sdk.minor.get().toInt()
    buildToolsVersion = libs.versions.android.build.tools.get()

    defaultConfig {
        minSdk = 37
    }

    buildTypes {
        release {}
        create("beta") {}
        create("canary") {}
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

dependencies {
    api(projects.library.common)
    implementation(libs.fragment)
    constraints {
        implementation(libs.core.ktx) { because("使用离线仓已锁定的 AndroidX Core，而非 Fragment 请求的旧版") }
    }
}
