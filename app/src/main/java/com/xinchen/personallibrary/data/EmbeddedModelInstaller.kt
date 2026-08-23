package com.xinchen.personallibrary.data

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EmbeddedModelInstaller(private val context: Context) {
    data class Result(val modelPath: String, val tokenizerPath: String)

    suspend fun ensureInstalled(): Result = withContext(Dispatchers.IO) {
        val directory = File(context.filesDir, "embedding").apply { mkdirs() }
        val model = install("embedding/embeddinggemma.tflite", File(directory, "embeddinggemma.tflite"), MODEL_SHA256)
        val tokenizer = install("embedding/sentencepiece.model", File(directory, "sentencepiece.model"), TOKENIZER_SHA256)
        Result(model.absolutePath, tokenizer.absolutePath)
    }

    private fun install(assetPath: String, destination: File, expectedHash: String): File {
        if (destination.isFile && sha256(destination) == expectedHash) return destination
        val temporary = File(destination.parentFile, "${destination.name}.installing")
        runCatching { temporary.delete() }
        context.assets.open(assetPath).use { input -> temporary.outputStream().buffered().use(input::copyTo) }
        require(sha256(temporary) == expectedHash) { "内置模型校验失败：${destination.name}" }
        if (destination.exists()) require(destination.delete()) { "无法替换旧模型：${destination.name}" }
        require(temporary.renameTo(destination)) { "无法安装内置模型：${destination.name}" }
        return destination
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MODEL_SHA256 = "37115ef7bff76cd37dd86abe503ff511b1032bf85fc624a85c49c84899e92bc5"
        const val TOKENIZER_SHA256 = "d6daa52d93d7aad10e8388bd526c4e501d914b47177398d1d9621f1fe48438c7"
    }
}
