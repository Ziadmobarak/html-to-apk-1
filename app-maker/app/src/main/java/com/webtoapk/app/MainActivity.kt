package com.webtoapk.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setTitle(R.string.app_name)

        webView = findViewById(R.id.webview)
        progress = findViewById(R.id.progress)

        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.allowFileAccess = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            s.allowFileAccessFromFileURLs = true
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        // (أ) تسليم أي لينك برّه التطبيق
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return handleUrl(request.url.toString())
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return handleUrl(url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                progress.visibility = View.GONE
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            // (ج) رفع ملفات من الموقع
            override fun onShowFileChooser(
                webView: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                if (!AppConfig.featureFileChooser(this@MainActivity)) return false
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = callback
                return try {
                    startActivityForResult(params.createIntent(), REQUEST_FILE_CHOOSER)
                    true
                } catch (e: ActivityNotFoundException) {
                    fileChooserCallback = null
                    false
                }
            }
        }

        // (ب) التحميل باسم الملف الصح
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (AppConfig.featureDownloads(this)) {
                Toast.makeText(this, R.string.download_starting, Toast.LENGTH_SHORT).show()
                DownloadHandler.start(this, url, userAgent, contentDisposition, mimeType)
            } else {
                Toast.makeText(this, R.string.download_disabled, Toast.LENGTH_SHORT).show()
            }
        }

        if (savedInstanceState != null) {
            val restored = webView.restoreState(savedInstanceState)
            if (restored == null) webView.loadUrl(AppConfig.startUrl(this))
        } else {
            webView.loadUrl(AppConfig.startUrl(this))
        }
    }

    private fun handleUrl(url: String): Boolean {
        val uri = try {
            Uri.parse(url)
        } catch (e: Exception) {
            return false
        }
        val scheme = (uri.scheme ?: "").lowercase()

        if (scheme == "http" || scheme == "https") {
            val host = (uri.host ?: "").lowercase()
            if (isInternalHost(host)) return false
            if (!AppConfig.featureExternal(this)) return false
            openExternal(uri)
            return true
        }

        if (scheme == "file" || scheme == "about" || scheme == "javascript" ||
            scheme == "data" || scheme == "blob" || scheme.isEmpty()
        ) {
            return false
        }

        if (!AppConfig.featureExternal(this)) return false
        openExternal(uri)
        return true
    }

    private fun isInternalHost(host: String): Boolean {
        if (host.isEmpty()) return false
        for (h in AppConfig.internalHosts(this)) {
            if (host == h || host.endsWith(".$h")) return true
        }
        return false
    }

    private fun openExternal(uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.link_no_app, Toast.LENGTH_SHORT).show()
        }
    }

    // (د) مشاركة اللينك الحالي
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (AppConfig.featureShare(this)) {
            menuInflater.inflate(R.menu.main_menu, menu)
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_share) {
            shareCurrent()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun shareCurrent() {
        val url = webView.url ?: AppConfig.startUrl(this)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share_chooser)))
    }

    // (هـ) زر الرجوع
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (AppConfig.featureBack(this) && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_FILE_CHOOSER) {
            val callback = fileChooserCallback ?: return
            fileChooserCallback = null
            if (resultCode != RESULT_OK || data == null) {
                callback.onReceiveValue(null)
                return
            }
            val clip = data.clipData
            val uris: Array<Uri>? = when {
                clip != null -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                data.data != null -> arrayOf(data.data!!)
                else -> null
            }
            callback.onReceiveValue(uris)
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_FILE_CHOOSER = 1001
    }
}
