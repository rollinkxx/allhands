# OpenHands Mobile

Klien OpenHands Cloud native Android berbasis Kotlin dan Jetpack Compose. Aplikasi tidak menggunakan WebView dan menargetkan Android 10 (API 29) ke atas.

## Fitur yang sudah diimplementasikan

- Onboarding memakai API key milik pengguna sendiri, disamarkan di layar, divalidasi ke host resmi `app.all-hands.dev`, lalu dienkripsi AES-GCM dengan kunci non-exportable Android Keystore. File backup Android dinonaktifkan.
- Daftar dan pencarian percakapan Cloud, pembuatan percakapan dengan instruksi dan input repository/branch manual, serta polling status start task.
- Chat pesan teks, pencarian aktivitas/event berkala, dan pembaruan status sandbox.
- Pemilih berkas Android Storage Access Framework dan upload multipart ke route Agent Server resmi OpenHands. Upload memakai `session_api_key` yang khusus untuk conversation, header `X-Session-API-Key`, HTTPS dan host runtime yang divalidasi, nama/path aman, dan batas 25 MiB.
- Sign out menghapus API key lokal dan kunci Keystore.
- Release mengaktifkan R8 minification dan resource shrinking.

## Batasan yang diketahui

- Dokumentasi OpenHands berbeda dalam header Cloud API key: beberapa halaman menunjukkan `Authorization: Bearer`, OpenAPI memakai `X-Access-Token`, dan cookbook resmi memakai `X-Session-API-Key`. Aplikasi mencoba hanya bentuk yang didokumentasikan terhadap endpoint search pada host resmi, lalu menyimpan pilihan header yang berhasil bersama key terenkripsi.
- Belum ada daftar repository/branch dari API yang diverifikasi; nilai dapat dimasukkan manual.
- Pengaturan akun Cloud, login provider, integrasi, dan preferensi sinkron tidak tersedia melalui kontrak API yang diaudit dan belum diimplementasikan.
- Aktivitas menggunakan polling Cloud Events, bukan WebSocket live. Pembacaan file teks tersedia di klien API tetapi belum mempunyai layar browser workspace.
- Implementasi mencakup rute API Cloud dan Agent Server terdokumentasi, tetapi belum menguji integrasi end-to-end dengan akun Cloud nyata. Lihat [matriks API/paritas](docs/openhands-feature-api-matrix.md).

## Persyaratan

- Android 10 atau lebih baru.
- JDK 21 untuk build lokal yang menggunakan Android Gradle Plugin terpin.
- Android SDK Platform 36 dan build-tools yang sesuai.

## Build dan test lokal

```bash
./gradlew testDebugUnitTest testReleaseUnitTest lintDebug lintRelease assembleDebug assembleRelease
```

Untuk instrumented test pada emulator:

```bash
./gradlew connectedReleaseAndroidTest
```

Test release menjalankan aplikasi yang sudah di-minify R8. GitHub Actions menjalankan unit tests/lint/build dan test emulator pada API 29 serta API 36.

## Signed APK

Workflow manual **Signed APK release** membaca signing material hanya dari repository Actions secrets bernama `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, dan `ANDROID_KEY_PASSWORD`. Workflow memverifikasi signature lalu mengunggah APK sebagai artifact selama 30 hari. Jangan commit keystore, password signing, atau API key.

Masa berlaku sertifikat signing Android harus finite; “unlimited” tidak tersedia untuk sertifikat X.509. Keystore yang dipakai untuk distribusi harus dicadangkan dengan aman karena identitas signing perlu dipertahankan untuk update aplikasi.

## Build tools

Versi Gradle, Android Gradle Plugin, Kotlin, Compose, OkHttp, DataStore, dan dependency lainnya dipin di `gradle/libs.versions.toml`.
