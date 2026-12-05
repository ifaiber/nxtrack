plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.saldoclaro.app"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 61
        versionName = "0.33.19"
    }
    flavorDimensions += "distribution"
    productFlavors {
        create("production") {
            dimension = "distribution"
            applicationId = "com.nxtrack.app"
            manifestPlaceholders["appLabel"] = "NXTrack"
        }
        create("preview") {
            dimension = "distribution"
            applicationId = "com.saldoclaro.app.reductionpreview"
            versionCode = 63
            versionName = "0.33.21"
            manifestPlaceholders["appLabel"] = "Saldo Claro (prueba)"
        }
    }
    buildFeatures { compose = true }
}
androidComponents {
    beforeVariants { variant ->
        val distribution = variant.productFlavors.single().second
        variant.enable = distribution == "production" && variant.buildType == "release" ||
            distribution == "preview" && variant.buildType == "debug"
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(project(":home"))
    implementation(project(":recurring"))
    implementation(project(":backup"))
    implementation(project(":settings"))
    implementation(project(":reports"))
    implementation(project(":categories"))
    implementation(project(":accounts"))
    implementation(project(":movements"))
    implementation(project(":budgets"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.9")
}
