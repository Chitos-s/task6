package com.example.ramapp.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            "ALTER TABLE filter_state ADD COLUMN totalPages INTEGER NOT NULL DEFAULT 1"
        )
        database.execSQL(
            "ALTER TABLE filter_state ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0"
        )
    }
}
