plugins {
    kotlin("multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val jvmMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation("org.openani.mediamp:mediamp-all:0.5.3")
                implementation("io.ktor:ktor-client-core:3.6.0")
                implementation("io.ktor:ktor-client-okhttp:3.6.0")
                implementation("io.ktor:ktor-client-websockets:3.6.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
                // Native Windows Media Foundation / DirectShow webcam capture.
                implementation("com.github.sarxos:webcam-capture:0.3.12")
                implementation("io.github.eduramiba:webcam-capture-driver-native:1.3.1")
                implementation("com.google.zxing:core:3.5.3")
                implementation("com.google.zxing:javase:3.5.3")
                implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.13.0")
                // Bundle the LGPL MPV runtime for Windows x64. Keep this platform-specific
                // instead of using the all-platform aggregator to avoid GPL Linux binaries.
                runtimeOnly("org.openani.mediamp:mediamp-mpv-runtime-windows-x64:0.5.3")
            }
        }
        val jvmTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "id.musikku.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
            )
            packageName = "MusikKu"
            packageVersion = "0.1.5"
            description = "MusikKu Desktop music player"
            vendor = "MusikKu"
        }
    }
}
