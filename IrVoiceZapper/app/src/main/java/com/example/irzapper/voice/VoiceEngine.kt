package com.example.irzapper.voice

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * 完全离线的语音引擎（Vosk 中文小模型，约40MB）
 * - 模型仅首次启动时下载一次，之后断网也可用
 * - 识别全程在本机完成，无任何 API Key、无云端依赖
 */
class VoiceEngine(private val context: Context) {

    companion object {
        private const val TAG = "VoiceEngine"
        const val MODEL_NAME = "vosk-model-small-cn-0.22"
        // 官方模型直链（首次下载）
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip"
        // 备用镜像（若 alphacephei 下载慢，可换成 gitee/hf-mirror 等本地镜像）
        const val MODEL_URL_MIRROR = "https://hf-mirror.com/datasets/firvek/vosk-model-small-cn-0.22/resolve/main/vosk-model-small-cn-0.22.zip"
    }

    private val modelDir = File(context.filesDir, MODEL_NAME)
    private var model: Model? = null
    private var speechService: SpeechService? = null

    fun modelReady(): Boolean =
        modelDir.exists() && File(modelDir, "am/final.mdl").exists()

    /** 下载并解压模型。onProgress(已下载字节, 总字节)，onDone(null)=成功 */
    fun downloadModel(onProgress: (Long, Long) -> Unit, onDone: (String?) -> Unit) {
        Thread {
            var err: String? = null
            val urls = listOf(MODEL_URL, MODEL_URL_MIRROR)
            for (u in urls) {
                try {
                    val tmp = File(context.cacheDir, "$MODEL_NAME.zip")
                    val conn = URL(u).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    conn.instanceFollowRedirects = true
                    conn.connect()
                    val total = conn.contentLength.toLong()
                    var got = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(tmp).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r < 0) break
                                out.write(buf, 0, r)
                                got += r
                                onProgress(got, total)
                            }
                        }
                    }
                    unzip(tmp, context.filesDir)
                    tmp.delete()
                    if (modelReady()) { err = null; break } else err = "解压后模型文件不完整"
                } catch (e: Exception) {
                    Log.w(TAG, "download failed from $u", e)
                    err = e.message ?: e.javaClass.simpleName
                }
            }
            onDone(err)
        }.start()
    }

    private fun unzip(zip: File, targetDir: File) {
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(targetDir, entry.name)
                if (entry.isDirectory) out.mkdirs()
                else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos ->
                        while (true) {
                            val r = zis.read(buf)
                            if (r < 0) break
                            fos.write(buf, 0, r)
                        }
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun ensureModel(): Boolean {
        if (model != null) return true
        if (!modelReady()) return false
        return try {
            model = Model(modelDir.absolutePath)
            true
        } catch (e: Exception) {
            Log.e(TAG, "load model failed", e)
            false
        }
    }

    /** 开始监听麦克风并识别 */
    fun startListening(listener: RecognitionListener): Boolean {
        if (!ensureModel()) return false
        stopListening()
        return try {
            val rec = Recognizer(model!!, 16000.0f)
            val svc = SpeechService(rec, 16000.0f)
            val ok = svc.startListening(listener)
            if (!ok) {
                try { svc.shutdown() } catch (_: Exception) {}
                return false
            }
            speechService = svc
            true
        } catch (e: Exception) {
            Log.e(TAG, "startListening failed", e)
            false
        }
    }

    fun stopListening() {
        val svc = speechService
        speechService = null
        if (svc != null) {
            try { svc.stop() } catch (_: Exception) {}
            try { svc.shutdown() } catch (_: Exception) {}
        }
    }

    /** 从 Vosk 的 JSON 结果里提取纯文本 */
    fun extractText(json: String): String = try {
        JSONObject(json).optString("text")
    } catch (_: Exception) { "" }
}
