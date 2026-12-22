# Renanime Stream Android

Aplikasi Android Kotlin + Jetpack Compose (WebView ditampilkan melalui AndroidView) untuk membuka backend Railway Renanime.

- App name: Renanime Stream
- Application ID: `com.renanime.app`
- Backend: `https://renanimestream.up.railway.app`
- Build: GitHub Actions otomatis menghasilkan APK debug.

## Cara build di GitHub (tanpa Android Studio)

1. Ekstrak ZIP ini.
2. Upload seluruh isi folder ke repository GitHub (misalnya `rayynshun-png/rezzcoders`) pada branch `main`.
3. Buka tab **Actions** di repository dan pilih **Build Renanime APK**.
4. Tekan **Run workflow** jika workflow belum berjalan otomatis.
5. Tunggu sampai job hijau/selesai.
6. Buka run tersebut, scroll ke **Artifacts**, lalu unduh **Renanime-Stream-APK**.
7. Ekstrak artifact ZIP; file di dalamnya bernama `app-debug.apk`. Install di Android.

Setiap push ke `main` atau `master` juga menjalankan build otomatis.

## Catatan
- APK ini adalah wrapper Android native dengan UI activity Compose dan konten website dimuat dari backend Railway. Backend tetap harus aktif dan bisa diakses.
- APK debug cocok untuk pengujian/pemasangan langsung. Untuk distribusi Play Store, buat signing key dan workflow release tersendiri.
- Tidak ada file rahasia dari arsip backend yang dimasukkan ke proyek Android.


Launcher icon telah diambil dari `icon-512.png` pada arsip website Renanime yang diberikan, lalu dipasang sebagai ikon aplikasi Android (termasuk adaptive icon).
