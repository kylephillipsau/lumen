package io.github.kylephillipsau.lumen

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import io.github.kylephillipsau.lumen.data.READ_TV_LISTINGS
import io.github.kylephillipsau.lumen.ui.InputMode
import io.github.kylephillipsau.lumen.ui.LumenScreen
import io.github.kylephillipsau.lumen.ui.LumenTheme

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by lazy(LazyThreadSafetyMode.NONE) {
        ViewModelProvider(this)[LauncherViewModel::class.java]
    }

    private val requestListings = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        vm.refreshPermission()
        if (granted) vm.refreshWatchNext()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        maybeAskForListings()
        setContent {
            LumenTheme {
                LumenScreen(
                    vm = vm,
                    onRequestPermission = { requestListings.launch(READ_TV_LISTINGS) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        InputMode.onMotion(event)
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        InputMode.onMotion(event)
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        InputMode.onKey(event)
        // Escape does not reach the back handlers by itself.
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP) onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val home = intent.hasCategory(Intent.CATEGORY_HOME)
        Log.i(TAG, "onNewIntent ${intent.action} home=$home")
        if (home) vm.onHomePressed()
    }

    private fun maybeAskForListings() {
        val granted = ContextCompat.checkSelfPermission(this, READ_TV_LISTINGS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(ASKED, false)) return
        prefs.edit().putBoolean(ASKED, true).apply()
        requestListings.launch(READ_TV_LISTINGS)
    }

    private companion object {
        const val TAG = "Lumen"
        const val PREFS = "lumen"
        const val ASKED = "asked_listings"
    }
}
