plugins { id("com.android.application") }
android {
    namespace = "es.diego.llamadas"
    compileSdk = 37
    defaultConfig {
        applicationId = "es.diego.llamadas"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
    }
    buildFeatures { aidl = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("io.github.raphimc:jump3r:1.0.6")
    testImplementation("junit:junit:4.13.2")
}
