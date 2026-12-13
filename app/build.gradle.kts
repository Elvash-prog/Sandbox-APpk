plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.escala.despertador"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.escala.despertador"
        minSdk = 26
        targetSdk = 34
        // Cada build do GitHub Actions ganha um número maior, para o Android tratar como atualização.
        val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toInt()
        versionCode = 100 + build
        versionName = "1.1.$build"
    }

    signingConfigs {
        // Chave fixa de DEBUG (não é segredo): assim cada APK novo do Actions
        // instala por cima do anterior, sem precisar desinstalar.
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Só para compartilhar a imagem do mês (FileProvider).
    implementation("androidx.core:core:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
