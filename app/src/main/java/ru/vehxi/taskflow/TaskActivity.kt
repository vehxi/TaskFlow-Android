package ru.vehxi.taskflow

import android.content.Intent
import android.os.Bundle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job

/** Преобразует момент завершения в дату часового пояса устройства. */
fun displayDate(milliseconds: Long): String = Instant.ofEpochMilli(milliseconds)
    .atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru")))

/** Читает карточку заново при возвращении из редактора. */
class TaskActivity : Screen() {
    private val id by lazy { intent.getLongExtra("id", -1) }
    private var reading: Job? = null

    override fun setup(state: Bundle?) {
        back()
    }

    override fun onResume() {
        super.onResume()
        if (app.user != null) refresh()
    }

    private fun refresh() {
        val actor = user
        reading?.cancel()
        reading = load(query = { task(actor, id) }) { task ->
            if (task == null) {
                message("Задача недоступна")
                finish()
                return@load
            }
            body.removeAllViews()
            back()
            body.place(heading(task.input.title), 12)
            body.place(label(task.status.label, 16, true), 14)
            if (task.input.description.isNotBlank()) {
                body.place(label(task.input.description, 16).apply { setLineSpacing(dp(5).toFloat(), 1f) }, 20)
            }
            detail("Исполнитель", task.assignee)
            detail("Приоритет", task.input.priority.label)
            detail("Дата начала", task.input.startDate?.display() ?: "Не указана")
            if (task.isOverdue()) {
                body.place(label("Просрочена · дедлайн ${task.input.deadline?.display()}", 15, true, overdueInk).apply {
                    background = panel(overdueFill, overdueLine)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }, 19)
            } else {
                detail("Дедлайн", task.input.deadline?.display() ?: "Не указан")
            }
            detail("Теги", task.input.tags.joinToString("  ") { "#$it" }.ifEmpty { "Без тегов" })
            task.completedAt?.let { detail("Дата завершения", displayDate(it)) }
            if (task.status == Status.DONE) {
                setBottomAction(null)
                return@load
            }
            if (actor.admin) {
                setBottomAction(action("Редактировать") {
                    startActivity(Intent(this, EditorActivity::class.java).putExtra("id", id))
                })
                return@load
            }
            val caption = if (task.status == Status.NEW) "Начать работу" else "Завершить задачу"
            setBottomAction(action(caption) { button ->
                load(button, { advance(actor, task) }) {
                    if (task.status == Status.ACTIVE) {
                        message("Задача перенесена в историю")
                        finish()
                    } else refresh()
                }
            })
        }
    }

    private fun detail(title: String, value: String) {
        body.place(label(title, 13, color = muted), 19)
        body.place(label(value, 16, true), 5)
    }
}
