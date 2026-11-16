// Bindings Java PJSUA2 + bibliothèques natives, générés par tools/build-pjsua2.sh (non versionnés).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.pjsip.pjsua2"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }
    // Code tiers généré (PJSIP, dont la caméra vidéo inutilisée) : lint ne bloque pas le build.
    lint {
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
