package io.github.lanwake

import android.app.Application
import io.github.lanwake.data.Store
import io.github.lanwake.work.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LanWakeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.createChannels(this)
    }

    companion object {
        /** Escopo do processo, usado por receivers (com goAsync) e trabalhos curtos. */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
