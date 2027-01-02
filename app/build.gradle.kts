plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.gameassistant.gameshook"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.dayuan531.gameshook"
        minSdk = 33
        targetSdk = 36
        versionCode = 58
        versionName = "4.7.0"
    }

    // 签名信息从 local.properties 或环境变量读取，避免把 keystore 与密码提交到仓库
    val ksPath: String? = (project.findProperty("signing.storeFile") as String?)
        ?: System.getenv("SIGNING_STORE_FILE")
    val ksStorePass: String? = (project.findProperty("signing.storePassword") as String?)
        ?: System.getenv("SIGNING_STORE_PASSWORD")
    val ksKeyAlias: String? = (project.findProperty("signing.keyAlias") as String?)
        ?: System.getenv("SIGNING_KEY_ALIAS")
    val ksKeyPass: String? = (project.findProperty("signing.keyPassword") as String?)
        ?: System.getenv("SIGNING_KEY_PASSWORD")
    signingConfigs {
        if (ksPath != null && file(ksPath).exists()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = ksStorePass
                keyAlias = ksKeyAlias
                keyPassword = ksKeyPass
            }
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = if (signingConfigs.findByName("release") != null)
                signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
        getByName("release") {
            signingConfig = if (signingConfigs.findByName("release") != null)
                signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc06")
    compileOnly(files("libs/api-82.jar"))
}
