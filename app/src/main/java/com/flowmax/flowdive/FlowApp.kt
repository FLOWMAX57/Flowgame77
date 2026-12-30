package com.flowmax.flowdive

import android.app.Application
import com.flowmax.flowdive.automation.ActionExecutor
import com.flowmax.flowdive.data.FlowDatabase
import com.flowmax.flowdive.data.Settings
import com.flowmax.flowdive.voice.SessionController

/** Small hand-written dependency container. */
class FlowApp : Application() {
    val settings by lazy { Settings(this) }
    val database by lazy { FlowDatabase.create(this) }
    val executor by lazy { ActionExecutor(this) }
    val session by lazy { SessionController(this) }
}
