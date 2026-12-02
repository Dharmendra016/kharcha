plugins { id("com.android.application") }
android {
    namespace = "com.dharay.kharcha"
    compileSdk = 35
    defaultConfig { applicationId = "com.dharay.kharcha"; minSdk = 26; targetSdk = 35; versionCode = 4; versionName = "1.1.0" }
    signingConfigs {
        create("personal") {
            storeFile = rootProject.file("build/signing/personal.jks")
            storePassword = "android"
            keyAlias = "kharcha"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") { applicationIdSuffix = ".debug" }
        getByName("release") { signingConfig = signingConfigs.getByName("personal"); isMinifyEnabled = false }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
}
