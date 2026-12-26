package io.github.kylephillipsau.lumen

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity

/** Full-screen page from config.json `dashboard`. Back leaves it. */
class DashboardActivity : ComponentActivity() {

    private var page: WebView? = null
    private var fitAttempt = 0
    private val fitAgain = Runnable { page?.let(::fit) }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val web = WebView(this).apply {
            setBackgroundColor(0xFF08080B.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    fitAttempt = 0
                    fit(view)
                }
            }
            loadUrl(url)
        }
        page = web
        setContentView(web)
        web.requestFocus()
    }

    /**
     * Grafana draws the dashboard at a fixed grid size, so the bottom of the
     * panels sits under the footer. Shrink the grid until it fits the screen.
     * Panels fill in after the document, so this retries for a few seconds.
     */
    private fun fit(web: WebView) {
        web.evaluateJavascript(FIT_JS) { raw ->
            Log.i(TAG, "Dashboard fit $raw")
            if (fitAttempt++ < FIT_RETRIES && page === web) {
                web.postDelayed(fitAgain, FIT_INTERVAL_MS)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The page would swallow Escape, leaving a keyboard with no way back.
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP) finish()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        page?.removeCallbacks(fitAgain)
        page?.let { web ->
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        page = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        private const val TAG = "Lumen"
        private const val FIT_RETRIES = 8
        private const val FIT_INTERVAL_MS = 700L

        private const val FIT_JS = """
            (function () {
              var view = window.innerHeight || 0;
              if (!view) return 1;
              var scroller = null;
              var nodes = document.getElementsByTagName('div');
              for (var i = 0; i < nodes.length; i++) {
                var node = nodes[i];
                if (node.clientHeight < view * 0.5) continue;
                var overflow = getComputedStyle(node).overflowY;
                if (overflow !== 'auto' && overflow !== 'scroll' && overflow !== 'hidden') continue;
                if (node.scrollHeight <= node.clientHeight + 8) continue;
                if (!scroller || node.scrollHeight > scroller.scrollHeight) scroller = node;
              }
              var box = scroller || document.body;
              if (!box) return 1;
              var kids = box.children;
              for (var j = 0; j < kids.length; j++) kids[j].style.zoom = '1';
              var available = box.clientHeight || view;
              var content = box.scrollHeight || available;
              var raw = available / content;
              var scale = raw;
              if (scale > 1) scale = 1;
              if (scale < 0.42) scale = 0.42;
              if (scale < 0.98) {
                for (var k = 0; k < kids.length; k++) kids[k].style.zoom = String(scale);
              }
              box.scrollTop = 0;
              return Math.round(raw * 100) / 100;
            })()
        """
    }
}
