package com.eric.irzapper.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * 系统 SpeechRecognizer 封装（Android 原生 API，zh-CN，优先离线）。
 * 只负责"开始/停止识别 + 回调"，指令解析交给 CommandMatcher。
 */
class VoiceManager(private val context: Context) {

    interface Listener {
        fun onReady()
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onEnd()
        fun onError(code: Int, message: String)
    }

    /** 系统是否存在可用的语音识别服务 */
    val isAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    private var recognizer: SpeechRecognizer? = null
    private var listener: Listener? = null

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listener?.onReady()
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            listener?.onEnd()
        }

        override fun onError(error: Int) {
            listener?.onError(error, describeError(error))
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            listener?.onFinal(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            if (text.isNotEmpty()) listener?.onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /**
     * 开始一次识别。
     * @param preferOffline true 时请求离线识别（EXTRA_PREFER_OFFLINE）；若系统/服务不支持，上层收到错误后可用 false 重试
     * @return 是否成功发起
     */
    fun start(cb: Listener, preferOffline: Boolean): Boolean {
        if (!isAvailable) {
            cb.onError(ERROR_NOT_AVAILABLE, "本机没有可用的系统语音识别服务，请用下方按键控制")
            return false
        }
        listener = cb
        return try {
            recognizer?.let { old -> runCatching { old.cancel(); old.destroy() } }
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            sr.setRecognitionListener(recognitionListener)
            sr.startListening(buildIntent(preferOffline))
            true
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            cb.onError(ERROR_NOT_AVAILABLE, "启动语音识别失败：${e.message}")
            false
        }
    }

    /** 停止录音并等待最终结果（会回调 onFinal 或 onError） */
    fun stop() {
        runCatching { recognizer?.stopListening() }
    }

    /** 取消本次识别（不回调结果） */
    fun cancel() {
        runCatching { recognizer?.cancel() }
    }

    fun destroy() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        listener = null
    }

    private fun buildIntent(preferOffline: Boolean): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_ZH_CN)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE_ZH_CN)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
        }

    companion object {
        private const val TAG = "VoiceManager"
        const val LANGUAGE_ZH_CN = "zh-CN"
        const val ERROR_NOT_AVAILABLE = -100

        /** 把 SpeechRecognizer.ERROR_* 错误码翻译成中文提示 */
        fun describeError(code: Int): String = when (code) {
            SpeechRecognizer.ERROR_AUDIO -> "录音出错"
            SpeechRecognizer.ERROR_CLIENT -> "语音识别客户端错误"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "没有麦克风权限"
            SpeechRecognizer.ERROR_NETWORK -> "识别服务需要网络连接"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "识别服务网络超时"
            SpeechRecognizer.ERROR_NO_MATCH -> "没听清，请再说一次"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别服务忙，请稍后再试"
            SpeechRecognizer.ERROR_SERVER -> "识别服务出错"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没有检测到说话声，请靠近麦克风再试"
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "请求过于频繁，请稍后再试"
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "语音识别服务已断开"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "系统语音服务不支持中文（zh-CN）"
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "中文离线语音包不可用，请联网下载或改用在线识别"
            else -> "语音识别失败（错误码 $code）"
        }
    }
}
