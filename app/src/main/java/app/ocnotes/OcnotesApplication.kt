package app.ocnotes

import android.app.Application
import app.ocnotes.di.AppContainer
import app.ocnotes.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OcnotesApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Network image loading for raw-HTML <img> in the note view (Coil + OkHttp).
        coil3.SingletonImageLoader.setSafe { ctx ->
            coil3.ImageLoader.Builder(ctx)
                .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory()) }
                .build()
        }
        container = AppContainer(this)
        applicationScope.launch { container.migrateLegacyToken() }
        SyncScheduler.schedule(this, 15)
    }
}
