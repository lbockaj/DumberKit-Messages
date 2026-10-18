package org.fossify.messages.helpers

import android.content.Context
import android.os.SystemClock
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.helpers.PERMISSION_READ_SMS
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.models.Conversation
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * The saved conversations are read from the app's database as soon as the process starts (App.onCreate), at the same
 * time as the main screen is being created, so the list can show them right away instead of opening the database
 * only then.
 */
private const val MAX_AGE_MS = 5000L

object ConversationsPreload {
    class Result(val conversations: ArrayList<Conversation>, val archived: List<Conversation>)

    @Volatile
    private var pending: Future<Result>? = null

    @Volatile
    private var startedAt = 0L

    fun start(context: Context) {
        if (!context.hasPermission(PERMISSION_READ_SMS)) {
            return
        }

        val appContext = context.applicationContext
        startedAt = SystemClock.elapsedRealtime()
        pending = Executors.newSingleThreadExecutor().let { executor ->
            executor.submit<Result> {
                Result(
                    ArrayList(appContext.conversationsDB.getNonArchived()),
                    appContext.conversationsDB.getAllArchived()
                )
            }.also { executor.shutdown() }
        }
    }

    /**
     * The preloaded conversations, once (later refreshes read the database again); null if there are none, or if
     * they're old: the process can also be started by an incoming message, long before the list is opened.
     */
    fun take(): Result? {
        val future = pending ?: return null
        pending = null
        if (SystemClock.elapsedRealtime() - startedAt > MAX_AGE_MS) {
            return null
        }
        return try {
            future.get()
        } catch (ignored: Exception) {
            null
        }
    }
}
