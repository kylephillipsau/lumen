package io.github.kylephillipsau.lumen.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import kotlin.math.min

data class AppEntry(
    val packageName: String,
    val label: String,
    val banner: ImageBitmap?,
    val isSystem: Boolean,
)

class AppsRepository(private val context: Context) {

    private val self = context.packageName

    fun load(showNonTvApps: Boolean): List<AppEntry> {
        val pm = context.packageManager
        val byPackage = LinkedHashMap<String, ResolveInfo>()
        for (info in query(pm, Intent.ACTION_MAIN, Intent.CATEGORY_LEANBACK_LAUNCHER)) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg != self) byPackage[pkg] = info
        }
        if (showNonTvApps) {
            for (info in query(pm, Intent.ACTION_MAIN, Intent.CATEGORY_LAUNCHER)) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg != self) byPackage.putIfAbsent(pkg, info)
            }
        }

        val collator = Collator.getInstance()
        val entries = byPackage.values.mapNotNull { info ->
            runCatching { toEntry(pm, info) }
                .onFailure { Log.w(TAG, "Skipping ${info.activityInfo?.packageName}", it) }
                .getOrNull()
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }

        val settings = entries.any {
            it.packageName == "com.android.tv.settings" || it.packageName == "com.android.settings"
        }
        Log.i(TAG, "Loaded ${entries.size} apps, settings=$settings")
        return entries
    }

    private fun toEntry(pm: PackageManager, info: ResolveInfo): AppEntry {
        val activity = info.activityInfo
        val appInfo = activity.applicationInfo
        val label = info.loadLabel(pm).toString().ifBlank { activity.packageName }
        val drawable = activity.loadBanner(pm)
            ?: appInfo.loadBanner(pm)
            ?: info.loadIcon(pm)
        val bitmap = drawable?.let { source ->
            val copy = source.constantState?.newDrawable()?.mutate() ?: source.mutate()
            val dw = copy.intrinsicWidth.takeIf { it > 0 } ?: 320
            val dh = copy.intrinsicHeight.takeIf { it > 0 } ?: 180
            val scale = min(MAX_EDGE / dw.toFloat(), MAX_EDGE / dh.toFloat()).coerceAtMost(1f)
            val w = (dw * scale).toInt().coerceAtLeast(1)
            val h = (dh * scale).toInt().coerceAtLeast(1)
            copy.toBitmap(width = w, height = h).asImageBitmap()
        }
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return AppEntry(
            packageName = activity.packageName,
            label = label,
            banner = bitmap,
            isSystem = isSystem,
        )
    }

    private fun query(pm: PackageManager, action: String, category: String): List<ResolveInfo> {
        val intent = Intent(action).addCategory(category)
        return if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }

    private companion object {
        const val TAG = "Lumen"
        const val MAX_EDGE = 640f
    }
}
