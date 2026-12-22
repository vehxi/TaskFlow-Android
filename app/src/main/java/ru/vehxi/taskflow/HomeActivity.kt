package ru.vehxi.taskflow

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import kotlinx.coroutines.Job

/** Список и доска открытых задач, история и личный кабинет. */
class HomeActivity : Screen() {
    private enum class Tab(val title: String, val icon: Int) {
        TASKS("Задачи", R.drawable.list), HISTORY("История", R.drawable.history), PROFILE("Кабинет", R.drawable.person)
    }

    private var tab = Tab.TASKS
    private var priority: Priority? = null
    private var tag: String? = null
    private var board = false
    private val viewKey get() = "board_${user.id}"
    private lateinit var navigation: LinearLayout
    private var loading: Job? = null

    override fun setup(state: Bundle?) {
        tab = state?.getString("tab")?.let(Tab::valueOf) ?: Tab.TASKS
        priority = state?.getString("priority")?.let(Priority::valueOf)
        tag = state?.getString("tag")
        board = getPreferences(MODE_PRIVATE).getBoolean(viewKey, false)
        navigation = row().apply {
            setBackgroundColor(Color.WHITE)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        root.addView(View(this).apply { setBackgroundColor(line) }, -1, dp(1))
        root.place(navigation)
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("tab", tab.name)
        out.putString("priority", priority?.name)
        out.putString("tag", tag)
        super.onSaveInstanceState(out)
    }

    override fun onResume() {
        super.onResume()
        if (app.user != null) render()
    }

    private fun render(resetScroll: Boolean = false) {
        loading?.cancel()
        if (resetScroll) scroll.scrollTo(0, 0)
        navigation.removeAllViews()
        for (item in Tab.entries) {
            val current = item == tab
            val link = label(item.title, 13, true, if (current) ink else muted).apply {
                isSelected = current
                gravity = Gravity.CENTER
                setCompoundDrawablesWithIntrinsicBounds(0, item.icon, 0, 0)
                compoundDrawablePadding = dp(4)
                compoundDrawableTintList = android.content.res.ColorStateList.valueOf(currentTextColor)
                setPadding(0, dp(9), 0, dp(9))
                background = interactive(if (current) soft else Color.TRANSPARENT)
                setOnClickListener {
                    if (tab != item) {
                        tab = item
                        priority = null
                        tag = null
                        render(true)
                    }
                }
            }
            navigation.place(link, weight = 1f)
        }
        body.removeAllViews()
        body.place(brand())
        if (tab == Tab.PROFILE) {
            profile()
            return
        }

        val header = if (stackControls) column() else row()
        header.place(heading(tab.title), weight = if (stackControls) 0f else 1f)
        if (user.admin && tab == Tab.TASKS) {
            header.place(action("+  Создать") { startActivity(Intent(this, EditorActivity::class.java)) },
                top = if (stackControls) 12 else 0)
        }
        body.place(header, 24)
        val history = tab == Tab.HISTORY
        if (!history) body.place(viewSwitcher(), 16)
        val filter = Filter(history, priority, tag)
        val actor = user
        loading = load(query = {
            val all = tasks(actor, Filter(history))
            val tags = all.flatMap { it.input.tags }.distinct().sorted()
            val shown = if (filter.priority == null && filter.tag == null) all else tasks(actor, filter)
            tags to shown
        }) { (tags, shown) ->
            filters(tags)
            if (board && !history && shown.isNotEmpty()) {
                body.place(taskBoard(shown), 22)
                return@load
            }
            val group = if (history) "Завершено" else if (user.admin) "Все активные" else "Мои активные"
            body.place(label("$group   ·   ${shown.size}", 14, true, muted), 24)
            if (shown.isEmpty()) {
                val filtered = priority != null || tag != null
                val text = when {
                    filtered -> "Таких задач нет"
                    history -> "Выполненных задач пока нет"
                    else -> "Открытых задач пока нет"
                }
                body.place(label(text, 18, true), 28)
                if (filtered) body.place(action("Сбросить фильтры", false) {
                    priority = null
                    tag = null
                    render(true)
                }, 12)
            }
            shown.forEach { task -> body.place(taskRow(task), 12) }
        }
    }

    private fun viewSwitcher() = row().apply {
        background = panel(soft)
        setPadding(dp(3), dp(3), dp(3), dp(3))
        for ((useBoard, caption) in listOf(false to "Список", true to "Доска")) {
            val selected = board == useBoard
            val button = action(caption, selected) {
                if (board != useBoard) {
                    board = useBoard
                    getPreferences(MODE_PRIVATE).edit().putBoolean(viewKey, board).apply()
                    render(true)
                }
            }.apply {
                isSelected = selected
                textSize = 14f
                minHeight = dp(48)
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
            place(button, weight = 1f)
        }
    }

    /** Доска группирует тот же результат фильтрации, что и список. */
    private fun taskBoard(tasks: List<Task>): View {
        val lanes = if (stackControls) column() else row().apply { gravity = Gravity.TOP }
        for (status in listOf(Status.NEW, Status.ACTIVE)) {
            val items = tasks.filter { it.status == status }
            val lane = column().apply {
                val title = if (status == Status.NEW) "Новые" else status.label
                place(label("$title  ·  ${items.size}", 14, true), 2)
                if (items.isEmpty()) place(label("Нет задач", 13, color = muted), 14)
                for (task in items) place(taskRow(task, compact = true), 10)
            }
            val second = status == Status.ACTIVE
            lanes.place(lane, weight = if (stackControls) 0f else 1f,
                top = if (second && stackControls) 20 else 0,
                left = if (second && !stackControls) 12 else 0)
        }
        return lanes
    }

    // На узком экране и при крупном шрифте оставляем под каждую подпись целую строку.
    private val stackControls: Boolean
        get() = resources.configuration.run { screenWidthDp / fontScale < 350 }

    private fun filters(tags: List<String>) {
        val controls = if (stackControls) column() else row()
        val weight = if (stackControls) 0f else 1f
        val priorities = listOf("Все приоритеты") + Priority.entries.map { it.label }
        controls.place(choice(priority?.label ?: "Приоритет") {
            options("Приоритет", priorities,
                priority?.let { it.ordinal + 1 } ?: 0) { i ->
                priority = Priority.entries.getOrNull(i - 1)
                render(true)
            }
        }, weight = weight)
        controls.place(choice(tag?.let { "#$it" } ?: "Тег") {
            options("Тег", listOf("Все теги") + tags.map { "#$it" }, tags.indexOf(tag) + 1) { i ->
                tag = tags.getOrNull(i - 1)
                render(true)
            }
        }, weight = weight, left = if (stackControls) 0 else 10, top = if (stackControls) 10 else 0)
        body.place(controls, 18)
    }

    private fun taskRow(task: Task, compact: Boolean = false): View = column().apply {
        val overdue = task.isOverdue()
        background = if (overdue) interactive(overdueFill, overdueLine) else interactive(Color.WHITE, line)
        val inset = dp(if (compact) 12 else 16)
        setPadding(inset, dp(15), inset, dp(15))
        val top = row()
        val mark = when (task.status) {
            Status.NEW -> "○"
            Status.ACTIVE -> "◐"
            Status.DONE -> "✓"
        }
        if (!compact) top.place(label("$mark  ${task.status.label}", 13, true), weight = 1f)
        val priority = task.input.priority
        val (tint, fill) = when (priority) {
            Priority.LOW -> 0xFF246346.toInt() to 0xFFDDF3E6.toInt()
            Priority.NORMAL -> 0xFF83500C.toInt() to 0xFFFFEDC6.toInt()
            Priority.HIGH -> 0xFF9E3038.toInt() to 0xFFFFE0E2.toInt()
        }
        top.place(label(priority.label, 12, true, tint).apply {
            contentDescription = "Приоритет: ${priority.label}"
            background = panel(fill, radius = 5)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        })
        place(top)
        val title = row()
        title.place(label(task.input.title, if (compact) 16 else 18, true).apply {
            maxLines = if (compact) 4 else 2
            ellipsize = TextUtils.TruncateAt.END
        }, weight = 1f)
        if (!compact) title.place(ImageView(context).apply { setImageResource(R.drawable.arrow) }, left = 6)
        place(title, 10)
        if (overdue) place(label("Просрочена", 13, true, overdueInk), 8)
        val start = task.input.startDate
        val end = task.input.deadline
        if (start != null && end != null) {
            val period = if (compact) "С ${start.display()}\nДо ${end.display()}"
                else "С ${start.display()} до ${end.display()}"
            place(label(period, 13, true, if (overdue) overdueInk else muted), if (overdue) 3 else 8)
        } else {
            place(label("Сроки не указаны", 13, color = muted), 8)
        }
        val details = listOfNotNull(
            if (user.admin) task.assignee else null,
            task.completedAt?.let(::displayDate),
            task.input.tags.takeIf { it.isNotEmpty() }?.joinToString("  ") { "#$it" }
        )
        if (details.isNotEmpty()) place(label(details.joinToString("   ·   "), 13, color = muted).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }, 9)
        setOnClickListener {
            startActivity(Intent(this@HomeActivity, TaskActivity::class.java).putExtra("id", task.id))
        }
    }

    private fun profile() {
        body.place(heading(if (user.admin) "Кабинет администратора" else "Личный кабинет"), 30)
        body.place(label(user.name, 22, true), 26)
        body.place(label(if (user.admin) "Администратор" else "Исполнитель", color = muted), 6)
        body.place(label("Логин", 13, color = muted), 22)
        body.place(label(user.login, 17, true), 5)
        if (user.admin) {
            body.place(action("Создать задачу") { startActivity(Intent(this, EditorActivity::class.java)) }, 28)
            body.place(label("Чтобы изменить задачу или назначить другого исполнителя, откройте её в списке задач.", 14, color = muted), 12)
        }
        body.place(action("Выйти", false) { signOut() }, 24)
    }
}
