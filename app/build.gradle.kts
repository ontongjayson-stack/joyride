import java.security.MessageDigest
import java.net.URI
plugins { id("com.android.application") }
// Omit the ARM64-only inference library for a portable Java-only build.
val portable = providers.gradleProperty("portable").orNull == "true"
if (portable) layout.buildDirectory.set(layout.projectDirectory.dir("build/portable"))
android {
    buildFeatures { buildConfig = true }
    namespace = "za.ontong.openride"
    compileSdk = 35
    defaultConfig {
        applicationId = "za.ontong.openride"
        minSdk = 33
        targetSdk = 35
        buildConfigField("boolean", "HAS_QWEN", (!portable).toString())
        versionCode = 4
        versionName = "0.4.0"
        ndk {
            abiFilters.add("arm64-v8a")
            if (portable) abiFilters.add("armeabi-v7a")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.jniLibs.keepDebugSymbols += "**/*.so"
}

// Bind only the CPU native libraries via our small Java JNI shim.
val nativeAar = configurations.create("nativeAar") { isTransitive = false }
dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    nativeAar("dev.ffmpegkit-maintained:llama-android:0.1.1@aar")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
val unpackLlama = tasks.register<Sync>("unpackLlama") {
    from(provider {
        val aar = nativeAar.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(aar.readBytes()).joinToString("") { "%02x".format(it) }
        check(digest == "fdccf04c77de470004d7e54679bb918074ee9dbf31ea75af8c014d19c31e7501")
        zipTree(aar)
    })
    include("jni/arm64-v8a/*.so")
    into(layout.buildDirectory.dir("llama"))
}
if (!portable) {
    android.sourceSets["main"].jniLibs.directories.add("build/llama/jni")
    tasks.named("preBuild") { dependsOn(unpackLlama) }
}


// The model is a build input. The installed application needs no download or account.
val archive = rootProject.file(".gradle/speech/vosk-model-small-en-us-0.15.zip")
val voiceAssets = layout.buildDirectory.dir("voiceAssets")
val prepareSpeech by tasks.registering {
    val expected = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"
    inputs.property("modelSha256", expected)
    outputs.dir(voiceAssets)
    val offline = gradle.startParameter.isOffline
    doLast {
        if (!archive.isFile) {
            check(!offline) { "Build once online to fetch the verified speech model." }
            archive.parentFile.mkdirs()
            val tmp = File.createTempFile("model", ".tmp", archive.parentFile)
            try {
                URI("https://alphacephei.com/vosk/models/" + archive.name).toURL().openConnection().apply {
                    connectTimeout = 30000
                    readTimeout = 120000
                }.getInputStream().use { src -> tmp.outputStream().use { src.copyTo(it) } }
                check(tmp.renameTo(archive))
            } finally { tmp.delete() }
        }
        val actual = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(actual == expected) { "Model checksum mismatch. Remove " + archive + " and retry." }
        archive.copyTo(voiceAssets.get().file("milo-en.zip").asFile, overwrite = true)
    }
}
android.sourceSets["main"].assets.srcDir(voiceAssets.get().asFile)
tasks.named("preBuild") { dependsOn(prepareSpeech) }
