import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("kapt")
}

android {
    namespace = "org.erthi.quran"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.erthi.quran"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "0.1.0-dev.7"
        val supportEndpoint = providers.gradleProperty("erthiSupportEndpoint").orElse("").get()
        if (supportEndpoint.isNotEmpty()) {
            val endpoint = URI(supportEndpoint)
            require(endpoint.scheme == "https" && endpoint.host != null && endpoint.userInfo == null &&
                endpoint.query == null && endpoint.fragment == null)
        }
        resValue("string", "support_endpoint", supportEndpoint)
        val updateFeed = providers.gradleProperty("erthiUpdateFeed").orElse("").get()
        val updatePublicKey = providers.gradleProperty("erthiUpdatePublicKey").orElse("").get()
        require(updateFeed.isEmpty() == updatePublicKey.isEmpty()) {
            "Configure both the Erthi update feed and its public verification key."
        }
        if (updateFeed.isNotEmpty()) {
            val endpoint = URI(updateFeed)
            require(endpoint.scheme == "https" && endpoint.host != null && endpoint.userInfo == null &&
                endpoint.rawQuery == null && endpoint.rawFragment == null &&
                endpoint.rawPath.isNotEmpty() && updateFeed.none { it.isWhitespace() || it in "<>&'\"%" })
            require(updatePublicKey.matches(Regex("[A-Za-z0-9+/]+={0,2}")) && updatePublicKey.length <= 256)
        }
        resValue("string", "update_feed", updateFeed)
        resValue("string", "update_public_key", updatePublicKey)
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Default and Play builds have no permission to request APK installs.
    if (providers.gradleProperty("erthiUpdateFeed").orElse("").get().isNotEmpty()) {
        sourceSets.getByName("debug").manifest.srcFile("src/direct/AndroidManifest.xml")
        sourceSets.getByName("release").manifest.srcFile("src/direct/AndroidManifest.xml")
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("androidTest").assets.srcDir("schemas")
}
kotlin { jvmToolchain(17) }
kapt { arguments { arg("room.schemaLocation", "$projectDir/schemas") } }
dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.room:room-runtime:2.8.3")
    implementation("androidx.room:room-ktx:2.8.3")
    kapt("androidx.room:room-compiler:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.room:room-testing:2.8.3")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Original CC BY-SA file from the reciter, pinned to the revision used by its Arabic cues.
val bundledAudio = layout.buildDirectory.dir("generated/licensed-audio/res")
val stageLicensedFatiha by tasks.registering {
    val source = "https://upload.wikimedia.org/wikipedia/commons/f/f6/" +
        "Chapter_1%2C_Al-Fatiha_%28Mujawwad%29_-_Recitation_of_the_Holy_Qur%27an.mp3"
    val sha256 = "a819a37b86473f01d8f8ed477035bd737bde8530e6efc9486fe9448084bf0bdf"
    val cache = gradle.gradleUserHomeDir.resolve("erthi-audio/$sha256.mp3")
    val offline = gradle.startParameter.isOffline
    inputs.property("recordingSource", source)
    inputs.property("recordingSha256", sha256)
    outputs.dir(bundledAudio)
    doLast {
        val content = if (cache.isFile) cache.readBytes() else {
            check(!offline) { "The verified recording is absent from the offline Gradle cache." }
            val connection = URI(source).toURL().openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 20_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
                connection.setRequestProperty("If-Match", "be3b4e105e4b558803febc3d0b02624e")
                check(connection.responseCode == 200) { "The pinned recording could not be fetched." }
                connection.inputStream.use { it.readNBytes(1_386_547) }
            } finally {
                connection.disconnect()
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        check(content.size == 1_386_546 && digest == sha256) { "Bundled Al-Fatiha recording integrity check failed." }
        val destination = bundledAudio.get().file("raw/aaqib_fatiha_mujawwad.mp3").asFile
        destination.parentFile.mkdirs()
        destination.writeBytes(content)
    }
}
android.sourceSets.getByName("main").res.srcDir(bundledAudio)
tasks.named("preBuild") { dependsOn(stageLicensedFatiha) }
