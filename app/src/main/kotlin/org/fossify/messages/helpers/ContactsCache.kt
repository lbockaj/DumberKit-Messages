package org.fossify.messages.helpers

import android.content.Context
import com.google.gson.Gson
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.BuildConfig
import java.io.File

/**
 * The contacts of the last new message, so the next one shows the list right away (like DumberKit Contacts); reading
 * all contacts takes a moment on a slow keypad phone, the fresh list replaces them shortly after. Call from a
 * background thread.
 */
object ContactsCache {
    // a new version may store the contacts differently, it starts with a fresh file
    private val FILE_NAME = "dumberkit_contacts_${BuildConfig.VERSION_CODE}.json"

    private val gson = Gson()

    fun load(context: Context): ArrayList<SimpleContact>? = try {
        arrayListOf(*gson.fromJson(file(context).readText(), Array<SimpleContact>::class.java))
    } catch (ignored: Throwable) {
        null
    }

    fun save(context: Context, contacts: List<SimpleContact>) {
        try {
            file(context).writeText(gson.toJson(contacts.toTypedArray()))
        } catch (ignored: Throwable) {
        }
    }

    private fun file(context: Context) = File(context.cacheDir, FILE_NAME)
}
