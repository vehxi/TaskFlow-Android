package ru.vehxi.taskflow

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Локальная база одного устройства. Все обращения выполняются вне потока интерфейса. */
class TaskDatabase(context: Context) : SQLiteOpenHelper(context, "taskflow.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE users (
            id INTEGER PRIMARY KEY, name TEXT NOT NULL, login TEXT UNIQUE NOT NULL,
            admin INTEGER NOT NULL CHECK(admin IN (0,1)), salt BLOB NOT NULL, hash BLOB NOT NULL
        )""")
        db.execSQL("""CREATE TABLE tasks (
            id INTEGER PRIMARY KEY, title TEXT NOT NULL CHECK(length(trim(title)) > 0),
            description TEXT NOT NULL, assignee_id INTEGER NOT NULL REFERENCES users(id),
            priority TEXT NOT NULL CHECK(priority IN ('HIGH','NORMAL','LOW')),
            status TEXT NOT NULL DEFAULT 'NEW' CHECK(status IN ('NEW','ACTIVE','DONE')),
            completed_at INTEGER,
            CHECK ((status = 'DONE') = (completed_at IS NOT NULL))
        )""")
        db.execSQL("""CREATE TABLE task_tags (
            task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
            tag TEXT NOT NULL, PRIMARY KEY(task_id, tag)
        )""")
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Нет миграции с версии $oldVersion на $newVersion")
    }

    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    // Учебные данные создаются только при первом запуске на чистом устройстве.
    private fun seed(db: SQLiteDatabase) {
        fun account(login: String, name: String, admin: Boolean = false): Long {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return db.insertOrThrow("users", null, ContentValues().apply {
                put("login", login)
                put("name", name)
                put("admin", admin)
                put("salt", salt)
                put("hash", hash("demo2026", salt))
            })
        }
        account("admin", "Марина Алексеева", true)
        val anna = account("anna", "Анна Орлова")
        val ivan = account("ivan", "Иван Воронов")
        fun example(title: String, text: String, priority: Priority, user: Long, tags: String, status: Status) {
            val fields = TaskInput(title, text, priority, user, parseTags(tags))
            val values = fields.values().apply {
                put("status", status.name)
                if (status == Status.DONE) put("completed_at", System.currentTimeMillis())
            }
            writeTags(db, db.insertOrThrow("tasks", null, values), fields.tags)
        }
        example("Согласовать макеты", "Проверить главную страницу сайта кафедры и форму обратной связи.",
            Priority.HIGH, anna, "сайт, дизайн", Status.ACTIVE)
        example("Обновить расписание", "Внести изменения для второй недели семестра.",
            Priority.NORMAL, ivan, "сайт", Status.NEW)
        example("Подготовить фотографии", "Отобрать фотографии для раздела о команде.",
            Priority.LOW, anna, "дизайн", Status.NEW)
        example("Собрать материалы", "Свести материалы кафедры в один документ.",
            Priority.NORMAL, anna, "сайт", Status.DONE)
    }

    /** Проверяет пароль для указанного логина. */
    fun login(login: String, password: String): User? =
        readableDatabase.rawQuery("SELECT id,name,login,admin,salt,hash FROM users WHERE login=?",
            arrayOf(login.trim().lowercase())).use { row ->
            if (!row.moveToFirst() || !MessageDigest.isEqual(row.getBlob(5), hash(password, row.getBlob(4)))) null
            else User(row.getLong(0), row.getString(1), row.getString(2), row.getInt(3) == 1)
        }

    /** В список назначения входят только исполнители. */
    fun executors(user: User): List<User> {
        require(user.admin) { "Требуются права администратора" }
        return readableDatabase.rawQuery("SELECT id,name,login FROM users WHERE admin=0 ORDER BY name", null)
            .use { rows -> buildList {
                while (rows.moveToNext()) add(User(rows.getLong(0), rows.getString(1), rows.getString(2), false))
            } }
    }

    private fun TaskInput.values() = ContentValues().also {
        it.put("title", title.trim())
        it.put("description", description.trim())
        it.put("priority", priority.name)
        it.put("assignee_id", assigneeId)
    }

    private fun writeTags(db: SQLiteDatabase, id: Long, tags: List<String>) {
        tags.forEach { tag -> db.execSQL("INSERT INTO task_tags(task_id, tag) VALUES (?,?)", arrayOf<Any>(id, tag)) }
    }
}
