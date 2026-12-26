plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Paramètres serveur centralisés : l'administrateur les fixe dans ~/.gradle/gradle.properties
// ou en ligne de commande (-Pvoipdfk.sipDomain=...). Aucune valeur n'est inventée ici.
fun prop(name: String, default: String) = providers.gradleProperty(name).getOrElse(default)

android {
    namespace = "com.voipdfk.phone"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.voipdfk.phone"
        minSdk = 24
        targetSdk = 37
        // Incrémenter versionCode à chaque APK publié : c'est lui que compare la vérification de mise à jour.
        versionCode = 23
        versionName = "0.3.14"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Hôte SIP confirmé par l'administrateur VOIPDFK le 2026-11-15 (pas d'enregistrement SRV : port explicite).
        buildConfigField("String", "SIP_DOMAIN", "\"${prop("voipdfk.sipDomain", "pbx.voipdfk.com")}\"")
        buildConfigField("int", "SIP_PORT", prop("voipdfk.sipPort", "4560"))
        // Messages texte : Prosody sur le même hôte (docs/XMPP_PROSODY.md), TLS obligatoire.
        buildConfigField("String", "XMPP_DOMAIN", "\"${prop("voipdfk.xmppDomain", "pbx.voipdfk.com")}\"")
        buildConfigField("int", "XMPP_PORT", prop("voipdfk.xmppPort", "5222"))
        buildConfigField("String", "SIP_TRANSPORT", "\"${prop("voipdfk.sipTransport", "UDP")}\"")
        // Endpoint JSON proposé (docs/API_ANNUAIRE.md) — n'existe pas encore côté serveur.
        buildConfigField(
            "String", "DIRECTORY_JSON_URL",
            "\"${prop("voipdfk.directoryJsonUrl", "https://services.voipdfk.com/api/android/directory.json")}\""
        )
        // Fichier de version publié par l'administrateur sur son site de distribution (docs/MISE_A_JOUR.md).
        buildConfigField(
            "String", "UPDATE_URL",
            "\"${prop("voipdfk.updateUrl", "https://prov.va2dfk.com/version.json")}\""
        )
        // Export CSV existant du bottin (vérifié le 2026-11-15).
        buildConfigField(
            "String", "DIRECTORY_CSV_URL",
            "\"${prop("voipdfk.directoryCsvUrl", "https://services.voipdfk.com/export.php?format=csv")}\""
        )
    }

    // Clé d'importation Google Play : lue hors du projet (~/.gradle/gradle.properties), jamais dans le dépôt.
    // voipdfk.upload.storeFile / storePassword / keyAlias / keyPassword — voir docs/PUBLICATION_PLAY.md.
    val uploadStore = providers.gradleProperty("voipdfk.upload.storeFile").orNull
    signingConfigs {
        if (uploadStore != null) create("upload") {
            storeFile = file(uploadStore)
            storePassword = prop("voipdfk.upload.storePassword", "")
            keyAlias = prop("voipdfk.upload.keyAlias", "upload")
            keyPassword = prop("voipdfk.upload.keyPassword", "")
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
        // Version Google Play (bundlePlay) : identique à release, sans auto-mise à jour.
        // La règle Play interdit à une app de se mettre à jour hors du Play Store
        // (src/play/AndroidManifest.xml retire REQUEST_INSTALL_PACKAGES).
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("String", "UPDATE_URL", "\"\"")
            signingConfig = signingConfigs.findByName("upload")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Moteur SIP réel : actif seulement si le module :pjsua2 a été généré.
val hasPjsip = rootProject.file("pjsua2/src/main/java/org/pjsip/pjsua2").isDirectory
if (hasPjsip) android.sourceSets.getByName("main").kotlin.srcDir("src/pjsip/java")
android.defaultConfig.buildConfigField("boolean", "HAS_PJSIP", hasPjsip.toString())

// Smack : Android fournit déjà l'analyseur XmlPull (exclusion xpp3 documentée par Smack).
// OpenPGP (XEP-0373) inutilisé : son pgpainless tire un Bouncy Castle 1.65 ancien et lourd.
configurations.all {
    exclude(group = "xpp3")
    exclude(group = "org.igniterealtime.smack", module = "smack-openpgp")
}

dependencies {
    if (hasPjsip) implementation(project(":pjsua2"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.telecom)
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    // Messages texte XMPP (docs/XMPP_PROSODY.md).
    implementation(libs.smack.android.extensions)
    implementation(libs.smack.tcp)
    implementation(libs.smack.experimental)
    // Police d'émojis intégrée (Android 7–11 n'affichent pas les émojis récents) ; aucun téléchargement.
    implementation(libs.androidx.emoji2.bundled)
    // Sélecteur d'émojis de la conversation (même famille que la police intégrée).
    implementation(libs.androidx.emoji2.emojipicker)
    testImplementation(libs.junit)
    testImplementation(libs.org.json) // org.json réel pour les tests JVM (android.jar n'a que des stubs)
    testImplementation(libs.smack.xmlparser.stax) // XmlPull n'est qu'un stub dans android.jar
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
