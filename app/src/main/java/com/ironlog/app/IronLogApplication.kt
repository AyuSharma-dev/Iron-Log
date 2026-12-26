package com.ironlog.app

import android.app.Application
import android.content.Context
import com.ironlog.app.data.BodyWeightLog
import com.ironlog.app.data.CoachHistory
import com.ironlog.app.data.CoachSettings
import com.ironlog.app.data.HubSync
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.rest.RestTimer

/**
 * Manual dependency container. The graph is a handful of objects, so a DI framework
 * would cost more in build complexity than it would save.
 */
class AppContainer(context: Context) {
    private val database: IronLogDatabase = IronLogDatabase.get(context)
    val repository: WorkoutRepository = WorkoutRepository(database)
    val restTimer: RestTimer = RestTimer(context.applicationContext)
    val coachSettings: CoachSettings = CoachSettings(context.applicationContext)
    val coachHistory: CoachHistory = CoachHistory(context.applicationContext)
    val bodyWeights: BodyWeightLog = BodyWeightLog(context.applicationContext)
    val hubSync: HubSync = HubSync(context.applicationContext)

    init {
        // Any change to workouts or templates queues a push to the laptop hub.
        hubSync.watch(database)
    }
}

class IronLogApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.hubSync.ensurePeriodic()
    }
}
