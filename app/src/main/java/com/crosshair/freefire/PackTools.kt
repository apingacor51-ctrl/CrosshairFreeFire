package com.crosshair.freefire

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

/**
 * Resource pack Minecraft Bedrock milik pengguna.
 *
 * RUMPIN TIDAK menulis ke folder game dan tidak mengubah data game. Satu-satunya jalur penerapan:
 * file .mcpack dibagikan ke Minecraft lewat FileProvider + intent ACTION_VIEW (jalur impor resmi game).
 * Setelah itu pengguna sendiri mengaktifkannya di Pengaturan > Sumber Daya Global.
 */
object PackTools {
    private const val MAX_BYTES = 300L * 1024 * 1024
    private const val MAX_ENTRIES = 60000
    const val FILE_NAME = "user_pack.mcpack"

    class ImportResult(val info: PackInfo?, val accepted: Boolean, val error: String?)

    private fun dir(ctx: Context) = File(ctx.filesDir, "packs").apply { mkdirs() }
    fun packFile(ctx: Context) = File(dir(ctx), FILE_NAME)

    suspend fun import(ctx: Context, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val tmp = File(dir(app), "incoming.tmp")
        try {
            var total = 0L
            val input = app.contentResolver.openInputStream(uri)
                ?: return@withContext ImportResult(null, false, "File tidak bisa dibuka.")
            input.use { ins ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) {
                            return@withContext ImportResult(null, false, "Ukuran file melebihi 300 MB, ditolak untuk menjaga memori dan penyimpanan.")
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
            val info = inspect(tmp)
            if (!info.valid) {
                return@withContext ImportResult(info, false, null)
            }
            val dest = packFile(app)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
            }
            ImportResult(info, true, null)
        } catch (e: Exception) {
            ImportResult(null, false, "Gagal membaca file: ${e.message ?: "format tidak dikenal"}")
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun delete(ctx: Context) {
        val f = packFile(ctx)
        if (f.exists()) f.delete()
    }

    /** Memeriksa isi zip tanpa mengekstrak: manifest, jenis modul, dan resolusi tekstur blok. */
    fun inspect(file: File): PackInfo {
        val errors = mutableListOf<String>()
        val notes = mutableListOf<String>()
        var name = ""
        var version = ""
        var texCount = 0
        val res = ArrayList<Int>()
        try {
            ZipFile(file).use { zf ->
                val entries = zf.entries().toList()
                if (entries.size > MAX_ENTRIES) {
                    errors += "Pack berisi terlalu banyak file (${entries.size})."
                    return@use
                }
                val manifest = entries.firstOrNull { it.name == "manifest.json" }
                if (manifest == null) {
                    if (entries.any { it.name.endsWith("/manifest.json") }) {
                        errors += "manifest.json tidak berada di root zip (kemungkinan ada folder pembungkus). Zip ulang isi foldernya, bukan foldernya."
                    } else if (entries.any { it.name.endsWith(".mcpack") || it.name.endsWith(".zip") }) {
                        errors += "Ini tampak seperti .mcaddon/paket gabungan. Buka langsung dengan Minecraft, atau impor tiap resource pack-nya."
                    } else {
                        errors += "manifest.json tidak ditemukan. Ini bukan resource pack Minecraft Bedrock."
                    }
                    return@use
                }
                if (manifest.size > 512 * 1024) {
                    errors += "manifest.json tidak wajar (terlalu besar)."
                    return@use
                }
                val text = zf.getInputStream(manifest).use { it.readBytes().toString(Charsets.UTF_8) }
                    .removePrefix("﻿")
                val o = try { JSONObject(text) } catch (e: Exception) {
                    errors += "manifest.json tidak bisa dibaca (format JSON tidak valid)."
                    return@use
                }
                val header = o.optJSONObject("header")
                if (header == null) {
                    errors += "manifest.json tanpa bagian header."
                } else {
                    name = header.optString("name")
                    if (header.optString("uuid").isBlank()) errors += "manifest.json tanpa uuid."
                    val v = header.optJSONArray("version")
                    if (v != null) version = (0 until v.length()).joinToString(".") { v.optString(it) }
                }
                val mods = o.optJSONArray("modules")
                var isResources = false
                var other = false
                if (mods != null) {
                    for (i in 0 until mods.length()) {
                        val t = mods.optJSONObject(i)?.optString("type") ?: ""
                        if (t == "resources") isResources = true else if (t.isNotBlank()) other = true
                    }
                }
                if (!isResources) errors += "Modul bertipe \"resources\" tidak ada, jadi ini bukan resource pack."
                if (other) errors += "Pack berisi modul selain resource (mis. behavior/script). Hanya resource pack yang didukung."

                val pngs = entries.filter {
                    !it.isDirectory && it.name.startsWith("textures/") && it.name.endsWith(".png", ignoreCase = true)
                }
                texCount = pngs.size
                if (texCount == 0) notes += "Tidak ada tekstur PNG di folder textures/. Pack mungkin hanya mengubah suara/teks."
                val blocks = pngs.filter { it.name.contains("/blocks/") || it.name.contains("/block/") }
                val sample = (if (blocks.isNotEmpty()) blocks else pngs).let { l ->
                    if (l.size <= 48) l else l.filterIndexed { idx, _ -> idx % (l.size / 48 + 1) == 0 }
                }
                for (e in sample) {
                    val w = pngWidth(zf, e)
                    if (w > 0) res += w
                }
            }
        } catch (e: Exception) {
            errors += "File bukan arsip zip/.mcpack yang valid."
        }
        res.sort()
        val max = res.lastOrNull() ?: 0
        val med = if (res.isEmpty()) 0 else res[res.size / 2]
        if (errors.isEmpty() && max == 0 && texCount > 0) notes += "Resolusi tekstur tidak bisa dipastikan."
        return PackInfo(name.ifBlank { file.name }, version, texCount, max, med, file.length(), errors, notes)
    }

    private fun pngWidth(zf: ZipFile, e: java.util.zip.ZipEntry): Int {
        return try {
            zf.getInputStream(e).use { s ->
                val b = ByteArray(24)
                var n = 0
                while (n < 24) {
                    val r = s.read(b, n, 24 - n)
                    if (r < 0) break
                    n += r
                }
                if (n < 24 || b[1].toInt() != 'P'.code || b[2].toInt() != 'N'.code || b[3].toInt() != 'G'.code) return 0
                ((b[16].toInt() and 0xFF) shl 24) or ((b[17].toInt() and 0xFF) shl 16) or
                    ((b[18].toInt() and 0xFF) shl 8) or (b[19].toInt() and 0xFF)
            }
        } catch (ex: Exception) { 0 }
    }

    /** Mengirim pack ke Minecraft lewat jalur impor resmi. Mengembalikan pesan error, atau null jika intent terkirim. */
    fun sendToMinecraft(ctx: Context): String? {
        val f = packFile(ctx)
        if (!f.exists()) return "File pack tidak ditemukan. Impor ulang pack-nya."
        val uri = try {
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.packs", f)
        } catch (e: Exception) {
            return "Tidak bisa menyiapkan file untuk dibagikan."
        }
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/octet-stream")
            setPackage(MC_PKG)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(i)
            null
        } catch (e: ActivityNotFoundException) {
            "Minecraft di HP ini tidak menerima impor file lewat RUMPIN. Buka file .mcpack dari aplikasi File dan pilih Minecraft."
        } catch (e: Exception) {
            "Gagal membuka Minecraft: ${e.message ?: "tidak diketahui"}"
        }
    }

    fun openMinecraft(ctx: Context): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(MC_PKG) ?: return false
        return try { ctx.startActivity(i); true } catch (e: Exception) { false }
    }
}
