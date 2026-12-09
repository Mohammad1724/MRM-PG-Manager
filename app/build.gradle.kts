plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mrm.pgmanager"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mrm.pgmanager"
        minSdk = 26
        targetSdk = 35
        versionCode = 41
        versionName = "0.16.13"
        // فقط برای «نمایش»: کامیتِ سازندهٔ همین APK (در CI = GITHUB_SHA). versionName عمداً
        // دست‌نخورده می‌ماند چون در متادیتای بک‌آپ هم نوشته می‌شود.
        buildConfigField("String", "BUILD_SHA", "\"${System.getenv("GITHUB_SHA")?.take(7) ?: "dev"}\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // Strong Skipping (پیش‌فرضِ کامپایلرهای جدیدترِ Compose؛ در 1.5.x باید دستی
        // روشن شود): کامپوزبل‌هایی که پارامترِ «ناپایدار» می‌گیرند (List، مدل‌های
        // داده، …) هم می‌توانند از بازسازیِ بی‌دلیل معاف شوند و لامبداهایی که
        // چنین مقادیری را می‌گیرند به‌خاطر سپرده می‌شوند. بدونِ آن، هر تغییرِ کوچکِ
        // state در صفحهٔ کاربران (حتی جمع‌شدنِ سربرگ با اسکرول) همهٔ ردیف‌های
        // دیده‌شده را دوباره می‌ساخت.
        freeCompilerArgs += listOf(
            "-P",
            "plugin:androidx.compose.compiler.plugins.kotlin:experimentalStrongSkipping=true"
        )
    }

    signingConfigs {
        create("release") {
            // مقادیر فقط در GitHub Actions از Secrets تزریق می‌شوند؛ هیچ کلیدی داخل repo نیست.
            val storePath = providers.gradleProperty("RELEASE_STORE_FILE").orNull
            if (storePath != null) {
                // نکته: `file(...)` مسیرِ نسبی را نسبت به همین ماژول حساب می‌کند،
                // یعنی `app/mrm-release.p12` می‌شد `app/app/mrm-release.p12` و
                // امضای ریلیز با «فایل وجود ندارد» شکست می‌خورد. ورک‌فلو مسیر را
                // نسبت به ریشهٔ مخزن می‌دهد، پس از ریشه حساب می‌کنیم. مسیرِ مطلق
                // هم دست‌نخورده می‌ماند.
                storeFile = rootProject.file(storePath)
                val storePw = providers.gradleProperty("RELEASE_STORE_PASSWORD").orNull
                storePassword = storePw
                keyAlias = providers.gradleProperty("RELEASE_KEY_ALIAS").orNull
                // ورک‌فلو RELEASE_KEY_PASSWORD را پاس نمی‌دهد و امضا با «کلمهٔ عبورِ
                // کلید نیست» می‌ایستاد. در PKCS12 رمزِ کلید و رمزِ فایل عملاً یکی
                // هستند، پس اگر جداگانه داده نشد از همان رمزِ فایل استفاده می‌کنیم.
                keyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").orNull ?: storePw
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        getByName("release") {
            // R8: کدِ استفاده‌نشده (از جمله هزاران آیکونِ material-icons-extended که
            // به کار نمی‌روند) و منابعِ بی‌استفاده حذف می‌شوند و کد بهینه می‌شود؛ dex
            // کوچک‌تر یعنی نصب و شروعِ سریع‌تر. نام‌ها عمداً مبهم نمی‌شوند
            // (`-dontobfuscate` در proguard-rules.pro) تا stack trace‌ها خوانا بمانند و
            // هیچ‌چیز به‌خاطرِ reflection با نام نشکند. قواعدِ لازمِ کتابخانه‌ها
            // (Tink، OkHttp، WorkManager، Compose) همراهِ خودشان می‌آید؛ چند مورد
            // برای اطمینان در proguard-rules.pro تکرار شده است.
            // بیلدِ سریعِ CI برای دورهای اصلاح: با -PskipR8 امضا همانِ ریلیز
            // می‌ماند (نصب به‌صورتِ آپدیت روی نسخهٔ قبلی ممکن است) ولی R8 و
            // کوچک‌سازیِ منابع رد می‌شوند. بیلدِ کاملِ نهایی بدونِ این
            // پراپرتی گرفته می‌شود تا قواعدِ R8 همان‌جا آزموده شوند.
            val skipR8 = providers.gradleProperty("skipR8").map { it.toBoolean() }.getOrElse(false)
            isMinifyEnabled = !skipR8
            isShrinkResources = !skipR8
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // Compose behavior tests need merged resources, and Robolectric's file descriptor shadow
    // needs reflective access to java.io when testing FileProvider streams on JDK 17.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
                // Robolectric resolves its instrumented SDK independently of Gradle.
                // Use Maven Central's canonical endpoint rather than repo1.
                it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
                it.testLogging {
                    events("failed", "standardOut", "standardError")
                    showStandardStreams = true
                }
            }
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.activity:activity-compose:1.9.1")
    // پروفایلِ پایه را روی دستگاه نصب می‌کند. بدون این، APKای که دستی نصب
    // می‌شود (خارج از پلی‌استور) از پروفایل‌های آماده‌ای که کتابخانه‌های کامپوز
    // همراه خودشان دارند هیچ استفاده‌ای نمی‌کند و همه‌چیز باید با JIT گرم شود.
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // تست‌های واحد (JVM)
    testImplementation("junit:junit:4.13.2")
    // رفتارِ لمس (clickable/pressScale) را با رویدادهای واقعیِ pointer می‌سنجد؛ فقط تست، نه APK.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.work:work-testing:2.9.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    // org.json در JVM tests استاب است؛ پیاده‌سازی واقعی لازم داریم.
    testImplementation("org.json:json:20240303")
}
