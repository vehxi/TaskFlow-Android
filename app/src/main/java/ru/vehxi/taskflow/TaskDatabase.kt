package ru.vehxi.taskflow

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Локальная база одного устройства. Все обращения выполняются вне потока интерфейса. */
class TaskDatabase(context: Context) : SQLiteOpenHelper(context, "taskflow.db", null, 2) {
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
            start_date TEXT,
            deadline TEXT CHECK(deadline >= start_date),
            CHECK ((status = 'DONE') = (completed_at IS NOT NULL))
        )""")
        db.execSQL("""CREATE TABLE task_tags (
            task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
            tag TEXT NOT NULL, PRIMARY KEY(task_id, tag)
        )""")
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // У старых задач нет плановых дат. Не подменяем их датой обновления.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN start_date TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN deadline TEXT CHECK(deadline >= start_date)")
        }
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

    /** Отбор по доступу выполняется и для списка, и для запроса отдельной карточки. */
    private fun query(user: User, id: Long? = null, filter: Filter? = null): List<Task> {
        val where = mutableListOf("1=1")
        val args = mutableListOf<String>()
        if (!user.admin) {
            where += "t.assignee_id=?"
            args += user.id.toString()
        }
        if (id != null) {
            where += "t.id=?"
            args += id.toString()
        }
        if (filter != null) {
            where += if (filter.history) "t.status='DONE'" else "t.status<>'DONE'"
            filter.priority?.let { where += "t.priority=?"; args += it.name }
            filter.tag?.let {
                where += "EXISTS (SELECT 1 FROM task_tags x WHERE x.task_id=t.id AND x.tag=?)"
                args += it
            }
        }
        val sql = """SELECT t.id,t.title,t.description,t.priority,t.assignee_id,
            u.name,t.status,t.completed_at,group_concat(g.tag, ','),t.start_date,t.deadline
            FROM tasks t JOIN users u ON u.id=t.assignee_id
            LEFT JOIN task_tags g ON g.task_id=t.id
            WHERE ${where.joinToString(" AND ")} GROUP BY t.id
            ORDER BY t.completed_at DESC,t.id DESC"""
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { rows -> buildList {
            while (rows.moveToNext()) {
                val fields = TaskInput(rows.getString(1), rows.getString(2), Priority.valueOf(rows.getString(3)),
                    rows.getLong(4), parseTags(rows.getString(8).orEmpty()),
                    rows.getString(9)?.let(LocalDate::parse), rows.getString(10)?.let(LocalDate::parse))
                add(Task(rows.getLong(0), fields, rows.getString(5), Status.valueOf(rows.getString(6)),
                    if (rows.isNull(7)) null else rows.getLong(7)))
            }
        } }
    }

    /** Активные или завершённые задачи с пересечением двух фильтров. */
    fun tasks(user: User, filter: Filter) = query(user, filter = filter)

    /** Чужая и несуществующая карточки дают одинаковый результат. */
    fun task(user: User, id: Long) = query(user, id = id).singleOrNull()

    private fun TaskInput.values() = ContentValues().also {
        it.put("title", title.trim())
        it.put("description", description.trim())
        it.put("priority", priority.name)
        it.put("assignee_id", assigneeId)
        it.put("start_date", startDate?.toString())
        it.put("deadline", deadline?.toString())
    }

    private fun writeTags(db: SQLiteDatabase, id: Long, tags: List<String>) {
        tags.forEach { tag -> db.execSQL("INSERT INTO task_tags(task_id, tag) VALUES (?,?)", arrayOf<Any>(id, tag)) }
    }

    /** Сохраняет задачу и весь набор её тегов атомарно. */
    fun save(user: User, id: Long?, input: TaskInput): Long {
        require(user.admin) { "Требуются права администратора" }
        input.validate()
        val db = writableDatabase
        db.beginTransaction()
        try {
            require(executors(user).any { it.id == input.assigneeId }) { "Выберите исполнителя" }
            val key = if (id == null) db.insertOrThrow("tasks", null, input.values()) else {
                val args = arrayOf(id.toString())
                require(db.update("tasks", input.values(), "id=? AND status<>'DONE'", args) == 1) {
                    "Редактирование недоступно"
                }
                db.delete("task_tags", "task_id=?", args)
                id
            }
            writeTags(db, key, input.tags)
            db.setTransactionSuccessful()
            return key
        } finally {
            db.endTransaction()
        }
    }

    /** Только текущий исполнитель может начать или завершить задачу. */
    fun advance(user: User, task: Task) {
        require(!user.admin) { "Статус меняет только назначенный исполнитель" }
        val next = requireNotNull(task.status.next()) { "Задача уже завершена" }
        val values = ContentValues().apply {
            put("status", next.name)
            if (next == Status.DONE) put("completed_at", System.currentTimeMillis())
        }
        // Сверяем назначение и статус в самом UPDATE на случай изменения открытой карточки.
        val args = arrayOf(task.id.toString(), task.status.name, user.id.toString())
        require(writableDatabase.update("tasks", values, "id=? AND status=? AND assignee_id=?", args) == 1) {
            "Не удалось изменить статус. Откройте задачу заново."
        }
    }
}
