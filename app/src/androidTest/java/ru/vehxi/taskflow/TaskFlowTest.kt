package ru.vehxi.taskflow

import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.ListView
import android.widget.ScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Прогон через настоящий интерфейс и SQLite. Предназначен для учебного эмулятора. */
@RunWith(AndroidJUnit4::class)
class TaskFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    /** Снимки для документации включаются только аргументом инструментария screens=true. */
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screens") != "true") return
        device.waitForIdle()
        check(device.takeScreenshot(java.io.File(context.cacheDir, "$name.png")))
    }

    private fun launch() {
        val intent = Intent(context, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        instrumentation.startActivitySync(intent)
        find(By.text("Войти"))
        capture("login")
    }

    private fun find(selector: BySelector): UiObject2 {
        device.wait(Until.findObject(selector), 8000)?.let { return it }
        val scroll = device.findObject(By.clazz(ListView::class.java))
            ?: device.findObject(By.clazz(ScrollView::class.java))
        if (scroll != null) {
            for (direction in listOf(Direction.DOWN, Direction.UP)) {
                for (i in 0..5) {
                    val more = scroll.scroll(direction, 0.65f)
                    device.findObject(selector)?.let { return it }
                    if (!more) break
                }
            }
        }
        error("Нет элемента $selector")
    }

    private fun tap(text: String) = tap(By.text(text))

    private fun tap(selector: BySelector) {
        device.waitForIdle()
        find(selector).click()
        device.waitForIdle()
    }

    // У карточки, кнопки фильтра и пункта диалога может быть один текст.
    private fun choose(button: String, item: String) {
        tap(By.clazz(Button::class.java).text(button))
        tap(By.clazz(CheckedTextView::class.java).text(item))
        find(By.clazz(Button::class.java).text(item))
    }

    private fun fill(name: String, value: String) {
        find(By.clazz(EditText::class.java).desc(name)).text = value
        device.waitForIdle()
    }

    private fun login(name: String) {
        fill("Логин", name)
        fill("Пароль", "demo2026")
        tap("Войти")
        find(By.text("Задачи"))
        find(By.clazz(Button::class.java).text("Приоритет"))
        capture(if (name == "admin") "all" else "tasks")
    }

    private fun logout() {
        tap("Кабинет")
        find(By.text("Выйти"))
        capture(if (device.hasObject(By.text("Кабинет администратора"))) "admin" else "profile")
        tap("Выйти")
        find(By.text("Войти"))
    }

    private fun assertNoStatusActions() {
        assertFalse(device.hasObject(By.clazz(Button::class.java).text("Начать работу")))
        assertFalse(device.hasObject(By.clazz(Button::class.java).text("Завершить задачу")))
    }

    @Test fun taskLifecycle() {
        launch()
        login("admin")
        find(By.text("Доска"))
        val key = System.currentTimeMillis().toString().takeLast(8)
        val title = "Макет $key"
        tap("+  Создать")
        find(By.clazz(EditText::class.java).desc("Название"))
        capture("create")
        fill("Название", title)
        fill("Описание", "Проверить список")
        choose("Выбрать исполнителя", "Иван Воронов")
        choose("Средний", "Высокий")
        fill("Теги через запятую", "Дизайн, ui$key")
        tap("Создать задачу")
        find(By.text("Редактировать"))
        find(By.text("Иван Воронов"))
        assertNoStatusActions()
        capture("new")
        tap("Редактировать")
        find(By.text("Редактирование"))
        find(By.clazz(EditText::class.java).text(title))
        capture("edit")
        choose("Иван Воронов", "Анна Орлова")
        tap("Сохранить")
        find(By.text("Редактировать"))
        find(By.text("Анна Орлова"))
        assertNoStatusActions()
        capture("assigned")
        device.pressBack()
        find(By.text("Кабинет"))
        logout()
        login("anna")
        assertFalse(device.hasObject(By.text("+  Создать")))
        tap("Доска")
        find(By.textStartsWith("Новые  ·"))
        capture("board")
        tap("Список")
        find(By.textStartsWith("Мои активные"))
        choose("Приоритет", "Высокий")
        choose("Тег", "#ui$key")
        find(By.text(title))
        capture("filtered")
        tap("Доска")
        find(By.text("Новые  ·  1"))
        find(By.text("В работе  ·  0"))
        find(By.clazz(Button::class.java).text("#ui$key"))
        find(By.clazz(Button::class.java).text("Высокий"))
        tap(title)
        find(By.text("Начать работу"))
        assertFalse(device.hasObject(By.text("Редактировать")))
        tap("Начать работу")
        find(By.text("Завершить задачу"))
        find(By.text("В работе"))
        capture("active")
        device.pressBack()
        find(By.text("В работе  ·  1"))
        find(By.text("Новые  ·  0"))
        tap("Список")
        find(By.textStartsWith("Мои активные"))
        tap(title)
        tap("Завершить задачу")
        find(By.text("Кабинет"))
        tap("История")
        find(By.text(title))
        assertFalse(device.hasObject(By.text("Доска")))
        capture("history")
        tap(title)
        find(By.text("Дата завершения"))
        capture("done")
        assertNoStatusActions()
        device.pressBack()
        logout()
    }

    @Test fun invalidCredentials() {
        launch()
        tap("Войти")
        find(By.text("Заполните логин и пароль"))
        fill("Логин", "admin")
        fill("Пароль", "wrong")
        tap(By.desc("Показать пароль"))
        find(By.clazz(EditText::class.java).desc("Пароль").text("wrong"))
        tap(By.desc("Скрыть пароль"))
        find(By.desc("Показать пароль"))
        assertFalse(device.hasObject(By.text("wrong")))
        tap("Войти")
        find(By.text("Неверный логин или пароль"))
    }

    @Test fun missingAssigneeKeepsDraft() {
        launch()
        login("admin")
        tap("+  Создать")
        fill("Название", "Черновик")
        tap("Создать задачу")
        find(By.text("Выберите исполнителя"))
        capture("validation")
        choose("Выбрать исполнителя", "Анна Орлова")
        assertFalse(device.hasObject(By.text("Выберите исполнителя")))
        find(By.clazz(EditText::class.java).text("Черновик"))
        device.pressBack()
        find(By.text("Кабинет"))
        logout()
    }

    @Test fun migrationKeepsExistingRowsUndated() {
        SQLiteDatabase.create(null).use { sql ->
            sql.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY, title TEXT NOT NULL)")
            sql.execSQL("INSERT INTO tasks VALUES (1, 'Макет')")
            (context.applicationContext as TaskFlow).db.onUpgrade(sql, 1, 2)
            sql.rawQuery("SELECT title, start_date, deadline FROM tasks WHERE id=1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("Макет", it.getString(0))
                assertTrue(it.isNull(1) && it.isNull(2))
            }
        }
    }

    @Test fun overdueCardAndRescheduling() {
        val db = (context.applicationContext as TaskFlow).db
        val admin = requireNotNull(db.login("admin", "demo2026"))
        val anna = requireNotNull(db.login("anna", "demo2026"))
        val today = LocalDate.now()
        val input = TaskInput("Сверить расписание", "Сверить даты занятий с календарём.",
            Priority.HIGH, anna.id, listOf("кафедра"), today.minusDays(3), today.minusDays(1))
        val id = db.save(admin, null, input)
        assertEquals(input, db.task(anna, id)?.input)
        launch()
        login("anna")
        tap("Список")
        find(By.text("Просрочена"))
        capture("overdueList")
        tap(input.title)
        find(By.text("Просрочена · дедлайн " + today.minusDays(1).display()))
        capture("overdue")
        db.save(admin, id, input.copy(deadline = today))
        assertFalse(requireNotNull(db.task(anna, id)).isOverdue(today))
        device.pressBack()
        tap(input.title)
        find(By.text("Дедлайн"))
        assertFalse(device.hasObject(By.textStartsWith("Просрочена")))
        device.pressBack()
        logout()
        db.writableDatabase.delete("tasks", "id=?", arrayOf(id.toString()))
    }

    @Test fun accessAndExactTags() {
        val db = (context.applicationContext as TaskFlow).db
        val admin = requireNotNull(db.login("admin", "demo2026"))
        val anna = requireNotNull(db.login("anna", "demo2026"))
        val ivan = requireNotNull(db.login("ivan", "demo2026"))
        val tag = "lab" + System.nanoTime()
        val data = TaskInput("Проверка прав", "", Priority.HIGH, anna.id, listOf(tag, "дизайн"))
        val key = db.save(admin, null, data)
        val task = requireNotNull(db.task(anna, key))
        assertTrue(runCatching { db.advance(admin, task) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(task, db.task(admin, key))
        assertNull(db.task(ivan, key))
        assertTrue(runCatching { db.advance(ivan, task) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { db.save(anna, key, data) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(key, db.tasks(anna, Filter(false, Priority.HIGH, tag)).single().id)
        assertFalse(db.tasks(anna, Filter(false, Priority.LOW, tag)).any { it.id == key })
        assertFalse(db.tasks(anna, Filter(false, tag = "lab")).any { it.id == key })
        db.save(admin, key, data.copy(assigneeId = ivan.id, tags = listOf("макет")))
        assertNull(db.task(anna, key))
        assertTrue(runCatching { db.advance(anna, task) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(db.tasks(admin, Filter(false, tag = tag)).isEmpty())
        val assigned = requireNotNull(db.task(ivan, key))
        db.advance(ivan, assigned)
        assertTrue(runCatching { db.advance(ivan, assigned) }.exceptionOrNull() is IllegalArgumentException)
        val active = requireNotNull(db.task(ivan, key))
        assertEquals(Status.ACTIVE, active.status)
        assertTrue(runCatching { db.advance(admin, active) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(active, db.task(admin, key))
        db.advance(ivan, active)
        val done = db.tasks(ivan, Filter(true)).single { it.id == key }
        assertNotNull(done.completedAt)
        assertEquals(done, db.tasks(admin, Filter(true)).single { it.id == key })
        assertTrue(runCatching { db.advance(admin, done) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { db.save(admin, key, data) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(done, db.task(ivan, key))
    }
}
