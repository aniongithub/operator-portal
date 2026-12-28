plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
}

val probeKeystore = layout.buildDirectory.file("provider-probe.jks")
val generateProbeKeystore by tasks.registering(Exec::class) {
    outputs.file(probeKeystore)
    onlyIf { !probeKeystore.get().asFile.exists() }
    doFirst { probeKeystore.get().asFile.parentFile.mkdirs() }
    commandLine(
        "keytool",
        "-genkeypair",
        "-noprompt",
        "-keystore", probeKeystore.get().asFile.absolutePath,
        "-storetype", "JKS",
        "-storepass", "provider-probe-store-password",
        "-keypass", "provider-probe-key-password",
        "-alias", "provider-probe",
        "-keyalg", "RSA",
        "-keysize", "2048",
        "-validity", "3650",
        "-dname", "CN=Provider Security Probe, O=Operator Portal Tests, C=US",
    )
}

android {
    namespace = "com.mobilerun.portal.providerprobe"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mobilerun.portal.providerprobe"
        minSdk = 30
        targetSdk = 34
        versionCode = 1
        versionName = "1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("probe") {
            storeFile = probeKeystore.get().asFile
            storePassword = "provider-probe-store-password"
            keyAlias = "provider-probe"
            keyPassword = "provider-probe-key-password"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("probe")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

tasks.configureEach {
    if (name.startsWith("validateSigning") || name.startsWith("packageDebug")) {
        dependsOn(generateProbeKeystore)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
