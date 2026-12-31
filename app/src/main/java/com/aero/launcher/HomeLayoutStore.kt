package com.aero.launcher

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class HomeLayoutStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "aero-layout.db", null, DATABASE_VERSION) {

    fun readPinnedKeys(): List<String>? {
        val db = readableDatabase
        val initialized = db.rawQuery(
            "SELECT value FROM layout_meta WHERE name = ?",
            arrayOf(PINS_INITIALIZED)
        ).use { cursor -> cursor.moveToFirst() && cursor.getInt(0) == 1 }
        if (!initialized) return null

        return db.rawQuery(
            "SELECT package_name, activity_name, user_identifier FROM pinned_apps ORDER BY position",
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add("${cursor.getString(0)}/${cursor.getString(1)}@${cursor.getInt(2)}")
                }
            }
        }
    }

    fun writePinnedKeys(keys: List<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("pinned_apps", null, null)
            keys.distinct().forEachIndexed { position, key ->
                val component = key.substringBefore('@')
                val packageName = component.substringBefore('/')
                val activityName = component.substringAfter('/', "")
                val userIdentifier = key.substringAfter('@', "0").toIntOrNull() ?: 0
                if (packageName.isBlank() || activityName.isBlank()) return@forEachIndexed

                db.insertOrThrow(
                    "pinned_apps",
                    null,
                    ContentValues().apply {
                        put("package_name", packageName)
                        put("activity_name", activityName)
                        put("user_identifier", userIdentifier)
                        put("position", position)
                    }
                )
            }
            db.insertWithOnConflict(
                "layout_meta",
                null,
                ContentValues().apply {
                    put("name", PINS_INITIALIZED)
                    put("value", 1)
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE pinned_apps (
                package_name TEXT NOT NULL,
                activity_name TEXT NOT NULL,
                user_identifier INTEGER NOT NULL DEFAULT 0,
                position INTEGER NOT NULL,
                PRIMARY KEY(package_name, activity_name, user_identifier)
            )
            """.trimIndent()
        )
        createMetaTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE pinned_apps ADD COLUMN user_identifier INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX pinned_apps_component_user " +
                    "ON pinned_apps(package_name, activity_name, user_identifier)"
            )
        }
        if (oldVersion < 3) createMetaTable(db)
    }

    private fun createMetaTable(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE layout_meta (name TEXT PRIMARY KEY NOT NULL, value INTEGER NOT NULL)"
        )
    }

    private companion object {
        const val DATABASE_VERSION = 3
        const val PINS_INITIALIZED = "pins_initialized"
    }
}
