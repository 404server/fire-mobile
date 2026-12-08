package kz.itspace.fire

import android.app.Application
import kz.itspace.fire.data.AuthRepository
import kz.itspace.fire.data.CallRepository
import kz.itspace.fire.data.CatalogRepository
import kz.itspace.fire.data.Session
import kz.itspace.fire.data.local.FireDb
import kz.itspace.fire.data.remote.FireApi
import kz.itspace.fire.data.remote.Sockets
import kz.itspace.fire.work.Notifier
import kz.itspace.fire.work.SyncWorker

/** Ручной DI: один экземпляр каждого репозитория на процесс. */
class App : Application() {

    val session by lazy { Session(this) }
    private val http by lazy { FireApi.client(session) }
    private val api by lazy { FireApi.create(http) }
    private val sockets by lazy { Sockets(http) }
    private val db by lazy { FireDb.create(this) }

    val auth by lazy { AuthRepository(api, session) }
    val catalog by lazy { CatalogRepository(api, db.dao(), sockets) }
    val calls by lazy { CallRepository(api, db.dao(), sockets) { SyncWorker.syncNow(this) } }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Notifier.createChannel(this)
        if (session.token.value != null) SyncWorker.schedule(this)
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
