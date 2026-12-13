package me.rerere.rikkahub.data.db.migrations

import androidx.room.DeleteColumn
import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec

@DeleteTable(tableName = "translation_history")
@DeleteColumn(tableName = "ConversationEntity", columnName = "mode_injection_ids")
@DeleteColumn(tableName = "ConversationEntity", columnName = "lorebook_ids")
class Migration_36_37 : AutoMigrationSpec
