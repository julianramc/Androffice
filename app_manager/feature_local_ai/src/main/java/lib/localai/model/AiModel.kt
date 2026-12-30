package lib.localai.model

import java.io.File
import java.security.MessageDigest

/**
 * The language models offered: Gemma 4 by Google as llama.cpp's authors publish it, in the format that
 * all AI apps of the phone can share ([SharedModels]), and for phones with less memory Qwen2.5 by
 * Alibaba Cloud, converted by Google's litert-community, which only this app uses. All Apache-2.0, the
 * best one last. Downloads need no account, and are checked against [size] and [sha256].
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
    val memoryGb: Int,
    /** Its own name, if it's told by it. */
    val title: String? = null
) {
    LIGHT(
        repository = "litert-community/Qwen2.5-0.5B-Instruct",
        commit = "49bfd323c25c9dae2118906e1f3ffd16e0729b13",
        fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        size = 546_660_344,
        sha256 = "e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2",
        maxTokens = 1280,
        memoryGb = 4
    ),
    STANDARD(
        repository = "litert-community/Qwen2.5-1.5B-Instruct",
        commit = "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
        size = 1_598_556_720,
        sha256 = "82968d0a6c3872cf016fdbcfc591571605f4c7fd2b0f64d2533df502cc6596b3",
        maxTokens = 4096,
        memoryGb = 6
    ),

    // The same files as ElectrIA's (its tools/ia/modelos.json)
    GEMMA_E2B(
        repository = "ggml-org/gemma-4-E2B-it-GGUF",
        commit = "2a8538c2e2d4687953a86c422c7c623cfd022880",
        fileName = "gemma-4-E2B-it-Q4_0.gguf",
        size = 2_841_481_184,
        sha256 = "8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52",
        maxTokens = ServerModel.TOKENS,
        memoryGb = 8,
        title = "Gemma 4 E2B"
    ),
    GEMMA_E4B(
        repository = "ggml-org/gemma-4-E4B-it-GGUF",
        commit = "8903cb408c7df39cde2ed15fac397e6d7be92951",
        fileName = "gemma-4-E4B-it-Q4_0.gguf",
        size = 4_590_807_392,
        sha256 = "a555b900214b477d8880e7832e0b8925e139b0159640036b09fe472b6f2097f2",
        maxTokens = ServerModel.TOKENS,
        // It takes 7.7 GB while it works (E2B 4.4), and there is a document open too
        memoryGb = 16,
        title = "Gemma 4 E4B"
    );

    /** Whether other apps can use its file too. */
    val isShared get() = fileName.endsWith("." + SharedModels.EXTENSION)

    val url get() = "https://huggingface.co/$repository/resolve/$commit/$fileName"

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
