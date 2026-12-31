plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nothingtube.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nothingtube.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 243
        versionName = "2.5.1-beta16"
        val devPinHashEnv = (System.getenv("DEV_PASS_HASH") ?: "").trim().replace("\"", "")
        buildConfigField("String", "DEV_PIN_HASH", "\"$devPinHashEnv\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "platform"
    productFlavors {
        create("mobile") {
            dimension = "platform"
            applicationId = "com.nothingtube.app"
            buildConfigField("boolean", "IS_TV_BUILD", "false")
            manifestPlaceholders["appLabel"] = "NothingTube"
        }
        create("tv") {
            dimension = "platform"
            applicationId = "com.nothingtube.tv"
            buildConfigField("boolean", "IS_TV_BUILD", "true")
            manifestPlaceholders["appLabel"] = "NothingTube TV"
        }
    }

    val ksPath = System.getenv("NOTHINGTUBE_KEYSTORE_PATH")
    val ksFile = if (!ksPath.isNullOrBlank()) file(ksPath) else null
    if (ksFile != null && ksFile.exists()) {
        signingConfigs {
            create("release") {
                storeFile = ksFile
                storePassword = System.getenv("NOTHINGTUBE_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("NOTHINGTUBE_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("NOTHINGTUBE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir(layout.buildDirectory.dir("generated/byedpiJniLibs").get().asFile)
            jniLibs.srcDir(layout.buildDirectory.dir("generated/singboxJniLibs").get().asFile)
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val buildByeDpiNative by tasks.registering(Exec::class) {
    val outDir = layout.buildDirectory.dir("generated/byedpiJniLibs").get().asFile
    val scriptFile = rootProject.file("scripts/build_byedpi.sh")
    workingDir = rootProject.projectDir
    commandLine("bash", scriptFile.absolutePath, outDir.absolutePath)
    outputs.dir(outDir)
    onlyIf { scriptFile.exists() }
}

val buildSingBoxNative by tasks.registering(Exec::class) {
    val outDir = layout.buildDirectory.dir("generated/singboxJniLibs").get().asFile
    val scriptFile = rootProject.file("scripts/build_singbox.sh")
    workingDir = rootProject.projectDir
    commandLine("bash", scriptFile.absolutePath, outDir.absolutePath)
    outputs.dir(outDir)
    onlyIf { scriptFile.exists() }
}

gradle.taskGraph.whenReady {
    val buildingRelease = allTasks.any { it.name.startsWith("assemble") && it.name.endsWith("Release") }
    if (buildingRelease) {
        val kp = System.getenv("NOTHINGTUBE_KEYSTORE_PATH")
        val kf = if (!kp.isNullOrBlank()) file(kp) else null
        if (kf == null || !kf.exists()) {
            throw org.gradle.api.GradleException("Release keystore не настроен (NOTHINGTUBE_KEYSTORE_PATH) — подпись debug-ключом запрещена")
        }
    }
}

tasks.matching {
    it.name == "preBuild" || it.name.contains("JniLibFolders", ignoreCase = true)
}.configureEach {
    dependsOn(buildByeDpiNative, buildSingBoxNative)
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
