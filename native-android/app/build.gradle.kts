import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.github.triplet.play")
    id("com.google.gms.google-services")
}

// 릴리스 서명 자격 — keystore.properties(gitignore, 시크릿)에서 로드
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Play 업로드 자격 — play.properties(gitignore) 또는 PLAY_CREDENTIALS 환경변수.
// JSON 키 파일 경로만 참조하고 내용은 저장소에 두지 않는다.
val playProps = Properties().apply {
    val f = rootProject.file("play.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val playCredentialsPath: String? =
    System.getenv("PLAY_CREDENTIALS") ?: playProps.getProperty("credentialsFile")

// Supabase 설정 — local.properties(gitignore) 또는 환경변수. 값이 없으면 빈 문자열로
// 빌드되고 앱은 인증 없이 그대로 동작한다 (SupabaseConfig.isConfigured == false)
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun supabaseProp(name: String): String =
    System.getenv(name) ?: localProps.getProperty(name.lowercase().replace("_", ".")) ?: ""

android {
    namespace = "site.smap.gugudan"
    compileSdk = 36

    defaultConfig {
        applicationId = "site.smap.gugudan"
        minSdk = 28          // 처음엔 SceneView(Filament) 요구. 2.9.0 에서 SceneView 제거 — 낮출지는 별도 검토 (기기 커버리지 ~97%)
        targetSdk = 36
        versionCode = 34     // vc34: 2.12.0 구구 기차(4번째 게임)·홈 게임 문 2×2. vc33: 2.11.1 — Play "오래된 SDK" 경고 대응(androidx.fragment 1.1.0 → 1.8.9). vc32: 2.11.0 빙고·도감 24종·꾸미기 34종
        versionName = "2.12.0"

        buildConfigField("String", "SUPABASE_HOST", "\"${supabaseProp("SUPABASE_HOST")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${supabaseProp("SUPABASE_ANON_KEY")}\"")
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 의사 현지화(en-XA 길게·ar-XB 오른쪽→왼쪽) — 영어 길이 넘침 점검용, 출시 빌드에는 없다
            isPseudoLocalesEnabled = true
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            // Play Console 크래시/ANR 분석용 — 라이브러리 네이티브 .so(androidx graphics·datastore) 디버그 심볼을 AAB에 포함
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // 낭독 음성(assets/voice/<언어>/*.m4a)은 압축하지 않는다 — openFd 로 바로 재생하려면 비압축이어야 한다
    androidResources {
        noCompress += "m4a"
        // 앱 언어는 ko·en·ja 셋 — 라이브러리의 다른 언어 리소스를 빼고, Android 13+ 앱별 언어 목록도 이 셋만
        // (기본 values/ 는 영어 = res/resources.properties)
        localeFilters += listOf("en", "ko", "ja", "hi", "vi", "in")
        generateLocaleConfig = true
    }
    // 언어 분할을 끈다 — 켜 두면 Play 가 기기 언어 리소스만 설치해, 앱별 언어를 다른 언어로 고르면
    // 그 언어 문자열이 없어 영어로 폴백한다. 문자열 세 언어는 수십 KB 라 비용이 작다
    bundle {
        language {
            enableSplit = false
        }
    }
}

// 업로드 대상은 기본 internal 트랙. 트랙/상태는 CLI 로 덮어쓸 수 있다
// (예: ./gradlew publishReleaseBundle --track internal).
play {
    if (playCredentialsPath != null) {
        serviceAccountCredentials.set(file(playCredentialsPath))
    } else {
        // 자격이 없으면 업로드 태스크만 비활성 — 빌드는 그대로 통과시킨다
        enabled.set(false)
    }
    track.set("internal")
    defaultToAppBundles.set(true)
    releaseStatus.set(com.github.triplet.gradle.androidpublisher.ReleaseStatus.DRAFT)
}

// Kotlin 2.4.0: kotlinOptions DSL 폐기 → compilerOptions로 마이그레이션
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.datastore:datastore-preferences:1.1.4")
    // 학습 알림 예약 — 재부팅 후에도 예약이 유지되고 절전(Doze)을 존중한다
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("com.android.billingclient:billing-ktx:8.0.0")
    // 앱 평가 요청 — Play In-App Review (ReviewPolicy 가 시점을 정한다, iOS requestReview 대응)
    implementation("com.google.android.play:review:2.0.2")
    // Play Console "오래된 SDK" 경고 대응 — play-services-base/basement(결제·Firebase 가 끌어옴)가
    // androidx.fragment 1.1.0 을 전이 의존성으로 가져온다. 앱 코드는 쓰지 않지만 최신판으로 올려 덮어쓴다
    implementation("androidx.fragment:fragment:1.8.9")
    // 원격 푸시(FCM) + 이용 통계(Analytics, 2026-11-30 도입) — 광고 ID·SSAID·광고 개인화는 매니페스트에서 끄고
    // AD_ID 권한도 지운다 (아동 대상 앱·Play 가족 정책). 이벤트는 services/AppAnalytics.kt 에서만 보낸다
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-analytics")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test:2.1.20")
}
