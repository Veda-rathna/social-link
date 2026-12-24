package io.github.vedarathna.sociallink.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File

/** Opens the database in [file], or null = only in memory, for tests. The folder must exist. */
fun openDb(file: File?): AppDb =
    (if (file == null) Room.inMemoryDatabaseBuilder<AppDb>() else Room.databaseBuilder<AppDb>(file.absolutePath)).setDriver(BundledSQLiteDriver()).build()
