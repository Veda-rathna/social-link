package io.github.vedarathna.sociallink.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** Opens the database at [path], or null = only in memory, for tests. The folder must exist. */
fun openDb(path: String?): AppDb =
    (if (path == null) Room.inMemoryDatabaseBuilder<AppDb>() else Room.databaseBuilder<AppDb>(path)).setDriver(BundledSQLiteDriver()).build()
