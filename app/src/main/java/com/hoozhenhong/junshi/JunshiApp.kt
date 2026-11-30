package com.hoozhenhong.junshi

import android.app.Application
import com.hoozhenhong.junshi.notif.Notifier
import com.hoozhenhong.junshi.work.Schedules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class JunshiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        Schedules.ensure(this)
    }

    companion object {
        /** App 级别的协程：通知监听服务被系统绑定时，进程会一直活着 */
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun io(block: suspend () -> Unit) { scope.launch { block() } }
        fun main(block: () -> Unit) { scope.launch(Dispatchers.Main) { block() } }
    }
}
