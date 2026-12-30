import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.chaquo.python")
}

android {
    namespace = "com.nettacker.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nettacker.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            // Hanya arm64-v8a (sesuai spesifikasi).
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// ---------------------------------------------------------------------------
// Python / Chaquopy
// ---------------------------------------------------------------------------

// Deteksi otomatis interpreter Python 3.11 untuk build (tanpa path absolut).
// Urutan: env BUILD_PYTHON -> .venv lokal di root proyek -> .venv di folder app ->
// python3.11 di PATH -> python3 di PATH.
val detectedBuildPython: String = run {
    val env = System.getenv("BUILD_PYTHON")?.takeIf { it.isNotBlank() }
    if (env != null) return@run env
    val candidates = listOf(
        rootProject.file(".venv/bin/python"),
        rootProject.file(".venv/bin/python3"),
        rootProject.file("app/.venv/bin/python"),
        rootProject.file("venv/bin/python")
    )
    candidates.firstOrNull { it.exists() }?.absolutePath ?: "python3.11"
}

// Folder wheel lokal, relatif terhadap root proyek (bukan path absolut).
val wheelsDir = rootProject.layout.projectDirectory.dir("tools/wheels")

/** Referensi PEP 508 ke wheel lokal: "nama @ file:///.../tools/wheels/<file>". */
fun localWheel(name: String, fileName: String): String {
    val f = wheelsDir.file(fileName).asFile
    require(f.exists()) { "Wheel lokal tidak ditemukan: ${f.absolutePath}" }
    return "$name @ ${f.toURI()}"
}

chaquopy {
    defaultConfig {
        version = "3.11"
        buildPython = listOf(detectedBuildPython)
        pip {
            // --no-deps: pip TIDAK me-resolve dependency sama sekali. Semua paket
            // yang masuk APK adalah daftar pin di bawah (lihat requirements-chaquopy.txt).
            // Ini mencegah paket "mengambang" (versi terbaru ikut tertarik) dan
            // mencegah backport lama `asyncio`/`argparse` dari PyPI menimpa stdlib
            // Python 3.11 (penyebab SyntaxError base_events.py line 296).
            options("--no-deps")

            // --- wheel lokal dari tools/wheels (path relatif terhadap root proyek) ---
            //  * impacket 0.11.0: hanya sdist di PyPI; wheel pure-python dibangun dari
            //    sdist resmi (kode & metadata tidak diubah).
            //  * paramiko 3.5.1: wheel dari sdist resmi, batas metadata bcrypt>=3.2
            //    dilonggarkan ke >=3.1.7 (Chaquopy hanya punya bcrypt 3.1.7 untuk cp311;
            //    API bcrypt.kdf yang dipakai identik).
            //  * nettacker 0.4.1: kode 100% sama dengan wheel PyPI resmi; hanya baris
            //    Requires-Dist pyopenssl<24 dilonggarkan ke <25 di METADATA.
            //  * ldapdomaindump 0.10.0: wheel resmi tanpa entri `.data/` (Chaquopy gagal
            //    memindahkan .data/scripts yang sudah dihapus pip saat --target).
            install(localWheel("impacket", "impacket-0.11.0-py3-none-any.whl"))
            install(localWheel("paramiko", "paramiko-3.5.1-py3-none-any.whl"))
            install(localWheel("ldapdomaindump", "ldapdomaindump-0.10.0-py3-none-any.whl"))
            install(localWheel("nettacker", "nettacker-0.4.1-py3-none-any.whl"))

            // --- pin dependency native (wheel Chaquopy cp311 arm64) ---
            install("cryptography==42.0.8")
            install("cffi==1.17.1")
            install("pycryptodomex==3.21.0")
            install("PyYAML==6.0.3")
            install("aiohttp==3.10.10")
            install("bcrypt==3.1.7")
            install("PyNaCl==1.5.0")
            install("pyOpenSSL==24.3.0")

            // --- pin semua dependency turunan Nettacker 0.4.1 (lihat requirements-chaquopy.txt) ---
            install("SQLAlchemy==2.0.36")
            install("Flask==3.1.3")
            install("Jinja2==3.1.6")
            install("MarkupSafe==3.0.3")
            install("Werkzeug==3.1.9")
            install("blinker==1.9.0")
            install("click==8.5.1")
            install("itsdangerous==2.2.0")
            install("aiohappyeyeballs==2.7.1")
            install("aiosignal==1.4.0")
            install("attrs==26.1.0")
            install("frozenlist==1.8.0")
            install("multidict==6.9.1")
            install("propcache==0.5.4")
            install("yarl==1.25.1")
            install("certifi==2026.11.20")
            install("charset-normalizer==3.5.3")
            install("idna==3.22")
            install("requests==2.34.2")
            install("urllib3==2.8.1")
            install("PySocks==1.7.1")
            install("six==1.17.0")
            install("dill==0.4.1")
            install("multiprocess==0.70.19")
            install("dnspython==2.9.2")
            install("py3dns==4.0.2")
            install("pyasn1==0.6.5")
            install("dsinternals==1.2.5")
            install("ldap3==2.9.1")
            install("netaddr==0.9.0")
            install("pycparser==3.12")
            install("PyMySQL==1.2.4")
            install("texttable==1.7.8")
            install("future==1.0.0")
            install("typing_extensions==4.16.0")
            install("zipp==3.23.1")
            install("chaquopy-libffi==3.3")
            install("chaquopy-libyaml==0.2.5")
        }
        // File data (YAML modul, locale, payload, web static) di dalam paket nettacker
        // harus bisa dibaca lewat open() di Android -> paksa ekstraksi ke filesystem.
        extractPackages("nettacker")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
}
