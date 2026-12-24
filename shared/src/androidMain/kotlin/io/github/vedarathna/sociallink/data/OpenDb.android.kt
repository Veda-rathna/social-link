package io.github.vedarathna.sociallink.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver

/** [name] null = only in memory, for tests. */
fun openDb(context: Context, name: String? = "sociallink.db"): AppDb =
    (if (name == null) Room.inMemoryDatabaseBuilder<AppDb>(context) else Room.databaseBuilder<AppDb>(context, name)).setDriver(AndroidSQLiteDriver()).build()
