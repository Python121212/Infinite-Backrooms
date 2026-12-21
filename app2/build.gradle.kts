import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing (fixed key):
// - In GitHub Actions, RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD /
//   RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD environment variables are used.
//   The keystore itself comes from the RELEASE_KEYSTORE_BASE64 secret and
//   was generated once with OpenSSL (PKCS#12). It is never committed.
// - Locally, an (optional, git-ignored) keystore.properties or the same
//   environment variables can be used. Without them the release APK is
//   unsigned, while debug builds work as usual.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun releaseProp(envName: String, propName: String): String? =
    System.getenv(envName) ?: keystoreProps.getProperty(propName)

val releaseStoreFilePath = releaseProp("RELEASE_STORE_FILE", "storeFile")
val releaseStorePassword = releaseProp("RELEASE_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = releaseProp("RELEASE_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = releaseProp("RELEASE_KEY_PASSWORD", "keyPassword")
val releaseStoreFile = releaseStoreFilePath?.let { file(it) }
val hasReleaseSigning =
    releaseStoreFile != null && releaseStoreFile.exists() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.python121212.infinitebackrooms.app2"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.python121212.infinitebackrooms.app2"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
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
}
