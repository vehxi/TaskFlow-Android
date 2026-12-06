package ru.vehxi.taskflow

import android.content.Intent
import android.widget.EditText
import android.widget.ScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Прогон через настоящий интерфейс и SQLite. Предназначен для учебного эмулятора. */
@RunWith(AndroidJUnit4::class)
class TaskFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    private fun launch() {
        val intent = Intent(context, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        find(By.text("Войти"))
    }

    private fun find(selector: BySelector): UiObject2 {
        device.wait(Until.findObject(selector), 2500)?.let { return it }
        val scroll = device.findObject(By.clazz(ScrollView::class.java))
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

    private fun tap(text: String) {
        device.waitForIdle()
        find(By.text(text)).click()
        device.waitForIdle()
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
    }

    private fun logout() {
        tap("Кабинет")
        tap("Выйти")
        find(By.text("Войти"))
    }

    @Test fun taskLifecycle() {
        launch()
        login("admin")
        val key = System.currentTimeMillis().toString().takeLast(8)
        val title = "Макет $key"
        tap("+  Создать")
        fill("Название", title)
        fill("Описание", "Проверить список")
        tap("Выбрать исполнителя")
        tap("Иван Воронов")
        tap("Средний")
        tap("Высокий")
        fill("Теги через запятую", "Дизайн, ui$key")
        tap("Создать задачу")
        find(By.text("Начать работу"))
        find(By.text("Иван Воронов"))
        tap("Редактировать")
        find(By.text("Редактирование"))
        find(By.text("Иван Воронов").clazz(android.widget.Button::class.java)).click()
        tap("Анна Орлова")
        tap("Сохранить")
        find(By.text("Начать работу"))
        find(By.text("Анна Орлова"))
        device.pressBack()
        find(By.text("Кабинет"))
        logout()
        login("anna")
        assertFalse(device.hasObject(By.text("+  Создать")))
        tap("Приоритет")
        tap("Высокий")
        tap("Тег")
        tap("#ui$key")
        find(By.text("#ui$key").clazz(android.widget.Button::class.java))
        tap(title)
        find(By.text("Начать работу"))
        assertFalse(device.hasObject(By.text("Редактировать")))
        tap("Начать работу")
        tap("Завершить задачу")
        find(By.text("Кабинет"))
        tap("История")
        tap(title)
        find(By.text("Дата завершения"))
        assertFalse(device.hasObject(By.text("Завершить задачу")))
        device.pressBack()
        logout()
    }

    @Test fun invalidCredentials() {
        launch()
        fill("Логин", "admin")
        fill("Пароль", "wrong")
        tap("Войти")
        find(By.text("Неверный логин или пароль"))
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
        assertNull(db.task(ivan, key))
        assertTrue(runCatching { db.advance(ivan, task) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { db.save(anna, key, data) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(key, db.tasks(anna, Filter(false, Priority.HIGH, tag)).single().id)
        assertFalse(db.tasks(anna, Filter(false, Priority.LOW, tag)).any { it.id == key })
        assertFalse(db.tasks(anna, Filter(false, tag = "lab")).any { it.id == key })
        db.save(admin, key, data.copy(assigneeId = ivan.id, tags = listOf("макет")))
        assertNull(db.task(anna, key))
        assertTrue(db.tasks(admin, Filter(false, tag = tag)).isEmpty())
        db.advance(ivan, requireNotNull(db.task(ivan, key)))
        db.advance(ivan, requireNotNull(db.task(ivan, key)))
        assertTrue(db.tasks(ivan, Filter(true)).any { it.id == key && it.completedAt != null })
    }
}
