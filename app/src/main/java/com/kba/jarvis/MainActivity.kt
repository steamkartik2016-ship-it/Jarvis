package com.kba.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.*
import android.speech.tts.TextToSpeech
import android.webkit.*
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var tts: TextToSpeech
    private var ear: SpeechRecognizer? = null
    private var active = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        tts = TextToSpeech(this) {}
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.setGeolocationEnabled(true)
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = loader.shouldInterceptRequest(r.url)
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(r: PermissionRequest) = r.grant(r.resources)
            override fun onGeolocationPermissionsShowPrompt(origin: String, cb: GeolocationPermissions.Callback) = cb.invoke(origin, true, false)
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun say(text: String) { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "j") }
        
            @JavascriptInterface fun open(name: String): Boolean {
                val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val app = packageManager.queryIntentActivities(main, 0)
                    .firstOrNull { it.loadLabel(packageManager).toString().equals(name.trim(), true) } ?: return false
                val go = packageManager.getLaunchIntentForPackage(app.activityInfo.packageName) ?: return false
                runOnUiThread { startActivity(go) }
                return true
            }
            @JavascriptInterface fun bluetooth() {
                runOnUiThread { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }
        }, "Android")
        setContentView(web)
        requestPermissions(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 1)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        listen()
    }

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        active = true
        ear?.destroy()
        ear = SpeechRecognizer.createSpeechRecognizer(this)
        ear?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) {
                val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t != null && !tts.isSpeaking) web.evaluateJavascript("heard(${JSONObject.quote(t)})", null)
                again()
            }
            override fun onError(e: Int) { again() }
            override fun onReadyForSpeech(b: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        ear?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
    }

    private fun again() { web.postDelayed({ if (active) listen() }, 500) }
    override fun onPause() { super.onPause(); active = false; ear?.destroy(); ear = null }
    override fun onResume() { super.onResume(); if (ear == null && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0) listen() }
    override fun onDestroy() { tts.shutdown(); super.onDestroy() }
}
