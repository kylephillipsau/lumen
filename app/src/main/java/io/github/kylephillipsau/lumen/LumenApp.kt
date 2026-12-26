package io.github.kylephillipsau.lumen

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import io.github.kylephillipsau.lumen.data.ConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LumenApp : Application(), SingletonImageLoader.Factory {

    lateinit var configStore: ConfigStore
        private set

    lateinit var updater: Updater
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this, appScope)
        updater = Updater(this, appScope)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                val network = OkHttpNetworkFetcherFactory()
                add(WatchArtFetcher.Factory(network))
                add(network)
            }
            .build()
}
