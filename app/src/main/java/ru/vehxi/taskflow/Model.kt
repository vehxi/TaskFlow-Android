package ru.vehxi.taskflow

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
fun LocalDate.display(): String = format(dateFormat)

/** Локальная учётная запись. Проверочные данные пароля остаются в БД. */
data class User(val id: Long, val name: String, val login: String, val admin: Boolean)

/** Порядок значений совпадает с порядком приоритетов в выпадающем списке. */
enum class Priority(val label: String) {
    HIGH("Высокий"), NORMAL("Средний"), LOW("Низкий")
}

/** Завершённые задачи доступны в истории без изменения статуса. */
enum class Status(val label: String) {
    NEW("Новая"), ACTIVE("В работе"), DONE("Выполнена");

    /** Возвращает единственный возможный следующий шаг. */
    fun next(): Status? = when (this) {
        NEW -> ACTIVE
        ACTIVE -> DONE
        DONE -> null
    }
}

/** Поля, которые администратор задаёт в редакторе. */
data class TaskInput(
    val title: String, val description: String, val priority: Priority,
    val assigneeId: Long, val tags: List<String>,
    val startDate: LocalDate? = LocalDate.now(), val deadline: LocalDate? = startDate
) {
    /** Проверяет введённые данные до начала записи в SQL. */
    fun validate() {
        require(title.isNotBlank()) { "Введите название задачи" }
        require(title.length <= 120) { "В названии допустимо до 120 символов" }
        require(description.length <= 2000) { "В описании допустимо до 2000 символов" }
        require((startDate == null) == (deadline == null)) { "Укажите обе даты" }
        require(startDate == null || deadline == null || deadline >= startDate) {
            "Дедлайн не может быть раньше даты начала"
        }
        tagError(tags)?.let { throw IllegalArgumentException(it) }
    }
}

/** Одни и те же ограничения для формы и записи в базу. */
fun tagError(tags: List<String>): String? = when {
    tags.size > 10 -> "Оставьте не больше 10 тегов"
    tags.any { it.length > 30 } -> "Сократите каждый тег до 30 символов"
    tags.any { it.isBlank() || ',' in it } -> "Разделите непустые теги запятыми"
    else -> null
}

/** Убирает пустые значения и дубликаты с учётом кириллицы. */
fun parseTags(text: String): List<String> = text.split(',')
    .map { it.trim().trimStart('#').trim().lowercase() }
    .filter { it.isNotEmpty() }.distinct()

/** Представление для списка, истории и карточки. Время завершения хранится в миллисекундах. */
data class Task(
    val id: Long, val input: TaskInput, val assignee: String,
    val status: Status, val completedAt: Long?
) {
    /** Дедлайн включителен. Просрочка не меняет статус в базе. */
    fun isOverdue(today: LocalDate = LocalDate.now()): Boolean =
        status != Status.DONE && input.deadline?.isBefore(today) == true
}

/** Параметры отбора не влияют на права пользователя. */
data class Filter(val history: Boolean, val priority: Priority? = null, val tag: String? = null)
