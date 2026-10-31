package dev.capri.companion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Durable task storage. Secrets must live in a separate Keystore-backed store. */
class CapriSqliteTaskRepository(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION),
    CapriTaskRepository {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                objective TEXT NOT NULL,
                handler_id TEXT NOT NULL DEFAULT 'capri.self_check',
                priority INTEGER NOT NULL,
                risk TEXT NOT NULL,
                state TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL,
                max_attempts INTEGER NOT NULL,
                checkpoint TEXT,
                last_error TEXT,
                approval_id TEXT,
                approval_granted INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_capri_tasks_state_priority ON $TABLE(state, priority DESC, created_at ASC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN approval_granted INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN handler_id TEXT NOT NULL DEFAULT 'capri.self_check'")
        }
    }

    @Synchronized override fun insert(task: CapriEngineeringTask) {
        writableDatabase.insertOrThrow(TABLE, null, task.toValues())
    }

    @Synchronized override fun get(id: String): CapriEngineeringTask? =
        readableDatabase.query(TABLE, null, "id = ?", arrayOf(id), null, null, null, "1")
            .use { cursor -> if (cursor.moveToFirst()) cursor.toTask() else null }

    @Synchronized override fun all(): List<CapriEngineeringTask> =
        readableDatabase.query(TABLE, null, null, null, null, null, "created_at ASC, id ASC")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toTask()) } }

    @Synchronized override fun update(task: CapriEngineeringTask) {
        val changed = writableDatabase.update(TABLE, task.toValues(), "id = ?", arrayOf(task.id))
        check(changed == 1) { "Task update affected " + changed + " rows for " + task.id }
    }

    private fun CapriEngineeringTask.toValues() = ContentValues().apply {
        put("id", id); put("title", title); put("objective", objective); put("handler_id", handlerId)
        put("priority", priority); put("risk", risk.name); put("state", state.name)
        put("created_at", createdAtMillis); put("updated_at", updatedAtMillis)
        put("attempts", attempts); put("max_attempts", maxAttempts)
        put("checkpoint", checkpoint); put("last_error", lastError); put("approval_id", requiredApprovalId); put("approval_granted", if (approvalGranted) 1 else 0)
    }

    private fun android.database.Cursor.toTask(): CapriEngineeringTask {
        fun text(column: String): String? {
            val index = getColumnIndexOrThrow(column)
            return if (isNull(index)) null else getString(index)
        }
        return CapriEngineeringTask(
            id = getString(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            objective = getString(getColumnIndexOrThrow("objective")),
            handlerId = getString(getColumnIndexOrThrow("handler_id")),
            priority = getInt(getColumnIndexOrThrow("priority")),
            risk = CapriTaskRisk.valueOf(getString(getColumnIndexOrThrow("risk"))),
            state = CapriTaskState.valueOf(getString(getColumnIndexOrThrow("state"))),
            createdAtMillis = getLong(getColumnIndexOrThrow("created_at")),
            updatedAtMillis = getLong(getColumnIndexOrThrow("updated_at")),
            attempts = getInt(getColumnIndexOrThrow("attempts")),
            maxAttempts = getInt(getColumnIndexOrThrow("max_attempts")),
            checkpoint = text("checkpoint"),
            lastError = text("last_error"),
            requiredApprovalId = text("approval_id"),
            approvalGranted = getInt(getColumnIndexOrThrow("approval_granted")) == 1
        )
    }

    companion object {
        private const val DATABASE_NAME = "capri_engineering.db"
        private const val DATABASE_VERSION = 3
        private const val TABLE = "engineering_tasks"
    }
}
