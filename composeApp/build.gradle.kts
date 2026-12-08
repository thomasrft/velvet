import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate()

    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain by getting

        val jvmCommonMain by creating {
            dependsOn(commonMain)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
                implementation(compose.materialIconsExtended)

                implementation("io.coil-kt.coil3:coil-compose:3.0.4")
                implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            }
        }

        val androidMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.datastore:datastore-preferences:1.1.2")
                implementation("androidx.tvprovider:tvprovider:1.0.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

                implementation("androidx.media3:media3-exoplayer:1.5.1")
                implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
                implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
                implementation("androidx.media3:media3-ui:1.5.1")
                implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
                implementation("androidx.media3:media3-common:1.5.1")
                implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
            }
        }

        val commonTest by getting

        val jvmCommonTest by creating {
            dependsOn(commonTest)
            dependencies {
                implementation(kotlin("test"))
                implementation("junit:junit:4.13.2")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
            }
        }

        val androidUnitTest by getting {
            dependsOn(jvmCommonTest)
        }

        val desktopTest by getting {
            dependsOn(jvmCommonTest)
        }
    }
}

android {
    namespace = "io.freeflix.tv"
    compileSdk = 35

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")

    defaultConfig {
        applicationId = "io.velvet.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("VELVET_KEYSTORE_PATH")
            val ksPassword = System.getenv("VELVET_KEYSTORE_PASSWORD")
            val ksAlias = System.getenv("VELVET_KEY_ALIAS")
            val ksKeyPassword = System.getenv("VELVET_KEY_PASSWORD")
            if (!ksPath.isNullOrBlank() &&
                !ksPassword.isNullOrBlank() &&
                !ksAlias.isNullOrBlank() &&
                !ksKeyPassword.isNullOrBlank()
            ) {
                storeFile = file(ksPath)
                storePassword = ksPassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSign = signingConfigs.getByName("release")
            signingConfig = if (releaseSign.storeFile != null && releaseSign.storeFile!!.exists()) {
                releaseSign
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

compose.desktop {
    application {
        mainClass = "io.freeflix.tv.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Velvet"
            packageVersion = "1.1.0"
            description = "Velvet - Streamlined Stremio cinema and series client"
            vendor = "Velvet"
            modules("java.net.http", "java.logging", "java.naming", "jdk.crypto.ec")

            macOS {
                bundleID = "io.velvet.desktop"
                iconFile.set(project.file("src/desktopMain/resources/icon.icns"))
            }
            linux {
                packageName = "velvet"
                iconFile.set(project.file("src/desktopMain/resources/icon.png"))
            }
            windows {
                menuGroup = "Velvet"
                shortcut = true
                upgradeUuid = "9d4f7c1e-3a28-4f6b-9c12-7e8a4b3c5d01"
            }
        }
    }
}
