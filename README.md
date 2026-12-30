# Nettacker Android

Aplikasi Android (Kotlin + Jetpack Compose Material 3) yang membungkus **OWASP Nettacker** asli
lewat **Chaquopy** (Python 3.11). Semua fitur berjalan lokal di perangkat, arm64-v8a saja.

## Download APK

[**app-debug.apk (v1.0.0, ±61 MB)**](https://github.com/ddmitcyber/nettacker-android/releases/download/v1.0.0/app-debug.apk) — arm64-v8a, minSdk 26.
Halaman rilis: https://github.com/ddmitcyber/nettacker-android/releases/tag/v1.0.0
SHA-256: `c3417d2f76d5f384baaca4ed09ad197fdc265700c2d5f7379877cf4db456006e`

> ⚠️ **Hanya untuk pengujian keamanan yang sah.** Scan hanya boleh dijalankan ke target milik
> sendiri atau target yang Anda punya izin tertulis. Aplikasi menampilkan dialog peringatan
> sebelum scan pertama (tombol "Saya mengerti").

---

## 1. Status verifikasi

| Item | Hasil |
|---|---|
| Nettacker sumber | `nettacker-src` = commit `295d2a4a5ce7a3257ab79aae916becb63a2ab779` (master, versi 0.4.2-dev) |
| Nettacker terpasang (pip) | **0.4.1** (`nettacker==0.4.1`, release "QUIN") |
| Versi di aplikasi | Chaquopy `pip install nettacker==0.4.1`, About screen menampilkan `0.4.1` |
| APK debug | `app/build/outputs/apk/debug/app-debug.apk` — **±60,6 MB** (63.566.154 byte) |
| Modul YAML di dalam APK | **158 file YAML** di `assets/chaquopy/requirements-common.imy`: **134 modul** (`nettacker/modules/**.yaml`) + 24 file locale (`nettacker/locale/*.yaml`) |
| Manual di assets | `app/src/main/assets/nettacker_manual.txt` (±15,4 KB) — dibuat dari output asli `--help`, `--show-all-modules` & `--show-all-profiles` (flag list, 127 profile, 134 modul) |
| Modul yang dikenal aplikasi | **134 modul** (sama dengan jumlah YAML modul di paket pip; `icmp_scan` dikenal tapi ditolak/di-hide di UI) |

Bukti desktop (dijalankan di workspace yang sama):

```
$ .venv/bin/nettacker -i 127.0.0.1 -m port_scan -g 8080 -t 10 -T 3 -o docs/nettacker/proof/result_final.json
[+] report saved in docs/nettacker/proof/result_final.json and database
[+] ScanID: swqmwivfdywxscvjsttkshtxmuqglitx done!
```

Snippet `docs/nettacker/proof/result_final.json` (1 event):

```json
[{"scan_id": "swqmwivfdywxscvjsttkshtxmuqglitx", "target": "127.0.0.1", "module_name": "port_scan",
  "port": 8080, "date": "2026-12-30 17:40:50.656403",
  "event": "host: 127.0.0.1 method: tcp_connect_send_and_receive port: 8080 timeout: 3 ...",
  "json_event": {"timeout": 3, "host": "127.0.0.1", "port": 8080, ...}}]
```

Pemanggilan dari Android (`nettacker_bridge.py`) memakai jalur yang sama: argumen dari
`CommandValidator` (Kotlin) → `sys.argv = ["nettacker", ...args, "-o", outPath]` →
`Nettacker()` → `expand_targets()` → `scan_target_group()` di thread (bukan multiprocessing) →
`create_report()` → baca JSON. Jadi format output Android = format output desktop di atas.

---

## 2. Yang dibutuhkan untuk build dari nol (cloud Linux, tanpa Android Studio)

- JDK 17 (`/usr/lib/jvm/java-17-openjdk-amd64`)
- Android SDK di `/opt/android-sdk` (cmdline-tools, `platforms;android-35`,
  `build-tools;35.0.0`, `platform-tools`), `local.properties` berisi `sdk.dir=/opt/android-sdk`
- Python 3.11 untuk venv build (`python3 -m venv .venv`)
- Koneksi internet (unduh Gradle 8.14.3, AGP, dependency Maven, wheel pip)

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME=/opt/android-sdk
export GRADLE_USER_HOME=/root/.gradle-clean   # hindari init.gradle rusak di /root/.gradle bila ada
./gradlew assembleDebug
```

> Catatan: `build.gradle.kts` **mendeteksi otomatis** interpreter Python 3.11 untuk build
> (tidak ada path absolut): env `BUILD_PYTHON` → `.venv/bin/python` di root proyek →
> `app/.venv/bin/python` → `venv/bin/python` → `python3.11` di PATH. Wheel lokal di
> `tools/wheels/` juga dirujuk relatif terhadap root proyek.

### 2.1 Reproduksi langkah Nettacker (yang dilakukan sebelum menulis kode)

```bash
git clone --depth 1 https://github.com/OWASP/Nettacker.git nettacker-src   # commit 295d2a4a...
python3 -m venv .venv
.venv/bin/pip install nettacker==0.4.1
.venv/bin/pip show nettacker
.venv/bin/nettacker --help                > docs/nettacker/help.txt
.venv/bin/nettacker --show-all-modules    > docs/nettacker/show-all-modules.txt
.venv/bin/nettacker --show-all-profiles   > docs/nettacker/show-all-profiles.txt
```

- Lokasi paket: `.venv/lib/python3.11/site-packages/nettacker`
- **YAML modul disertakan di paket pip**: 134 file `nettacker/modules/**/*.yaml`
  (brute, scan, vuln) + 24 locale. Tidak perlu menyalin dari `nettacker-src` ke assets.
- `docs/nettacker/nettacker_manual.txt` → disalin ke `app/src/main/assets/nettacker_manual.txt`
  dan dikirim sebagai system prompt setiap request AI.
- Modul unik: `hoteldruid_cve_2021-37833_vuln` (nama file memakai tanda hubung, tetap dimuat Nettacker).
- `--show-all-modules` melaporkan "135 modules loaded" tetapi 134 YAML modul yang benar-benar ada
  (134 = jumlah `nettacker/modules/**/*.yaml`).

### 2.2 Dependency Python & risiko native (Chaquopy)

Dependency dari metadata `nettacker 0.4.1` (pip):

```
aiohttp, apsw, argparse, asyncio, flask, impacket, ipaddr, multiprocess, netaddr,
paramiko, py3dns, pymysql, pyopenssl, pysocks, pyyaml, requests, sqlalchemy,
texttable, uvloop, zipp
```

Risiko native (butuh `.so` arm64): **cryptography** (Rust), **pyOpenSSL** (butuh cryptography),
**cffi**, **bcrypt**, **PyNaCl** (libsodium), **pycryptodomex**, **PyYAML** (libyaml),
**aiohttp** (yarl/multidict/frozenlist), **uvloop**, **apsw** (SQLite C), **markupsafe**.

Solusi yang dipakai:

**a. Semua paket dipin, tanpa resolusi dependency (`--no-deps`).**
Blok `chaquopy { defaultConfig { pip { ... } } }` di `app/build.gradle.kts` memakai
`options("--no-deps")` dan mencantumkan **setiap** paket dengan versi persis
(lihat `requirements-chaquopy.txt`, 46 pin `==` + 4 wheel lokal `@ file:`).
Karena pip tidak me-resolve apa pun, tidak ada paket yang bisa "mengambang" ke versi
terbaru — daftar di `requirements-chaquopy.txt` = isi `requirements-common.imy` di APK.

**b. Root cause error runtime `SyntaxError: invalid syntax (base_events.py, line 296)`.**
Nettacker 0.4.1 mendeklarasikan dependency `asyncio` dan `argparse`. Keduanya adalah
paket backport lama di PyPI (`asyncio 3.4.3`, `argparse 1.4.0`) yang menaruh modul
bernama sama dengan stdlib, sehingga **menimpa** `asyncio`/`argparse` bawaan Python 3.11.
`asyncio/base_events.py` baris 296 berisi `future = tasks.async(future, loop=self)` —
`async` sudah menjadi keyword sejak Python 3.7 → `SyntaxError` setiap kali ada
`import asyncio` (dipicu `import sqlalchemy` → `sqlalchemy/util` → `asyncio`).
Perbaikannya di pin/paket, bukan di kode: kedua backport **tidak diinstal** (tidak ada di
`requirements-chaquopy.txt`), sehingga `import asyncio` / `import argparse` memakai
stdlib Python 3.11 yang memang tersedia di APK
(`assets/chaquopy/stdlib-common.imy` + `_asyncio.cpython-311.so`).

**c. SQLAlchemy dipin ke `2.0.36`** (versi yang terbukti jalan di Python 3.11).

**d. Wheel lokal di `tools/wheels/`** (dirujuk relatif lewat `localWheel(...)`):

| Paket | Masalah | Penanganan |
|---|---|---|
| `cryptography` | versi terbaru butuh compile | pin **42.0.8** (wheel Chaquopy cp311 arm64) |
| `pyOpenSSL` | 23.x butuh cryptography <42 | pin **24.3.0**; batas `pyopenssl<24` di metadata nettacker dilonggarkan jadi `<25` (hanya di METADATA wheel lokal) |
| `cffi`, `pycryptodomex`, `PyYAML`, `aiohttp`, `bcrypt`, `PyNaCl` | butuh wheel Android | pin **1.17.1 / 3.21.0 / 6.0.3 / 3.10.10 / 3.1.7 / 1.5.0** |
| `chaquopy-libffi`, `chaquopy-libyaml` | dibutuhkan `cffi` & `PyYAML` (index Chaquopy) | pin **3.3 / 0.2.5** |
| `paramiko` | 3.5.1 minta `bcrypt>=3.2`, Chaquopy hanya punya 3.1.7 | wheel lokal 3.5.1 dari sdist resmi, batas `bcrypt>=3.1.7` (API `bcrypt.kdf` sama) |
| `impacket` | hanya sdist di PyPI | wheel pure-python 0.11.0 dibangun dari sdist resmi |
| `ldapdomaindump` | Chaquopy gagal memindahkan `.data/` | wheel lokal tanpa `ldapdomaindump-0.10.0.data/` |
| `apsw` | tidak ada wheel Android | **tidak diinstal**; `try: import apsw except ImportError` + `use_apsw_for_sqlite=False` → fallback SQLAlchemy |
| `uvloop` | tidak ada wheel Android | **tidak diinstal**; diganti shim `app/src/main/python/uvloop.py` |
| `ipaddr` | hanya sdist, tidak pernah di-import Nettacker | **tidak diinstal** |

Catatan: **tidak ada scanner buatan sendiri** — yang dieksekusi tetap kode OWASP Nettacker 0.4.1.

### 2.3 Verifikasi cepat di venv Python 3.11

```bash
python3.11 -m venv /tmp/venv-verify
/tmp/venv-verify/bin/pip install --no-deps -r requirements-chaquopy.txt   # dari root repo
/tmp/venv-verify/bin/python -c "import sqlalchemy; import nettacker; print(sqlalchemy.__version__)"
# -> 2.0.36
```

> `chaquopy-libffi` dan `chaquopy-libyaml` hanya ada di index Chaquopy (khusus Android);
> di venv desktop keduanya dilewati, paket lain dipasang persis seperti daftar.

---

## 3. Versi dependency

**Build:** Gradle 8.14.3 · AGP 8.13.2 · Kotlin 2.2.21 · KSP 2.2.21-2.0.5 · Chaquopy **17.2.0**
(versi Chaquopy terbaru yang kompatibel dengan AGP 8.13.2; Python 3.11) · JDK 17 ·
compileSdk/targetSdk **35**, minSdk **26**, ABI **arm64-v8a** saja.

**Android (Kotlin):**
`compose-bom 2025.05.01` (ui/graphics/tooling-preview/material3 dari BOM) ·
`material-icons-extended 1.7.8` · `core-ktx 1.16.0` · `activity-compose 1.10.1` ·
`lifecycle-runtime-ktx 2.9.1` · `lifecycle-viewmodel-compose 2.9.1` ·
`navigation-compose 2.9.0` · `room 2.7.2` (runtime, ktx, compiler via KSP) ·
`security-crypto 1.1.0` · `datastore-preferences 1.1.7` · `okhttp 4.12.0` ·
`kotlinx-coroutines-android 1.10.2` · `kotlinx-serialization-json 1.8.1`

> Versi di atas sengaja dipilih yang masih mendukung compileSdk 35 / AGP 8.13.2. Versi
> AndroidX terbaru (Compose 2026.12, core 1.19, activity 1.13, okhttp 5.x) menuntut
> compileSdk 37 / AGP 9.1 dan ditolak build.

**Python (dalam APK, hasil `pip install` Chaquopy — persis seperti `requirements-chaquopy.txt`):**
nettacker 0.4.1 · aiohttp 3.10.10 · aiohappyeyeballs 2.7.1 · aiosignal 1.4.0 ·
attrs 26.1.0 · bcrypt 3.1.7 · blinker 1.9.0 · certifi 2026.11.20 · cffi 1.17.1 ·
chaquopy-libffi 3.3 · chaquopy-libyaml 0.2.5 · charset-normalizer 3.5.3 · click 8.5.1 ·
cryptography 42.0.8 · dill 0.4.1 · dnspython 2.9.2 · dsinternals 1.2.5 · Flask 3.1.3 ·
frozenlist 1.8.0 · future 1.0.0 · idna 3.22 · impacket 0.11.0 · itsdangerous 2.2.0 ·
Jinja2 3.1.6 · ldap3 2.9.1 · ldapdomaindump 0.10.0 · MarkupSafe 3.0.3 · multidict 6.9.1 ·
multiprocess 0.70.19 · netaddr 0.9.0 · paramiko 3.5.1 · propcache 0.5.4 · py3dns 4.0.2 ·
pyasn1 0.6.5 · pycparser 3.12 · pycryptodomex 3.21.0 · PyMySQL 1.2.4 · PyNaCl 1.5.0 ·
pyOpenSSL 24.3.0 · PySocks 1.7.1 · PyYAML 6.0.3 · requests 2.34.2 · six 1.17.0 ·
**SQLAlchemy 2.0.36** · texttable 1.7.8 · typing_extensions 4.16.0 · urllib3 2.8.1 ·
Werkzeug 3.1.9 · yarl 1.25.1 · zipp 3.23.1

> Total 50 paket. Tidak ada `asyncio`, `argparse`, `apsw`, `uvloop`, `ipaddr` —
> lihat bagian 2.2 poin (b)/(d). `asyncio` dan `argparse` memakai stdlib Python 3.11.

---

## 4. Arsitektur singkat

```
app/src/main/
├── assets/nettacker_manual.txt          # manual dari output asli Nettacker
├── python/
│   ├── nettacker_bridge.py              # configure / scan / read_report / list_modules / cancel
│   └── uvloop.py                        # shim (Android tidak punya uvloop)
└── java/com/nettacker/android/
    ├── MainActivity.kt                  # single Activity, Splash → Scaffold 4 tab
    ├── engine/PythonEngine.kt           # panggil bridge via Chaquopy (Dispatchers.IO)
    ├── engine/CommandValidator.kt       # validasi perintah (Kotlin, wajib)
    ├── net/AiClient.kt, AiPrompts.kt    # OkHttp → OpenAI-compatible /chat/completions
    ├── data/                            # Room (ScanRecord, CommandRecord), SettingsStore (EncryptedSharedPreferences)
    ├── ui/AppViewModel.kt               # state, coroutine scan & AI
    ├── ui/components/Terminal.kt        # kartu perintah + log terminal
    ├── ui/screens/                      # MatrixSplashScreen, AiTab, ManualTab, HistoryTab, SettingsTab
    └── ui/theme/                        # Material 3 dark + warna matrix
```

### Validasi perintah (Kotlin, berlaku untuk AI, hasil edit, dan terminal manual)

- split argumen; tolak karakter shell `` ; & | > < ` $ ( ) `` dan newline
- kata pertama harus `nettacker`
- allowlist flag: `-i -l -m -x -g -s -r -t -M -T -w -u -p --profile --method-args --retries -v`
- `--ping-before-scan` tidak didukung: dibuang dari allowlist; pada perintah buatan AI opsi ini dihapus otomatis dan dicatat di log
- `-t` dan `-M` dipaksa maks 10
- `-o` dibuang; aplikasi menambah `-o <path>.json` sendiri
- `-m` / `-x` divalidasi ke 134 modul asli; pola wildcard (tanda bintang) ditolak, hanya nama modul eksplisit dipisah koma
- modul raw socket (`icmp_scan`) tidak ditawarkan di UI dan ditolak validator

### Mode thread

`scan_target_group()` dipanggil di `threading.Thread` (bukan `multiprocessing`, karena Android
tidak punya `sem_open`). `-t`/`-M` maks 10.

---

## 5. Fitur layar

- **Splash Matrix** — hujan karakter katakana/angka/simbol di Canvas Compose (bukan gambar/video),
  "NETTACKER" diketik per huruf, loading bar, 2–4 detik, tap untuk lewati, versi statis bila
  animasi sistem dikurangi.
- **AI** — tulis bahasa alami → AI membalas JSON `{command, explanation, target}`; perintah
  tampil di kartu terminal (hijau monospace, bisa diedit), tombol **Jalankan** / **Salin**;
  log real-time + **Stop**; hasil JSON (maks 8000 char) dijelaskan AI dalam Bahasa Indonesia;
  follow-up dalam chat yang sama (riwayat 10 pesan terakhir).
- **Manual** — form target + tombol **Scan** & kartu terminal (**Jalankan/Salin/Stop**) di atas
  daftar modul; saat Scan/Jalankan ditekan, daftar modul disembunyikan otomatis (bisa ditampilkan
  lagi lewat "Tampilkan modul"); checkbox 134 modul; terminal bebas dengan validasi yang sama;
  riwayat perintah bisa dipanggil ulang.
- **Simpan log .txt** — setiap kartu log (Manual & AI) punya tombol **Simpan .txt**: log ditulis ke
  `<externalFilesDir>/logs/nettacker_log_<waktu>.txt` (berisi waktu, versi app/Android/Nettacker,
  perintah, status, ringkasan, error, dan seluruh baris log) lalu share sheet terbuka untuk
  mengirim file ke developer. Memakai `FileProvider`, tanpa izin storage tambahan.
- **Riwayat** — daftar scan (waktu, target, perintah, jumlah temuan), detail + penjelasan AI,
  hapus satu / semua.
- **Pengaturan** — BYOK: preset NVIDIA NIM / OpenRouter / Cloudflare / Groq / Kustom, Base URL
  bebas edit, API Key tersembunyi + toggle, **Fetch Model** (`GET {Base URL}/models`, dropdown
  searchable), **Tes Koneksi**, model manual, threads 1–10, timeout, bahasa penjelasan,
  hapus semua data, Tentang (versi Nettacker 0.4.1, versi app 1.0.0, Apache 2.0, link repo).
  API key disimpan di `EncryptedSharedPreferences` (Android Keystore), tidak di-log.
  Error dibedakan: 401 key salah, 404 URL/model, 429 kuota, timeout, offline.

---

## 6. Modul yang didukung

**134 modul** dari paket `nettacker 0.4.1` (lihat `app/src/main/assets/nettacker_manual.txt`
bagian `== MODUL ==` untuk daftar lengkap + deskripsi satu baris). Ringkasan jenis (nama
modul eksplisit, tanpa pola wildcard):

- berakhiran `_vuln` (89) — deteksi kerentanan web/CVE (mis. `clickjacking_vuln`,
  `apache_cve_2021_41773_vuln`, `citrix_cve_2023_4966_vuln`, `log4j_cve_2021_44228_vuln`, …)
- berakhiran `_scan` (36) — information gathering (mis. `port_scan`, `admin_scan`,
  `web_technologies_scan`, …)
- berakhiran `_brute` (9) — brute force login (`ftp_brute`, `ftps_brute`, `pop3_brute`,
  `pop3s_brute`, `smb_brute`, `smtp_brute`, `smtps_brute`, `ssh_brute`, `telnet_brute`)

Modul **tidak** ditawarkan: `icmp_scan` (raw socket, butuh izin/root).

---

## 7. Batasan yang diketahui

1. **Hanya arm64-v8a** — tidak jalan di x86_64 emulator atau armv7.
2. **apsw / uvloop / ipaddr tidak diinstal** (dengan `--no-deps` pip tidak perlu memenuhinya):
   apsw tidak tersedia di Android (Nettacker fallback ke SQLAlchemy), uvloop diganti shim
   `uvloop.py`, ipaddr tidak dipakai Nettacker. Backport PyPI `asyncio 3.4.3` / `argparse 1.4.0`
   juga tidak diinstal karena menimpa stdlib dan menyebabkan SyntaxError.
3. **pyOpenSSL 24.3.0 + cryptography 42.0.8** (bukan 23.x) — Nettacker hanya memakai
   `crypto.load_certificate(FILETYPE_PEM, cert)`; API itu ada di 24.x.
4. **paramiko 3.5.1 dengan bcrypt 3.1.7** — hanya `bcrypt.kdf` yang dipakai; parameter sama.
5. **impacket 0.11.0** dibangun dari sdist (pure-python), bukan wheel resmi.
6. **multiprocessing tidak dipakai** — scan berjalan di thread; `-t`/`-M` maks 10.
7. `buildPython` di `app/build.gradle.kts` dideteksi otomatis (env `BUILD_PYTHON` → `.venv/bin/python`
   di root proyek → `app/.venv/bin/python` → `venv/bin/python` → `python3.11` di PATH); wheel lokal
   di `tools/wheels/` dirujuk relatif lewat `localWheel(...)`. Tidak ada path absolut.
8. `local.properties` (sdk.dir) dan `nettacker-src/` tidak di-commit.
9. APK debug belum di-minify; ukuran ±60,6 MB karena berisi Python 3.11 + seluruh dependency.
10. **Database SQLite**: `Nettacker` membaca setting DB lewat `Config.db.as_dict()` (classmethod →
    atribut *class* `DbConfig`), jadi bridge mengeset `DbConfig.name`/`DbConfig.engine` **dan**
    `Config.db.*`, lalu `os.chdir()` ke `files/nettacker_home` sebelum `import nettacker.config`
    (di Android `cwd` = `/` yang tidak bisa ditulis). DB berada di
    `<filesDir>/nettacker_home/.nettacker/data/nettacker.db`. Tanpa ini SQLAlchemy memakai path
    default `CWD/.nettacker/...` dan gagal dengan `sqlite3.OperationalError: unable to open database
    file`.
11. Tidak ada emulator di workspace ini; verifikasi yang ada: `./gradlew clean assembleDebug` sukses,
    isi APK diperiksa, jalur Nettacker desktop + bridge terbukti (bagian 1 & 2.3), dan build sudah
    diuji di perangkat Android (arm64-v8a).

---

## 8. Lisensi & atribusi

- OWASP Nettacker — Apache License 2.0, https://github.com/OWASP/Nettacker
- Aplikasi ini bukan bagian resmi OWASP; "Nettacker Android" hanya pembungkus untuk Android.
- Kode aplikasi ini dilisensikan di bawah Apache License 2.0 — lihat file [`LICENSE`](LICENSE) dan [`NOTICE`](NOTICE).
