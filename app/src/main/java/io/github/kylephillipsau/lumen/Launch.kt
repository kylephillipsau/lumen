package io.github.kylephillipsau.lumen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StrictMode
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import io.github.kylephillipsau.lumen.data.VLC_PACKAGE
import io.github.kylephillipsau.lumen.data.WatchNextItem
import io.github.kylephillipsau.lumen.data.headline

private const val TAG = "Lumen"

fun Context.openDashboard(url: String) {
    val page = runCatching { Uri.parse(url.trim()) }.getOrNull()
    val scheme = page?.scheme
    if (page == null || (scheme != "https" && scheme != "http") || page.host.isNullOrBlank()) {
        Log.w(TAG, "Ignoring dashboard url: $url")
        toast(getString(R.string.cannot_open, getString(R.string.grafana)))
        return
    }
    val themed = if (page.getQueryParameter("theme").isNullOrBlank()) {
        page.buildUpon().appendQueryParameter("theme", "dark").build()
    } else {
        page
    }
    startOrToast(
        Intent(this, DashboardActivity::class.java).putExtra(DashboardActivity.EXTRA_URL, themed.toString()),
        getString(R.string.grafana),
    )
}

fun Context.launchApp(packageName: String, label: String) {
    val intent = packageManager.getLeanbackLaunchIntentForPackage(packageName)
        ?: packageManager.getLaunchIntentForPackage(packageName)
    if (intent == null) {
        Log.w(TAG, "No launch intent for $packageName")
        toast(getString(R.string.cannot_open, label))
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startOrToast(intent, label)
}

/**
 * Opens the file itself in VLC's player. VLC's own Watch Next link looks the video up in a job
 * that its activity cancels by closing, so often nothing plays (seen in 3.7.2).
 */
private fun Context.launchVlcFile(item: WatchNextItem): Boolean {
    val file = item.contentId?.let(Uri::parse)?.takeIf { it.scheme != null } ?: return false
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(file, "video/*")
        .setPackage(VLC_PACKAGE)
        .putExtra("position", item.positionMillis)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Android forbids passing file:// addresses, since the other app may not be able to read
    // them. This one came from VLC.
    val policy = StrictMode.getVmPolicy()
    StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
    return try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "VLC can't open $file", e)
        false
    } finally {
        StrictMode.setVmPolicy(policy)
    }
}

fun Context.launchWatchNext(item: WatchNextItem) {
    if (item.packageName == VLC_PACKAGE && launchVlcFile(item)) return
    val uri = item.intentUri
    if (uri.isNullOrBlank()) {
        Log.w(TAG, "Watch Next row ${item.id} has no intent")
        toast(getString(R.string.cannot_open, item.headline()))
        return
    }
    val intent = runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrElse {
        Log.w(TAG, "Bad Watch Next intent: $uri", it)
        toast(getString(R.string.cannot_open, item.headline()))
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (intent.component == null && intent.`package` == null && item.packageName.isNotBlank()) {
        intent.setPackage(item.packageName)
    }
    Log.i(TAG, "Launch Watch Next ${item.headline()} -> $intent")
    startOrToast(intent, item.headline())
}

fun Context.openAppInfo(packageName: String) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:$packageName"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startOrToast(intent, packageName)
}

fun Context.uninstallApp(packageName: String) {
    val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startOrToast(intent, packageName)
}

private fun Context.startOrToast(intent: Intent, label: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Couldn't start $intent", e)
        toast(getString(R.string.cannot_open, label))
    } catch (e: SecurityException) {
        Log.w(TAG, "Couldn't start $intent", e)
        toast(getString(R.string.cannot_open, label))
    }
}

private fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
