import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    // google-services parses app/google-services.json to wire Firebase. The
    // plugin block below applies conditionally so dev builds without the
    // file still compile (push notifications no-op when Beams isn't init'd).
}

// Release signing — see keystore.properties.sample. The .jks lives outside
// the repo; if keystore.properties is missing we skip the signing config so
// debug builds still work, and assembleRelease fails explicitly.
val keystoreProps: Properties? = rootProject.file("keystore.properties")
    .takeIf { it.exists() }
    ?.let { f -> Properties().also { p -> f.inputStream().use { p.load(it) } } }

// Local.properties values — Beams Instance ID is checked in there because
// it's an environment-specific ID (different per project / per developer).
val localProps: Properties = Properties().also { p ->
    rootProject.file("local.properties").takeIf { it.exists() }
        ?.inputStream()?.use { p.load(it) }
}
val beamsInstanceId: String = localProps.getProperty("BEAMS_INSTANCE_ID") ?: ""
// Cloudflared quick tunnel URL (debug only). Rotate by re-running the tunnel
// and pasting the new https://...trycloudflare.com/customers_api/v1/ value
// into local.properties as API_BASE_URL. Falls back to a placeholder so a
// fresh checkout still configures — runtime calls will fail loudly until
// it's set.
// Debug-only sign-in quick-fill (LoginScreen's DEV button). Kept out of git:
// set DEV_LOGIN_EMAIL and DEV_LOGIN_PASSWORD in local.properties; the button
// hides when they are absent, and release builds always carry blanks.
val devLoginEmail: String = localProps.getProperty("DEV_LOGIN_EMAIL") ?: ""
val devLoginPassword: String = localProps.getProperty("DEV_LOGIN_PASSWORD") ?: ""
// The "Adv (debug)" button offers two dev counsel accounts, both signed in
// with DEV_ADV_PASSWORD: the one with data (DEV_ADV_EMAIL) and an empty one
// (DEV_ADV_EMPTY_EMAIL, default the empty dev test account). Blank hides an item.
val devAdvEmail: String = localProps.getProperty("DEV_ADV_EMAIL") ?: ""
val devAdvEmptyEmail: String = localProps.getProperty("DEV_ADV_EMPTY_EMAIL") ?: "loop.boardadvocate@example.org"
val devAdvPassword: String = localProps.getProperty("DEV_ADV_PASSWORD") ?: ""
// The Debug chip's client personas: "label|email|password" entries separated by ";" (REQ-072). Debug only; release is blank.
// Escaped for the Java string BuildConfig writes, so a quote or backslash in a password cannot break the build.
val devAccounts: String = (localProps.getProperty("DEV_ACCOUNTS") ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
val debugApiBaseUrl: String = localProps.getProperty("API_BASE_URL")
    ?: "https://set-API_BASE_URL-in-local-properties.invalid/customers_api/v1/"

// Apply google-services only if google-services.json is present. Lets dev
// builds without Firebase configured still compile cleanly.
val googleServicesFile = file("google-services.json")
if (googleServicesFile.exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}
// REQ-087: without google-services.json Firebase never starts and no push arrives. A release build is refused; a debug build warns.
gradle.taskGraph.whenReady {
    if (!googleServicesFile.exists()) {
        if (allTasks.any { (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.contains("Release") })
            throw GradleException("Push notifications need app/google-services.json from the Firebase console; release builds without it are refused.")
        logger.warn("WARNING: app/google-services.json is missing; this build has no push notifications.")
    }
}

android {
    namespace = "com.legumlex.client"
    compileSdk = 36

    useLibrary("android.test.runner")
    useLibrary("android.test.base")

    defaultConfig {
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
        applicationId = "com.legumlex.client"
        minSdk = 28
        targetSdk = 36
        versionCode = 22
        versionName = "0.9.8"

        vectorDrawables { useSupportLibrary = true }

        // Bundle native debug symbols (from third-party .so libs) into
        // native-debug-symbols.zip alongside the AAB so Play Console can
        // symbolicate native crashes and ANRs.
        ndk { debugSymbolLevel = "FULL" }
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile     = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias      = keystoreProps.getProperty("keyAlias")
                keyPassword   = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Google OAuth Web Client ID — must match the audience your server validates
        // against (Lexon's lexon_gmail_oauth_client_id Perfex option). Same value
        // for debug and release; if you set up a separate dev OAuth client, override
        // in the debug block only.
        val googleWebClientId =
            "1065355012726-h0ntfhfl4tn120kt9v23num8gvqqm55q.apps.googleusercontent.com"

        debug {
            // API_BASE_URL is read from local.properties (see top of this file).
            // To rotate the cloudflared quick tunnel:
            //   ~/bin/cloudflared tunnel --url http://localhost:80 --http-host-header lex.dvl.to
            // The --http-host-header flag is REQUIRED — without it the tunnel
            // hits devilbox's default vhost and the API returns HTML, which
            // Moshi rejects with "malformed JSON at path $".
            // Paste the new https://...trycloudflare.com/customers_api/v1/ URL
            // into local.properties as: API_BASE_URL=https://.../customers_api/v1/
            buildConfigField("String", "API_BASE_URL", "\"$debugApiBaseUrl\"")
            buildConfigField("String", "TARGET", "\"debug\"")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
            buildConfigField("String", "BEAMS_INSTANCE_ID", "\"$beamsInstanceId\"")
            buildConfigField("String", "DEV_LOGIN_EMAIL", "\"$devLoginEmail\"")
            buildConfigField("String", "DEV_LOGIN_PASSWORD", "\"$devLoginPassword\"")
            buildConfigField("String", "DEV_ADV_EMAIL", "\"$devAdvEmail\"")
            buildConfigField("String", "DEV_ADV_EMPTY_EMAIL", "\"$devAdvEmptyEmail\"")
            buildConfigField("String", "DEV_ADV_PASSWORD", "\"$devAdvPassword\"")
            buildConfigField("String", "DEV_ACCOUNTS", "\"$devAccounts\"")
            isMinifyEnabled = false
        }
        release {
            // REQ-055: `-PlexTarget=demo` builds the Play closed test against the demo host; absent or `live` is the
            // production release as before; anything else stops the build. One versionCode per upload across both.
            val lexTarget = (project.findProperty("lexTarget") as String?)?.trim()?.ifEmpty { null } ?: "live"
            val releaseApiBase = when (lexTarget) {
                "live" -> "https://www.legumlex.com/customers_api/v1/"
                "demo" -> "https://demo.legumlex.com/customers_api/v1/"
                else -> throw GradleException("lexTarget must be live or demo, not '$lexTarget'")
            }
            logger.lifecycle("Release target: $lexTarget -> $releaseApiBase")
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiBase\"")
            buildConfigField("String", "TARGET", "\"$lexTarget\"")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
            buildConfigField("String", "BEAMS_INSTANCE_ID", "\"$beamsInstanceId\"")
            buildConfigField("String", "DEV_LOGIN_EMAIL", "\"\"")
            buildConfigField("String", "DEV_LOGIN_PASSWORD", "\"\"")
            buildConfigField("String", "DEV_ADV_EMAIL", "\"\"")
            buildConfigField("String", "DEV_ADV_EMPTY_EMAIL", "\"\"")
            buildConfigField("String", "DEV_ADV_PASSWORD", "\"\"")
            buildConfigField("String", "DEV_ACCOUNTS", "\"\"")
            isMinifyEnabled = true
            // The native libraries' symbols (ML Kit and the like) go into the
            // bundle, so Play can name the functions in native crashes and
            // ANRs. Needs the NDK (installed: 26.3); FULL would add line numbers
            // at a much larger bundle.
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign with the release key when keystore.properties is present
            // (create("release") above only runs then). When it's absent this
            // resolves to null, so a Play-bound bundleRelease produces an
            // unsigned artifact and fails loudly — never a silent debug-signed
            // release. See keystore.properties.sample to configure the upload key.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // The Compose runtime test (SlotTableTest) calls android.os.Trace: a stub that answers nothing is enough.
    testOptions { unitTests.isReturnDefaultValues = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

// Razorpay's checkout POM requests `com.razorpay:standard-core:latest.integration`;
// a dynamic version makes Gradle list versions on Maven Central, which can
// answer 403. A pinned version resolves with a plain GET.
configurations.all {
    resolutionStrategy {
        force("com.razorpay:standard-core:1.7.23")
    }
}

dependencies {
    // Unit tests of the Daily Board's parsing, dates and grouping (REQ-008).
    testImplementation("junit:junit:4.13.2")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.text.google.fonts)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)

    implementation(libs.coil.compose)

    // Google Sign-In via Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Explicit coroutines (needed for viewModelScope launches + suspend code in repos)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)

    // ML Kit document scanner (PDF + JPEG output) — used by the doc-request
    // fulfilment flow to let clients scan documents directly from camera.
    implementation(libs.mlkit.document.scanner)

    // Razorpay Checkout: an invoice paid in the app (feature/finance/Checkout.kt).
    // The host Activity implements PaymentResultWithDataListener.
    implementation("com.razorpay:checkout:1.6.41")
    // The pay-first hosted page opens in a browser tab (Custom Tab), no SDK (REQ-008).
    implementation("androidx.browser:browser:1.8.0")
    // REQ-118: Google Play Billing for the Counsel plan (subscription counsel_plan); literal, like Razorpay (libs.versions.toml is the owner's).
    // The Java artifact: billing-ktx 8.1+ pulls kotlin-stdlib 2.2+, which this project's Kotlin 2.0 compiler cannot read.
    implementation("com.android.billingclient:billing:9.2.1")
    // Google's code scanner: reads a QR (the CNR) with no camera permission of ours (REQ-008).
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // REQ-177: the join link's QR code, drawn in the app (literal, as Razorpay: libs.versions.toml is the owner's).
    implementation("com.google.zxing:core:3.5.3")

    // Firebase Messaging + Pusher Beams. Beams uses FCM under the hood; we
    // subscribe to `contact-{id}` interests after login and the server fires
    // pushes via the customers_api push_helper. The two libs MUST resolve via
    // the BOM so all firebase-* artifacts stay version-aligned.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.pusher.push.notifications)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
