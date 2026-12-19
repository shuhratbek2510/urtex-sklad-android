package uz.urtex.sklad

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.webkit.*
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File

class MainActivity : ComponentActivity() {

    companion object {
        const val HOME = "https://urtex.web.app/"
        private val OWN_HOSTS = setOf("urtex.web.app", "urtex-carpets.web.app", "urtex-carpets.firebaseapp.com")
    }

    private lateinit var web: WebView
    private lateinit var progress: ProgressBar
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val pickFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        web = WebView(this)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        val root = FrameLayout(this)
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        root.addView(progress, FrameLayout.LayoutParams(-1, 8))
        setContentView(root)

        // Android 15: sayt soat/batareya qatori va pastki tugmalar ostiga tushmasin
        WindowCompat.setDecorFitsSystemWindows(window, false)
        root.setBackgroundColor(0xFF043873.toInt())
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, maxOf(b.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
        }
        CookieManager.getInstance().setAcceptCookie(true)
        web.addJavascriptInterface(Bridge(), "UrtexApp")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val uri = req.url
                val scheme = uri.scheme ?: ""
                if (scheme == "http" || scheme == "https") {
                    if (uri.host in OWN_HOSTS) return false
                }
                openExternal(uri)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String?) {
                progress.visibility = View.GONE
                view.evaluateJavascript(HOOKS_JS, null)
            }

            override fun onReceivedError(view: WebView, req: WebResourceRequest, err: WebResourceError) {
                if (req.isForMainFrame) view.loadDataWithBaseURL(null, OFFLINE_HTML, "text/html", "utf-8", null)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { progress.progress = p }

            override fun onShowFileChooser(
                view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                return try {
                    pickFile.launch(params.createIntent()); true
                } catch (e: ActivityNotFoundException) {
                    fileCallback = null; false
                }
            }
        }

        // Oddiy (http) yuklab olishlar — brauzerga beriladi
        web.setDownloadListener { url, _, _, _, _ ->
            if (url.startsWith("http")) openExternal(Uri.parse(url))
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })

        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(HOME)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    private fun openExternal(uri: Uri) {
        val intent = if (uri.scheme == "tel") Intent(Intent.ACTION_DIAL, uri) else Intent(Intent.ACTION_VIEW, uri)
        try { startActivity(intent) } catch (_: ActivityNotFoundException) { toast("Ochib bo'lmadi") }
    }

    private fun toast(msg: String) = runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }

    /** Saytdagi JavaScript chaqiradigan usullar */
    inner class Bridge {
        @JavascriptInterface
        fun saveFile(base64: String, name: String, mime: String) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "fayl" }
                val uri = writeDownload(bytes, safe, mime.ifBlank { "application/octet-stream" })
                toast("Saqlandi: Download/$safe")
                if (uri != null) {
                    val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try { startActivity(open) } catch (_: Exception) { }
                }
            } catch (e: Exception) {
                toast("Saqlab bo'lmadi: ${e.message}")
            }
        }

        @JavascriptInterface
        fun print() = runOnUiThread {
            val pm = getSystemService(PRINT_SERVICE) as PrintManager
            val title = web.title ?: "Urtex"
            pm.print(title, web.createPrintDocumentAdapter(title), null)
        }
    }

    private fun writeDownload(bytes: ByteArray, name: String, mime: String): Uri? {
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                ?: throw IllegalStateException("Download papkasi topilmadi")
            contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            cv.clear(); cv.put(MediaStore.Downloads.IS_PENDING, 0)
            contentResolver.update(uri, cv, null, null)
            return uri
        }
        @Suppress("DEPRECATION")
        val dir = try {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).also { it.mkdirs() }
        } catch (_: Exception) { getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!! }
        try {
            File(dir, name).writeBytes(bytes)
        } catch (_: Exception) {
            File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name).writeBytes(bytes)
        }
        return null
    }
}

/** blob:/data: yuklab olishlarni va window.print() ni ilovaga yo'naltiradi */
private const val HOOKS_JS = """
(function(){
  if (window.__urtexHooked) return; window.__urtexHooked = true;
  function send(href, name){
    fetch(href).then(function(r){return r.blob();}).then(function(b){
      var fr = new FileReader();
      fr.onload = function(){
        var s = String(fr.result); var i = s.indexOf(',');
        UrtexApp.saveFile(s.slice(i+1), name || 'fayl', b.type || '');
      };
      fr.readAsDataURL(b);
    }).catch(function(e){ alert('Yuklab olinmadi: ' + e); });
  }
  function isLocal(a){ return a && a.href && (a.href.indexOf('blob:')===0 || a.href.indexOf('data:')===0); }
  var oc = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function(){
    if (isLocal(this)) { send(this.href, this.getAttribute('download')); return; }
    return oc.apply(this, arguments);
  };
  document.addEventListener('click', function(e){
    var a = e.target && e.target.closest ? e.target.closest('a') : null;
    if (isLocal(a)) { e.preventDefault(); e.stopPropagation(); send(a.href, a.getAttribute('download')); }
  }, true);
  window.print = function(){ UrtexApp.print(); };
})();
"""

private const val OFFLINE_HTML = """
<html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
<body style="font-family:sans-serif;text-align:center;padding:60px 20px;color:#043873">
<h2>Internet yo'q</h2><p>Internetga ulanib, qayta urinib ko'ring.</p>
<button onclick="location.href='https://urtex.web.app/'"
 style="background:#043873;color:#fff;border:0;border-radius:8px;padding:14px 28px;font-size:16px">Qayta urinish</button>
</body></html>
"""
