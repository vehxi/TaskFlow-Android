package ru.vehxi.taskflow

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
    val assigneeId: Long, val tags: List<String>
) {
    /** Проверяет введённые данные до начала записи в SQL. */
    fun validate() {
        require(title.isNotBlank()) { "Введите название задачи" }
        require(title.length <= 120) { "В названии допустимо до 120 символов" }
        require(description.length <= 2000) { "В описании допустимо до 2000 символов" }
        require(tags.size <= 10 && tags.all { it.length in 1..30 && ',' !in it }) {
            "Укажите до 10 тегов длиной до 30 символов"
        }
    }
}

/** Убирает пустые значения и дубликаты с учётом кириллицы. */
fun parseTags(text: String): List<String> = text.split(',')
    .map { it.trim().trimStart('#').trim().lowercase() }
    .filter { it.isNotEmpty() }.distinct()

/** Представление для списка, истории и карточки. Время завершения хранится в миллисекундах. */
data class Task(
    val id: Long, val input: TaskInput, val assignee: String,
    val status: Status, val completedAt: Long?
)

/** Параметры отбора не влияют на права пользователя. */
data class Filter(val history: Boolean, val priority: Priority? = null, val tag: String? = null)
