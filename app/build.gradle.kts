plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 版本号：CI 用 GitHub 的运行编号，每次推送自动 +1
val ciVersionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// 举报表单（Google 表单）和隐私政策网址；CI 的 Variables 可以覆盖
fun env(name: String, default: String = "") = System.getenv(name)?.ifBlank { null } ?: default

android {
    namespace = "com.hoozhenhong.junshi"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hoozhenhong.junshi"
        minSdk = 26
        targetSdk = 36
        versionCode = ciVersionCode
        versionName = "1.0.$ciVersionCode"
        buildConfigField("String", "REPORT_URL", "\"${env("REPORT_URL", "https://docs.google.com/forms/d/e/1FAIpQLSfdNhTZMQ2M-aGFn4OOLo_nuXIbOjfyXH0MrwwhDd8uZqC_iw/formResponse")}\"")
        buildConfigField("String", "REPORT_FIELD_REASON", "\"${env("REPORT_FIELD_REASON")}\"")
        buildConfigField("String", "REPORT_FIELD_TEXT", "\"${env("REPORT_FIELD_TEXT", "entry.1634125411")}\"")
        buildConfigField("String", "PRIVACY_URL", "\"${env("PRIVACY_URL", "https://zhenhong0812-commits.github.io/liaotian-junshi/privacy.html")}\"")
    }

    signingConfigs {
        create("upload") {
            val ks = System.getenv("UPLOAD_KEYSTORE_PATH")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("UPLOAD_KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("upload")
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
