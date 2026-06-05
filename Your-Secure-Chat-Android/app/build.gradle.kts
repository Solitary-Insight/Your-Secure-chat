plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("kotlin-parcelize")
    alias(libs.plugins.google.gms.google.services) // ✅ simple and works

//    id("com.google.devtools.ksp") version "2.1.0-1.0.29"
}

android {
    namespace = "com.example.prod"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.prod"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.firebase.database)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)


        // Retrofit for HTTP
        implementation("com.squareup.retrofit2:retrofit:2.11.0")

        // Gson converter
        implementation("com.squareup.retrofit2:converter-gson:2.11.0")

        // Coroutines support
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

        // OkHttp logging (optional for debugging)
        implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    implementation("pub.devrel:easypermissions:3.0.0")

    implementation("io.socket:socket.io-client:2.1.0") {
        exclude (group= "org.json", module= "json" )// use Android's built-in org.json
    }

    // Core WebRTC and JSON parsing
    implementation("com.google.code.gson:gson:2.8.8")
    implementation("io.github.webrtc-sdk:android:137.7151.04")


    val room_version = "2.6.1"

//    // 2. Room Dependencies
//    implementation("androidx.room:room-runtime:$room_version")
//    implementation("androidx.room:room-ktx:$room_version")
//    ksp("androidx.room:room-compiler:$room_version")
//
//    // 3. Lifecycle Dependencies (Required for lifecycleScope & LiveData)
//    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
//    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.8.7")
}