# RumpinZx

Aplikasi streaming musik Android (Kotlin + Jetpack Compose), tema hitam & hijau neon.

- Katalog audio: **Jamendo** API (musik berlisensi Creative Commons, streaming resmi)
- Lirik: **LRCLIB** (tanpa API key, hasil bisa kosong untuk lagu tertentu)
- Backend: **Firebase** Auth (email + Google) dan Firestore (favorit, playlist, riwayat)
- Pemutar: **Media3** `MediaSessionService` (foreground service, notifikasi kontrol, lock screen, background)

## Setup (sekali saja)

1. **Firebase**: buat proyek di console.firebase.google.com, tambah app Android dengan package
   `com.rumpinzx.app`, tambahkan SHA-1 debug (`./gradlew signingReport`), lalu unduh
   `google-services.json` ke folder `app/`.
2. Aktifkan **Authentication**: provider *Email/Password* dan *Google*. Salin **Web client ID**
   dari provider Google.
3. Aktifkan **Firestore Database**, lalu tempel isi `firestore.rules` di tab Rules.
4. **Jamendo**: daftar gratis di https://devportal.jamendo.com dan buat aplikasi untuk mendapat `client_id`.
5. Buat `local.properties` di root proyek (bersama `sdk.dir`):

```
JAMENDO_CLIENT_ID=isi_client_id_jamendo
WEB_CLIENT_ID=isi_web_client_id_firebase
```

## Build APK

```
./gradlew assembleDebug      # hasil: app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # saat ini ditandatangani dengan kunci debug
```

Atau buka folder ini di Android Studio lalu Build > Build APK(s). Butuh JDK 17 dan Android SDK 35.

## Catatan

- Kategori memakai tag genre Jamendo: TikTok = dance/electronic, DJ = house/club,
  Barat = rock/hip-hop, Indonesia = pencarian "indonesia". Jamendo tidak punya kategori
  "TikTok" resmi, jadi isinya musik dance yang cocok untuk tren tersebut.
- Rekomendasi dihitung dari artis di riwayat dan favoritmu.
- Premium berupa daftar tunggu. Pembayaran sungguhan perlu Google Play Billing.
- Kode ini belum pernah dikompilasi di lingkungan pembuatnya. Bila Gradle melaporkan error
  kecil (versi library, import), kirim lognya untuk diperbaiki.
