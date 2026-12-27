package com.daniel.ege100.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

@Serializable
internal data class MathMediaInfo(val url: String, val sha256: String, val bytes: Long, val entries: Int)

internal sealed interface MathMediaStatus {
    data object Idle : MathMediaStatus
    data class Downloading(val percent: Int) : MathMediaStatus
    data object Ready : MathMediaStatus
    data object Failed : MathMediaStatus
}

internal object MathMediaPack {
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder().readTimeout(45, TimeUnit.SECONDS).build()
    private val _status = MutableStateFlow<MathMediaStatus>(MathMediaStatus.Idle)
    val status = _status.asStateFlow()
    private var archive: ZipFile? = null
    private var archivePath: String? = null

    fun info(context: Context): MathMediaInfo? = try {
        context.assets.open("math_media_pack.json").bufferedReader().use {
            Json.decodeFromString<MathMediaInfo>(it.readText())
        }
    } catch (_: FileNotFoundException) {
        null
    }

    private fun file(context: Context, info: MathMediaInfo) =
        File(context.filesDir, "math-media-${info.sha256.take(16)}.zip")

    fun installed(context: Context, info: MathMediaInfo): Boolean = file(context, info).length() == info.bytes

    fun fetch(context: Context, info: MathMediaInfo) {
        val app = context.applicationContext
        val current = _status.value
        if (current is MathMediaStatus.Downloading || installed(app, info)) return
        if (!_status.compareAndSet(current, MathMediaStatus.Downloading(0))) return
        worker.launch {
            val target = file(app, info)
            val temporary = File(app.filesDir, "${target.name}.part")
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                val request = Request.Builder().url(info.url).build()
                client.newCall(request).execute().use { response ->
                    val body = response.body
                    check(response.isSuccessful && body != null) { "Download failed (${response.code})" }
                    body.byteStream().use { input ->
                        temporary.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val size = input.read(buffer)
                                if (size < 0) break
                                bytes += size
                                check(bytes <= info.bytes) { "Unexpected media pack length" }
                                digest.update(buffer, 0, size)
                                output.write(buffer, 0, size)
                                _status.value = MathMediaStatus.Downloading((bytes * 100 / info.bytes).toInt())
                            }
                        }
                    }
                }
                check(bytes == info.bytes && digest.digest().joinToString("") { "%02x".format(it) } == info.sha256) {
                    "Unexpected media pack checksum"
                }
                ZipFile(temporary).use { check(it.size() == info.entries) { "Unexpected media pack entries" } }
                check(temporary.renameTo(target)) { "Could not install media pack" }
                _status.value = MathMediaStatus.Ready
            } catch (error: Exception) {
                android.util.Log.w("MathMediaPack", "Download could not be completed", error)
                _status.value = MathMediaStatus.Failed
            } finally {
                temporary.delete()
            }
        }
    }

    @Synchronized
    private fun mediaArchive(context: Context): ZipFile? {
        val info = info(context) ?: return null
        val file = file(context, info)
        if (!installed(context, info)) return null
        if (archivePath != file.path) {
            archive = try {
                ZipFile(file)
            } catch (_: IOException) {
                return null
            }
            archivePath = file.path
        }
        return archive
    }

    fun open(context: Context, path: String): InputStream {
        try {
            return context.assets.open(path)
        } catch (missing: FileNotFoundException) {
            val zip = mediaArchive(context) ?: throw missing
            val entry = zip.getEntry(path)?.takeUnless { it.isDirectory } ?: throw missing
            return zip.getInputStream(entry)
        }
    }
}
