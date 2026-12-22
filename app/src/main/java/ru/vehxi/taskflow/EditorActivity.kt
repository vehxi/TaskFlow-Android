package ru.vehxi.taskflow

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import java.time.LocalDate
import java.time.ZoneId

/** Единая форма создания и редактирования открытой задачи администратором. */
class EditorActivity : Screen() {
    private val id by lazy { intent.getLongExtra("id", -1).takeIf { it > 0 } }
    private lateinit var titleField: EditText
    private lateinit var description: EditText
    private lateinit var tags: EditText
    private var priority = Priority.NORMAL
    private var assignee: User? = null
    private var startDate: LocalDate? = null
    private var deadline: LocalDate? = null

    override fun setup(state: Bundle?) {
        val actor = user
        if (!actor.admin) {
            finish()
            return
        }
        back()
        body.place(heading(if (id == null) "Новая задача" else "Редактирование"), 10)
        load(query = { executors(actor) to id?.let { task(actor, it) } }) { (people, task) ->
            if (id != null && (task == null || task.status == Status.DONE)) {
                message("Редактирование недоступно")
                finish()
            } else form(people, task?.input, state)
        }
    }

    private fun form(people: List<User>, existing: TaskInput?, state: Bundle?) {
        titleField = field("Название", 120)
        titleField.setText(state?.getString("title") ?: existing?.title)
        description = field("Описание", 2000, 3)
        description.setText(state?.getString("description") ?: existing?.description)
        val personId = state?.getLong("person") ?: existing?.assigneeId
        assignee = people.find { it.id == personId }
        body.place(label("Исполнитель", 14, true), 18)
        val missingAssignee = label("Выберите исполнителя", 14, true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        val assign = choice(assignee?.name ?: "Выбрать исполнителя") {}
        assign.setOnClickListener {
            options("Исполнитель", people.map { it.name }, people.indexOf(assignee)) { index ->
                assignee = people[index]
                assign.text = people[index].name
                missingAssignee.visibility = View.GONE
            }
        }
        body.place(assign, 7)
        body.place(missingAssignee, 6)
        priority = state?.getString("priority")?.let(Priority::valueOf) ?: existing?.priority ?: Priority.NORMAL
        body.place(label("Приоритет", 14, true), 18)
        val choosePriority = choice(priority.label) {}
        choosePriority.setOnClickListener {
            options("Приоритет", Priority.entries.map { it.label }, priority.ordinal) { index ->
                priority = Priority.entries[index]
                choosePriority.text = priority.label
            }
        }
        body.place(choosePriority, 7)
        startDate = state?.getString("startDate")?.let(LocalDate::parse)
            ?: if (existing == null) LocalDate.now() else existing.startDate
        deadline = state?.getString("deadline")?.let(LocalDate::parse) ?: existing?.deadline ?: startDate
        dateFields()
        tags = field("Теги через запятую", 340)
        tags.hint = "сайт, дизайн"
        tags.setText(state?.getString("tags") ?: existing?.tags?.joinToString(", "))
        body.place(label("До 10 тегов, каждый до 30 символов", 13, color = muted), 6)
        setBottomAction(action(if (id == null) "Создать задачу" else "Сохранить") { button ->
            val actor = user
            val name = titleField.text.toString().trim()
            if (name.isBlank()) {
                titleField.error = "Введите название задачи"
                titleField.requestFocus()
                return@action
            }
            val executor = assignee
            if (executor == null) {
                missingAssignee.visibility = View.VISIBLE
                assign.post { scroll.smoothScrollTo(0, assign.top - dp(36)) }
                return@action
            }
            val parsedTags = parseTags(tags.text.toString())
            tagError(parsedTags)?.let {
                tags.requestFocus()
                tags.error = it
                return@action
            }
            val fields = TaskInput(name, description.text.toString().trim(), priority,
                executor.id, parsedTags, startDate, deadline)
            load(button, { save(actor, id, fields) }) { key ->
                if (id == null) startActivity(Intent(this, TaskActivity::class.java).putExtra("id", key))
                finish()
            }
        })
    }

    private fun dateFields() {
        val stacked = resources.configuration.run { screenWidthDp / fontScale < 350 }
        val fields = if (stacked) column() else row()
        val start = choice("") {}
        val end = choice("") {}
        fun refreshDates() {
            start.text = startDate?.display() ?: "Выбрать"
            end.text = deadline?.display() ?: "Выбрать"
            start.contentDescription = "Дата начала, ${start.text}"
            end.contentDescription = "Дедлайн, ${end.text}"
        }
        start.setOnClickListener {
            pickDate(startDate ?: LocalDate.now()) { date ->
                startDate = date
                deadline = deadline?.coerceAtLeast(date) ?: date
                refreshDates()
            }
        }
        end.setOnClickListener {
            pickDate(deadline ?: LocalDate.now(), startDate) { date ->
                deadline = date
                if (startDate == null) startDate = minOf(LocalDate.now(), date)
                refreshDates()
            }
        }
        refreshDates()
        val weight = if (stacked) 0f else 1f
        fields.place(column().apply {
            place(label("Дата начала", 14, true))
            place(start, 7)
        }, weight = weight)
        fields.place(column().apply {
            place(label("Дедлайн", 14, true))
            place(end, 7)
        }, weight = weight, left = if (stacked) 0 else 10, top = if (stacked) 14 else 0)
        body.place(fields, 18)
    }

    private fun pickDate(initial: LocalDate, minimum: LocalDate? = null, select: (LocalDate) -> Unit) {
        val dialog = DatePickerDialog(this, { _, year, month, day ->
            select(LocalDate.of(year, month + 1, day))
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        if (minimum != null) {
            dialog.datePicker.minDate = minimum.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        dialog.show()
    }

    override fun onSaveInstanceState(out: Bundle) {
        if (::tags.isInitialized) {
            out.putString("title", titleField.text.toString())
            out.putString("description", description.text.toString())
            out.putString("tags", tags.text.toString())
            out.putLong("person", assignee?.id ?: -1)
            out.putString("priority", priority.name)
            out.putString("startDate", startDate?.toString())
            out.putString("deadline", deadline?.toString())
        }
        super.onSaveInstanceState(out)
    }
}
