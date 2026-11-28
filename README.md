# RUMPIN (by ApinBackEra)

Aplikasi Android native (Kotlin + Jetpack Compose) yang menampilkan crosshair tambahan sebagai overlay layar.
Aplikasi hanya menggambar sebuah View di atas layar lewat `WindowManager` (`TYPE_APPLICATION_OVERLAY`).
Tidak ada Accessibility Service, tidak membaca/memodifikasi proses atau memori game, tidak ada injeksi.

## Fitur
- **Macro (auto clicker satu titik)**: ON/OFF, kecepatan level 1-10 atau interval kustom (ms), durasi klik, jeda antar klik, jumlah pengulangan, titik klik bisa diseret, panel mengambang (Pause/Resume, Stop, Berhenti Darurat), cek kompatibilitas perangkat. Memakai Accessibility Service hanya untuk mengetuk titik yang dipilih pengguna; pengguna mengaktifkannya sendiri.
- **Gaming Assistant (Jendela Melayang)**: panel gaming bergaya dashboard (tema gelap, aksen neon merah/biru/ungu, transparan + blur, sudut membulat, ikon digambar sendiri; desain original).
  - **Ikon mini** di tepi layar menampilkan status Crosshair & Macro. Ketuk atau **geser ke dalam** untuk membuka dashboard, **geser ke luar** untuk menyembunyikan (tinggal garis tipis; ketuk/geser lagi untuk memunculkan). Bisa diseret ke mana saja dan menempel ke tepi.
  - **Dashboard**: Crosshair ON/OFF, Macro ON/OFF (tahan untuk stop), Macro Speed, Crosshair Size, Crosshair Position (tombol arah, tahan untuk geser cepat), Lock/Unlock panel, Minimize, Close. Bagian "Lanjutan": bentuk, warna, ketebalan, transparansi, atur posisi di layar, stop crosshair.
  - Animasi buka/tutup halus, mengikuti rotasi layar, hanya seukuran isinya (area layar lain tetap menerima sentuhan game), tidak mengambil fokus. Macro otomatis dijeda jika titik klik tertutup panel.
  - Tombol **Close** menutup panel; munculkan lagi lewat aksi "Panel" di notifikasi atau switch di Beranda.
- **Graphics Engine (tab Grafis)**: halaman pengaturan grafis & tekstur Minecraft (Bedrock) bertema gelap neon biru/merah/ungu.
  - **Sebelum/Sesudah**: slider geser untuk membandingkan Default Graphics dengan preset terpilih, plus perbandingan tekstur (16x vs 32x/64x/128x). Gambar adalah **Preview Visual** (adegan voxel original buatan RUMPIN, di `res/drawable-nodpi/gfx_*`), bukan tangkapan layar game dan bukan bukti perubahan di game. Ganti dengan screenshot sendiri dengan menimpa file bernama sama.
  - **8 preset**: Default, Smooth, HD Texture, Realistic Texture, Enhanced Colors, Improved Lighting, Low Graphics, Performance; masing-masing punya gambar, deskripsi, tombol Apply & Reset.
  - **Tab Tekstur** dan **Tab Mode Ringan** (rekomendasi preset sesuai kelas perangkat, Mode Hemat RUMPIN, panduan performa).
  - **Deteksi perangkat**: RAM, versi Android, GPU & OpenGL ES (konteks EGL sesaat), Vulkan, format tekstur (ETC2/ASTC/S3TC), ukuran tekstur maks. Jika tidak mendukung: "Tekstur belum tersedia di HP kamu." + alasan + preset alternatif.
  - **Cara menerapkan (hanya jalur resmi)**: preset berbasis tekstur memakai **resource pack milikmu** (.mcpack/.zip): RUMPIN memeriksa manifest & resolusi lalu membukanya ke Minecraft lewat intent impor resmi. Preset pengaturan video menampilkan panduan nilai yang diatur manual di dalam game. RUMPIN **tidak** menulis ke folder game, tidak memodifikasi file/data game, dan tidak menyertakan tekstur game. Status hanya "Preview", "Dikirim", "Panduan ditampilkan", atau "Ditandai aktif oleh kamu" (RUMPIN tidak bisa memverifikasi isi game).
- **Menu Pilih Game**: daftar game terpasang (Free Fire, FF MAX, MLBB, Roblox, PUBG, COD, Minecraft, Genshin terdeteksi otomatis), tombol **Tambah Game** untuk app lain, tahan kartu untuk menghapus
- **Profil crosshair per game**: bentuk, warna, ukuran, posisi disimpan terpisah untuk tiap game
- Tombol **MAIN + CROSSHAIR**: membuka game dan mengaktifkan overlay sekaligus
- 12 bentuk crosshair, 10 warna preset + hue slider
- Ukuran, ketebalan, transparansi, outline gelap
- Posisi: slider X/Y, tombol panah, atau **seret langsung di layar** (Mode Atur Posisi) + **cubit 2 jari** untuk ukuran
- Preview langsung (pengaturan otomatis ter-update di overlay secara real-time)
- START / STOP CROSSHAIR, pengaturan tersimpan otomatis
- Foreground Service + notifikasi permanen (tombol "Atur Posisi" dan "Stop")

## Izin yang dipakai (hanya yang perlu)
| Izin | Kegunaan |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Tampil di atas aplikasi lain (wajib) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Layanan overlay tetap hidup saat game dibuka (Android 14+) |
| `POST_NOTIFICATIONS` | Notifikasi layanan (Android 13+) |

## Cara membuat APK
### A. Android Studio (disarankan)
1. Install Android Studio (Koala atau lebih baru).
2. `File > Open` → pilih folder `CrosshairFreeFire`. Tunggu Gradle sync (butuh internet, JDK 17 bawaan Studio).
3. `Build > Build APK(s)`. Hasil: `app/build/outputs/apk/debug/app-debug.apk`.

### B. Tanpa Android Studio (GitHub Actions)
1. Upload project ini ke repository GitHub baru.
2. Buka tab **Actions → Build APK → Run workflow**.
3. Setelah selesai, unduh artifact `CrosshairFreeFire-debug-apk`.

## Instalasi & mengaktifkan izin
1. Salin APK ke HP, buka, izinkan "Install dari sumber ini" jika diminta, lalu install.
2. Buka aplikasi → di kartu **Status Izin Android**, tekan **Aktifkan** pada "Tampil di atas aplikasi lain" → nyalakan toggle untuk RUMPIN → kembali.
3. Izinkan notifikasi (Android 13+).
4. (Opsional, disarankan) Tekan **Buka** pada "Pengecualian hemat baterai" lalu pilih "Tanpa batasan".
   Di Xiaomi/Oppo/Vivo/Realme: aktifkan juga **Autostart / Jalankan di latar belakang** dan kunci aplikasi di Recent Apps.
5. Atur bentuk & warna, tekan **START CROSSHAIR**, lalu buka Free Fire.
6. Atur posisi: tekan **Atur Posisi** (di app atau di notifikasi), seret crosshair ke tempat yang diinginkan, cubit untuk ukuran, lalu tekan lagi untuk mengunci.
7. Berhenti: tombol **STOP CROSSHAIR** atau **Stop** di notifikasi.

## Catatan
- Beberapa HP (mis. Android 12+ dengan mode game tertentu) dapat menyembunyikan overlay; matikan "Game Mode" yang memblokir jendela mengambang jika terjadi.
- Gunakan sesuai aturan fair play game. Aplikasi ini hanya overlay visual.

## Panduan izin Macro
1. Tab **Macro** > Cek Perangkat > "Buka pengaturan Aksesibilitas" > RUMPIN > aktifkan.
2. Android 13+: jika tombol abu-abu, Info Aplikasi RUMPIN > ⋮ > "Izinkan setelan terbatas".
3. Semua baris Cek Perangkat harus ✔, lalu nyalakan Macro dan atur titik klik.
