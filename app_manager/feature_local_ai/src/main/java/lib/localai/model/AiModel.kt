package lib.localai.model

import java.io.File
import java.security.MessageDigest

/**
 * The language models offered (Qwen2.5 by Alibaba Cloud, converted by Google's litert-community;
 * Apache-2.0). Downloads need no account, and are checked against [size] and [sha256].
 *
 * [maxTokens]: how much fits into the model, the text and the answer together. [memoryGb]: the
 * memory a device should have.
 */
enum class AiModel(
    private val repository: String,
    private val commit: String,
    val fileName: String,
    val size: Long,
    val sha256: String,
    val maxTokens: Int,
    val memoryGb: Int
) {
    LIGHT(
        repository = "Qwen2.5-0.5B-Instruct",
        commit = "49bfd323c25c9dae2118906e1f3ffd16e0729b13",
        fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        size = 546_660_344,
        sha256 = "e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2",
        maxTokens = 1280,
        memoryGb = 4
    ),
    STANDARD(
        repository = "Qwen2.5-1.5B-Instruct",
        commit = "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
        size = 1_598_556_720,
        sha256 = "82968d0a6c3872cf016fdbcfc591571605f4c7fd2b0f64d2533df502cc6596b3",
        maxTokens = 4096,
        memoryGb = 6
    );

    val url get() = "https://huggingface.co/litert-community/$repository/resolve/$commit/$fileName"

    companion object {
        /** Whether [file] has the expected content: the whole download, and nothing else. */
        fun isIntact(file: File, size: Long, sha256: String): Boolean {
            if (file.length() != size) return false
            val digest = MessageDigest.getInstance("SHA-256")
            runCatching {
                file.inputStream().use { input ->
                    val buffer = ByteArray(1 shl 20)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                    }
                }
            }.onFailure { return false }
            return digest.digest().joinToString("") { "%02x".format(it) } == sha256
        }

        /** Makes the download [part] the model's file [target] if it's intact, deletes it otherwise. */
        fun accept(part: File, target: File, size: Long, sha256: String): Boolean {
            if (isIntact(part, size, sha256) && part.renameTo(target)) return true
            part.delete()
            return false
        }
    }
}
