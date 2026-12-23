# Renanime Stream Android

Aplikasi Android Kotlin + Jetpack Compose (WebView ditampilkan melalui AndroidView) untuk membuka backend Railway Renanime.

- App name: Renanime Stream
- Application ID: `com.renanime.app`
- Backend: `https://renanimestream.up.railway.app`
- Build: GitHub Actions otomatis menghasilkan `renanime.apk`.

## Cara build di GitHub (tanpa Android Studio)

1. Ekstrak ZIP ini.
2. Upload seluruh isi folder ke repository GitHub (misalnya `rayynshun-png/rezzcoders`) pada branch `main`.
3. Buka tab **Actions** di repository dan pilih **Build Renanime APK**.
4. Tekan **Run workflow** jika workflow belum berjalan otomatis.
5. Tunggu sampai job hijau/selesai.
6. Buka run tersebut, scroll ke **Artifacts**, lalu unduh **Renanime-Stream-APK**.
7. Ekstrak artifact ZIP; file di dalamnya bernama `renanime.apk`. Install di Android.

Setiap push ke `main` atau `master` juga menjalankan build otomatis.

## Catatan
- APK ini adalah wrapper Android native dengan UI activity Compose dan konten website dimuat dari backend Railway. Backend tetap harus aktif dan bisa diakses.
- APK release, ditandatangani `app/renanime.keystore`. Untuk Play Store, buat signing key rahasia tersendiri.

## Login Google (wajib sekali saja)
Di Google Cloud Console, pada project yang sama dengan Web Client ID di `google-client-id.txt`:
**APIs & Services > Credentials > Create credentials > OAuth client ID > Android**
- Package name: `com.renanime.app`
- SHA-1: `A3:37:1D:1A:FC:F3:D5:57:9D:02:FB:C6:25:EA:EF:D0:9D:AC:BB:9A`
- Tidak ada file rahasia dari arsip backend yang dimasukkan ke proyek Android.


Ikon aplikasi: logo kucing "R" dari `icon-512.png` website Renanime (termasuk adaptive icon).
