plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.carcare.nativeapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.carcare.nativeapp"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        // MigrationTest가 옛 DB 구조(app/schemas/*.json)를 읽을 수 있게 테스트 APK에 넣습니다.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    buildFeatures {
        // XML 레이아웃마다 Binding 클래스가 생겨 findViewById 없이 화면 요소를 쓸 수 있습니다.
        viewBinding = true
        // BuildConfig.DEBUG: 개발용 샘플 데이터 카드를 디버그 빌드에서만 보이게 합니다.
        buildConfig = true
    }
}

// Room이 DB 구조를 app/schemas/ 에 JSON으로 남깁니다. DB 버전을 올릴 때 비교 기준이 됩니다.
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Aroom.schemaLocation=$projectDir/schemas")
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    // 기록 탭 목록 (ui/history/RecordAdapter)
    implementation(libs.recyclerview)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    // 하루 한 번 교체 시기·주행거리를 확인해 알림을 보냅니다 (notify/ReminderWorker).
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.room.testing)
}
