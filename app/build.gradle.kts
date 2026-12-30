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

chaquopy {
    defaultConfig {
        version = "3.11"
        buildPython = listOf("/workspace/.venv/bin/python")
        pip {
            // --- Wheel lokal (lihat tools/wheels + README "Catatan dependency") ---
            // Chaquopy memakai `pip install --only-binary :all:` pada platform android,
            // sehingga beberapa paket yang tidak punya wheel Android harus dibantu:
            //  * apsw, uvloop, ipaddr: metadata-only placeholder (tidak ada wheel Android /
            //    hanya sdist). Nettacker menangani ImportError apsw (fallback SQLAlchemy,
            //    use_apsw_for_sqlite=False di bridge) dan memakai shim uvloop.py di
            //    app/src/main/python; ipaddr tidak pernah diimpor.
            //  * impacket 0.11.0: hanya sdist di PyPI; wheel pure-python dibangun dari
            //    sdist resmi (dependensi metadata tidak diubah).
            //  * paramiko 3.5.1: metadata bcrypt>=3.2 dilonggarkan ke >=3.1.7 karena
            //    Chaquopy hanya punya bcrypt 3.1.7 untuk cp311 (API bcrypt.kdf sama).
            //  * nettacker 0.4.1: metadata pyopenssl<24 dilonggarkan ke <25 karena
            //    Chaquopy hanya punya cryptography 42.0.8 (pyOpenSSL 23.x minta <42).
            //    Kode Nettacker 100% sama dengan wheel PyPI resmi; hanya baris
            //    Requires-Dist di METADATA yang berubah.
            install("apsw @ file:///workspace/tools/wheels/apsw-3.50.0.0-py3-none-any.whl")
            install("ipaddr @ file:///workspace/tools/wheels/ipaddr-2.2.0-py3-none-any.whl")
            install("uvloop @ file:///workspace/tools/wheels/uvloop-0.21.0-py3-none-any.whl")
            install("impacket @ file:///workspace/tools/wheels/impacket-0.11.0-py3-none-any.whl")
            install("paramiko @ file:///workspace/tools/wheels/paramiko-3.5.1-py3-none-any.whl")
            install("nettacker @ file:///workspace/tools/wheels/nettacker-0.4.1-py3-none-any.whl")
            //  * ldapdomaindump 0.10.0: wheel-nya berisi direktori `.data/scripts` yang
            //    dihapus pip saat --target tetapi masih dicoba dipindah Chaquopy
            //    (FileNotFoundError di pip_install.move_pure). Wheel dibangun ulang
            //    tanpa entri .data (kode sama).
            install("ldapdomaindump @ file:///workspace/tools/wheels/ldapdomaindump-0.10.0-py3-none-any.whl")

            // --- Pin dependency native agar memakai wheel Chaquopy (cp311 arm64) ---
            install("cryptography==42.0.8")
            install("cffi==1.17.1")
            install("pycryptodomex==3.21.0")
            install("PyYAML==6.0.3")
            install("aiohttp==3.10.10")
            install("bcrypt==3.1.7")
            install("PyNaCl==1.5.0")
            install("pyOpenSSL==24.3.0")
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
}
