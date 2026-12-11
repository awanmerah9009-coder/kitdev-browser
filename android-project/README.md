# KiteDev Browser (Kotlin + Jetpack Compose + Android WebView)

Aplikasi browser Android native dengan:
- URL / Search bar, Back, Forward, Reload, dan Multi-Tab Management
- Panel **DevTools sticky di sebelah kanan** yang bisa di-resize kiri-kanan dan di-close (Console + REPL, Elements DOM tree, Network, Storage)
- Popup **JS Automation** untuk menulis dan menjalankan script JavaScript langsung ke halaman aktif via `evaluateJavascript`

---

## Cara Build APK Tanpa Install Android Studio (Gratis via GitHub)

1. Ekstrak file `kitedev-browser-android.zip`.
2. Buat repository baru di **GitHub** (boleh Public atau Private).
3. Upload **semua isi di dalam folder `KiteDevBrowser`** (termasuk folder `.github`, `app`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`) ke root repository GitHub tersebut.
4. Buka tab **Actions** di repository GitHub Anda → pilih workflow **Build Android APK** (otomatis jalan saat push, atau klik **Run workflow**).
5. Setelah selesai (~2–3 menit), scroll ke bagian **Artifacts** di halaman workflow tersebut dan download **`KiteDevBrowser-Debug-APK`**, lalu install `app-debug.apk` di HP Android Anda.
