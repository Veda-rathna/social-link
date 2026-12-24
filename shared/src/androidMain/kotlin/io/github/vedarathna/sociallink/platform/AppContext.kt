package io.github.vedarathna.sociallink.platform

import android.annotation.SuppressLint
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri

/** The app's context for shared code that has none. Android creates providers before anything else of the app, so it is always there. */
class AppContext : ContentProvider() {
    override fun onCreate(): Boolean { value = context!!.applicationContext ?: context!!; return true }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        @SuppressLint("StaticFieldLeak") lateinit var value: Context
            private set
    }
}
