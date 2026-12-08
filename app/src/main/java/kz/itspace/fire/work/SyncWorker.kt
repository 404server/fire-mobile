package kz.itspace.fire.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kz.itspace.fire.App
import kz.itspace.fire.data.remote.userMessage
import kz.itspace.fire.model.CallStatus
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Фоновая синхронизация:
 * 1) отправляет вызовы, созданные без сети;
 * 2) подтягивает свежие вызовы в Room и уведомляет о новых, ожидающих бригаду.
 * Запускается раз в 15 минут и сразу после офлайн-создания вызова — только при наличии сети.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as App
        if (app.session.token.value == null) return Result.success()
        return try {
            val sent = app.calls.pushPending()
            val incoming = app.calls.refresh().filter { it.status == CallStatus.NEW }
            sent.forEach { Notifier.show(app, it.id.toInt(), "Вызов #${it.id} отправлен", "Вызов, созданный без сети, принят сервером: ${it.address}") }
            when {
                incoming.size == 1 -> incoming[0].let { Notifier.show(app, it.id.toInt(), "Новый вызов #${it.id}", it.address) }
                incoming.size > 1 -> Notifier.show(app, NEW_CALLS_ID, "Новых вызовов: ${incoming.size}", incoming.joinToString("\n") { it.address })
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.retry()
        } catch (e: HttpException) {
            when {
                e.code() == 401 -> Result.success() // сессия сброшена, синхронизировать нечего
                runAttemptCount < MAX_ATTEMPTS -> Result.retry()
                else -> {
                    Notifier.show(app, FAILURE_ID, "Не удалось синхронизировать вызовы", e.userMessage())
                    Result.failure()
                }
            }
        }
    }

    companion object {
        private const val PERIODIC = "sync-periodic"
        private const val NOW = "sync-now"
        private const val MAX_ATTEMPTS = 3
        private const val NEW_CALLS_ID = 1
        private const val FAILURE_ID = 2

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(online)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(online)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).run {
            cancelUniqueWork(PERIODIC)
            cancelUniqueWork(NOW)
        }
    }
}
