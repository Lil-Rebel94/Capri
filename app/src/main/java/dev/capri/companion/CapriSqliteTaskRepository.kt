package dev.capri.companion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Durable task storage. Secrets must live in a separate Keystore-backed store. */
class CapriSqliteTaskRepository(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION),
    CapriTaskRepository, CapriAuthorizationRepository {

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
                approval_granted INTEGER NOT NULL DEFAULT 0,
                target_id TEXT,
                requested_capability TEXT,
                requested_scope TEXT,
                authorization_grant_id TEXT
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_capri_tasks_state_priority ON $TABLE(state, priority DESC, created_at ASC)")
        db.execSQL("""
            CREATE TABLE $AUTH_TABLE (
                id TEXT PRIMARY KEY NOT NULL,
                target_id TEXT NOT NULL,
                capability TEXT NOT NULL,
                scope TEXT NOT NULL,
                decision TEXT NOT NULL,
                granted_at INTEGER NOT NULL,
                expires_at INTEGER,
                revoked_at INTEGER,
                task_id TEXT
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_capri_grants_scope ON $AUTH_TABLE(target_id, capability, scope, granted_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN approval_granted INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN handler_id TEXT NOT NULL DEFAULT 'capri.self_check'")
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN target_id TEXT")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN requested_capability TEXT")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN requested_scope TEXT")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN authorization_grant_id TEXT")
            db.execSQL("UPDATE $TABLE SET approval_granted = 0")
        }
        if (oldVersion in 4 until 6) {
            db.execSQL("ALTER TABLE $AUTH_TABLE ADD COLUMN task_id TEXT")
        }
        if (oldVersion < 4) {
            db.execSQL("""
                CREATE TABLE $AUTH_TABLE (
                    id TEXT PRIMARY KEY NOT NULL,
                    target_id TEXT NOT NULL,
                    capability TEXT NOT NULL,
                    scope TEXT NOT NULL,
                    decision TEXT NOT NULL,
                    granted_at INTEGER NOT NULL,
                    expires_at INTEGER,
                    revoked_at INTEGER,
                    task_id TEXT
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX idx_capri_grants_scope ON $AUTH_TABLE(target_id, capability, scope, granted_at DESC)")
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

    @Synchronized override fun putIfAbsent(grant: CapriAccessGrant): Boolean {
        val values = ContentValues().apply {
            put("id", grant.id); put("target_id", grant.targetId)
            put("capability", grant.capability); put("scope", grant.scope)
            put("decision", grant.decision.name); put("granted_at", grant.grantedAtMillis)
            put("expires_at", grant.expiresAtMillis); put("revoked_at", grant.revokedAtMillis)
            put("task_id", grant.taskId)
        }
        return writableDatabase.insertWithOnConflict(AUTH_TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    @Synchronized override fun find(id: String): CapriAccessGrant? =
        readableDatabase.query(AUTH_TABLE, null, "id = ?", arrayOf(id), null, null, null, "1")
            .use { cursor -> if (cursor.moveToFirst()) cursor.toGrant() else null }

    @Synchronized override fun findLatest(targetId: String, capability: String, scope: String): CapriAccessGrant? =
        readableDatabase.query(
            AUTH_TABLE, null, "target_id = ? AND capability = ? AND scope = ?",
            arrayOf(targetId, capability, scope), null, null, "granted_at DESC, rowid DESC", "1"
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toGrant() else null }

    @Synchronized override fun revoke(id: String, atMillis: Long) {
        requireNotNull(find(id)) { "Unknown grant" }
        val values = ContentValues().apply {
            put("decision", CapriAccessDecision.REVOKED.name)
            put("revoked_at", atMillis)
        }
        check(writableDatabase.update(AUTH_TABLE, values, "id = ?", arrayOf(id)) == 1)
    }

    private fun android.database.Cursor.toGrant(): CapriAccessGrant {
        fun nullableLong(column: String): Long? {
            val index = getColumnIndexOrThrow(column)
            return if (isNull(index)) null else getLong(index)
        }
        fun nullableText(column: String): String? {
            val index = getColumnIndexOrThrow(column)
            return if (isNull(index)) null else getString(index)
        }
        return CapriAccessGrant(
            id = getString(getColumnIndexOrThrow("id")),
            targetId = getString(getColumnIndexOrThrow("target_id")),
            capability = getString(getColumnIndexOrThrow("capability")),
            scope = getString(getColumnIndexOrThrow("scope")),
            decision = CapriAccessDecision.valueOf(getString(getColumnIndexOrThrow("decision"))),
            grantedAtMillis = getLong(getColumnIndexOrThrow("granted_at")),
            expiresAtMillis = nullableLong("expires_at"),
            revokedAtMillis = nullableLong("revoked_at"),
            taskId = nullableText("task_id")
        )
    }

    private fun CapriEngineeringTask.toValues() = ContentValues().apply {
        put("id", id); put("title", title); put("objective", objective); put("handler_id", handlerId)
        put("priority", priority); put("risk", risk.name); put("state", state.name)
        put("created_at", createdAtMillis); put("updated_at", updatedAtMillis)
        put("attempts", attempts); put("max_attempts", maxAttempts)
        put("checkpoint", checkpoint); put("last_error", lastError); put("approval_id", requiredApprovalId); put("approval_granted", 0); put("target_id", targetId); put("requested_capability", requestedCapability); put("requested_scope", requestedScope); put("authorization_grant_id", authorizationGrantId)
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
            approvalGranted = false,
            targetId = text("target_id"),
            requestedCapability = text("requested_capability"),
            requestedScope = text("requested_scope"),
            authorizationGrantId = text("authorization_grant_id")
        )
    }

    companion object {
        private const val DATABASE_NAME = "capri_engineering.db"
        private const val DATABASE_VERSION = 6
        private const val TABLE = "engineering_tasks"
        private const val AUTH_TABLE = "access_grants"
    }
}
