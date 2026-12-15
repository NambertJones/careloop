package com.careloop.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

class ModelFile(val name: String, val url: String, val size: Long, val sha256: String? = null)

enum class ModelPack(val dir: String, val title: String, val detail: String, val files: List<ModelFile>) {
    ENGLISH("en", "English speech", "Whisper tiny, 104 MB", asr("whisper-tiny", 12_926_470, "d71c2315088f23b10b9eba8eaa3e7b542475aad969be93d9e248759ed2677605", 89_846_458, "4f35a102081f83cb7b5d2c3f499fff8a04965b06ccf798c34cba6fb9a122701a")),
    TAMIL("ta", "Tamil speech", "Whisper small tuned for Tamil, 375 MB", asr("whisper-small-ta", 112_413_411, "c5564b49e9c89d66da59f9a4d4e957be6658c141e766ba72113034123f660b05", 262_200_764, "672e9a3e19b1f150b4e8ba854ed11454b7e6543423ff15e482c0a150c4c2f5e3")),
    HINDI("hi", "Hindi speech", "Whisper small tuned for Hindi, 375 MB", asr("whisper-small-hi", 112_413_411, "37a8f9a573a30b8b0c55e0d5cd577096c666a6208529c4026b6c49a55e0dea7b", 262_200_764, "9f2ab915e2b46236f4cc191fe1fb6519c7a75a5c3d4bfe6bce5e8e920e6fd99a")),
    LLM("llm", "Prescription AI", "Gemma 4 E2B, 2.5 GB", listOf(ModelFile("gemma-4-E2B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm", 2_481_831_936, "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415")));

    /** Also reachable with: adb push <files> /sdcard/Android/data/com.careloop.app/files/models/<dir>/ */
    fun folder(context: Context) = File(context.getExternalFilesDir("models"), dir)
    fun file(context: Context, name: String) = File(folder(context), name)
    fun ready(context: Context) = files.all { file(context, it.name).length() == it.size }
    val bytes get() = files.sumOf { it.size }
}

private fun asr(pack: String, enc: Long, encSha: String, dec: Long, decSha: String): List<ModelFile> {
    val base = "https://huggingface.co/ippocode/indic-asr-onnx/resolve/main/models/$pack"
    return listOf(
        ModelFile("tokens.txt", "$base/tokens.txt", 816_730),
        ModelFile("encoder.int8.onnx", "$base/encoder.int8.onnx", enc, encSha),
        ModelFile("decoder.int8.onnx", "$base/decoder.int8.onnx", dec, decSha),
    )
}

object ModelDownloader {
    /** Resumes a partial file and checks each one before it is used. [progress] is 0 to 1 for the whole pack. */
    suspend fun download(context: Context, pack: ModelPack, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        pack.folder(context).mkdirs()
        var done = 0L
        for (f in pack.files) {
            val target = pack.file(context, f.name)
            if (target.length() != f.size) {
                val part = File(target.path + ".part")
                if (part.length() > f.size) part.delete()
                if (part.length() < f.size) fetch(f, part) { progress((done + it).toFloat() / pack.bytes) }
                if (part.length() != f.size || (f.sha256 != null && sha256(part) != f.sha256)) {
                    part.delete()
                    throw IOException("The download was damaged. Please try again")
                }
                if (!part.renameTo(target)) throw IOException("Could not save ${f.name}")
            }
            done += f.size
            progress(done.toFloat() / pack.bytes)
        }
    }

    private suspend fun fetch(f: ModelFile, part: File, progress: (Long) -> Unit) {
        val con = URI(f.url).toURL().openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000
            con.readTimeout = 30000
            if (part.length() > 0) con.setRequestProperty("Range", "bytes=${part.length()}-")
            val resumed = con.responseCode == 206
            if (con.responseCode !in setOf(200, 206)) throw IOException("The download server said ${con.responseCode}")
            var total = if (resumed) part.length() else 0L
            con.inputStream.use { input ->
                FileOutputStream(part, resumed).use { out ->
                    val buffer = ByteArray(1 shl 17)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        total += n
                        progress(total)
                    }
                }
            }
        } finally {
            con.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s ->
            val buffer = ByteArray(1 shl 17)
            while (true) { val n = s.read(buffer); if (n < 0) break; md.update(buffer, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
