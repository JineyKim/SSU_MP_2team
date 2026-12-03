package com.ssu.mp.justsnapit.data.remote

import com.ssu.mp.justsnapit.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal class ApiException(val code: Int) : IOException("HTTP $code")

internal data class ImageRef(val kind: String, val filename: String) {
    init {
        require(kind == "stickers" || kind == "board_backgrounds")
        require(Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,239}\\.(png|jpg|jpeg|webp)", RegexOption.IGNORE_CASE).matches(filename)) {
            "Unsupported image filename"
        }
    }
    val path: String get() = "/images/$kind/$filename"
}

// Uses Android's built-in HTTP client; no additional Gradle dependency.
internal class ApiClient(
    private val baseUrl: String = BuildConfig.SYNC_BASE_URL,
    private val token: String = BuildConfig.SYNC_API_TOKEN
) {
    val enabled: Boolean get() = token.isNotBlank()
    private val maxImage = 15 * 1024 * 1024
    private val maxJson = 16 * 1024 * 1024

    private fun connection(path: String, method: String): HttpURLConnection {
        check(enabled) { "Missing API token" }
        return (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4000
            readTimeout = 12000
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
    }

    private fun checkResponse(conn: HttpURLConnection) {
        val code = conn.responseCode
        if (code !in 200..299) throw ApiException(code)
    }

    private fun InputStream.readLimited(max: Int): ByteArray = use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > max) throw IOException("Response exceeds size limit")
            output.write(buffer, 0, n)
        }
        output.toByteArray()
    }

    fun getSnapshot(): RemoteSnapshot {
        val conn = connection("/sync", "GET")
        try {
            checkResponse(conn)
            return SnapshotCodec.decode(JSONObject(conn.inputStream.readLimited(maxJson).toString(Charsets.UTF_8)))
        } finally { conn.disconnect() }
    }

    fun putSnapshot(workspace: Workspace, revision: Long): Long {
        val body = SnapshotCodec.encode(workspace, revision).toString().toByteArray(Charsets.UTF_8)
        require(body.size <= maxJson) { "Snapshot too large" }
        val conn = connection("/sync", "PUT")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            checkResponse(conn)
            return JSONObject(conn.inputStream.readLimited(maxJson).toString(Charsets.UTF_8)).getLong("revision")
        } finally { conn.disconnect() }
    }

    fun upload(ref: ImageRef, file: File) {
        require(file.isFile && file.length() in 1L..maxImage.toLong()) { "Missing or oversized local image" }
        val boundary = "Snap${UUID.randomUUID().toString().replace("-", "")}" 
        val mime = when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val prefix = ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${ref.filename}\"\r\n" +
            "Content-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val conn = connection(ref.path, "PUT")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(prefix.size.toLong() + file.length() + suffix.size)
            conn.outputStream.use { out ->
                out.write(prefix)
                file.inputStream().use { it.copyTo(out) }
                out.write(suffix)
            }
            checkResponse(conn)
            conn.inputStream.readLimited(65536)
        } finally { conn.disconnect() }
    }

    fun download(ref: ImageRef, destination: File) {
        val conn = connection(ref.path, "GET")
        var tmp: File? = null
        try {
            conn.setRequestProperty("Accept", "image/*")
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(maxImage)
            check(raw.isNotEmpty()) { "Empty image" }
            val parent = requireNotNull(destination.parentFile)
            check(parent.isDirectory || parent.mkdirs())
            val output = File.createTempFile(".sync-", ".tmp", parent)
            tmp = output
            output.writeBytes(raw)
            Files.move(output.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp?.delete()
            conn.disconnect()
        }
    }
}
