package io.github.kylephillipsau.lumen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** `adb shell am broadcast -n io.github.kylephillipsau.lumen/.ReloadReceiver -a io.github.kylephillipsau.lumen.RELOAD` */
class ReloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val store = (context.applicationContext as? LumenApp)?.configStore ?: return
        store.reload()
        store.bumpFiles()
    }
}
