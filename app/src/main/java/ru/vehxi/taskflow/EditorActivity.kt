package ru.vehxi.taskflow

import android.content.Intent
import android.os.Bundle
import android.widget.EditText

/** Единая форма создания и редактирования открытой задачи администратором. */
class EditorActivity : Screen() {
    private val id by lazy { intent.getLongExtra("id", -1).takeIf { it > 0 } }
    private lateinit var titleField: EditText
    private lateinit var description: EditText
    private lateinit var tags: EditText
    private var priority = Priority.NORMAL
    private var assignee: User? = null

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
        val assign = choice(assignee?.name ?: "Выбрать исполнителя") {}
        assign.setOnClickListener {
            options("Исполнитель", people.map { it.name }, people.indexOf(assignee)) { index ->
                assignee = people[index]
                assign.text = people[index].name
            }
        }
        body.place(assign, 7)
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
        tags = field("Теги через запятую", 340)
        tags.hint = "Например, сайт, дизайн"
        tags.setText(state?.getString("tags") ?: existing?.tags?.joinToString(", "))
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
                message("Выберите исполнителя")
                return@action
            }
            val fields = TaskInput(name, description.text.toString().trim(), priority,
                executor.id, parseTags(tags.text.toString()))
            load(button, { save(actor, id, fields) }) { key ->
                if (id == null) startActivity(Intent(this, TaskActivity::class.java).putExtra("id", key))
                finish()
            }
        })
    }

    override fun onSaveInstanceState(out: Bundle) {
        if (::tags.isInitialized) {
            out.putString("title", titleField.text.toString())
            out.putString("description", description.text.toString())
            out.putString("tags", tags.text.toString())
            out.putLong("person", assignee?.id ?: -1)
            out.putString("priority", priority.name)
        }
        super.onSaveInstanceState(out)
    }
}
