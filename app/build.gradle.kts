import java.security.MessageDigest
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
        versionCode = 3
        versionName = "0.3.0"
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
