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

/** Список открытых задач, история и личный кабинет текущего пользователя. */
class HomeActivity : Screen() {
    private enum class Tab(val title: String, val icon: Int) {
        TASKS("Задачи", R.drawable.list), HISTORY("История", R.drawable.history), PROFILE("Кабинет", R.drawable.person)
    }

    private var tab = Tab.TASKS
    private var priority: Priority? = null
    private var tag: String? = null
    private lateinit var navigation: LinearLayout
    private var loading: Job? = null

    override fun setup(state: Bundle?) {
        tab = state?.getString("tab")?.let(Tab::valueOf) ?: Tab.TASKS
        priority = state?.getString("priority")?.let(Priority::valueOf)
        tag = state?.getString("tag")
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

        val header = row()
        header.place(heading(tab.title), weight = 1f)
        if (user.admin && tab == Tab.TASKS) {
            header.place(action("+  Создать") { startActivity(Intent(this, EditorActivity::class.java)) })
        }
        body.place(header, 24)
        val history = tab == Tab.HISTORY
        val filter = Filter(history, priority, tag)
        val actor = user
        loading = load(query = {
            val all = tasks(actor, Filter(history))
            val tags = all.flatMap { it.input.tags }.distinct().sorted()
            val shown = if (filter.priority == null && filter.tag == null) all else tasks(actor, filter)
            tags to shown
        }) { (tags, shown) ->
            filters(tags)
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

    private fun filters(tags: List<String>) {
        val controls = row()
        val priorities = listOf("Все приоритеты") + Priority.entries.map { it.label }
        controls.place(choice(priority?.label ?: "Приоритет") {
            options("Приоритет", priorities,
                priority?.let { it.ordinal + 1 } ?: 0) { i ->
                priority = Priority.entries.getOrNull(i - 1)
                render(true)
            }
        }, weight = 1f)
        controls.place(choice(tag?.let { "#$it" } ?: "Тег") {
            options("Тег", listOf("Все теги") + tags.map { "#$it" }, tags.indexOf(tag) + 1) { i ->
                tag = tags.getOrNull(i - 1)
                render(true)
            }
        }, weight = 1f, left = 10)
        body.place(controls, 18)
    }

    private fun taskRow(task: Task): View = column().apply {
        background = interactive(Color.WHITE, line)
        setPadding(dp(16), dp(15), dp(16), dp(15))
        val top = row()
        val mark = when (task.status) {
            Status.NEW -> "○"
            Status.ACTIVE -> "◐"
            Status.DONE -> "✓"
        }
        top.place(label("$mark  ${task.status.label}", 13, true), weight = 1f)
        top.place(label(task.input.priority.label, 12, true, muted).apply {
            background = panel(soft, radius = 5)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        })
        place(top)
        val title = row()
        title.place(label(task.input.title, 18, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }, weight = 1f)
        title.place(ImageView(context).apply { setImageResource(R.drawable.arrow) }, left = 6)
        place(title, 10)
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
