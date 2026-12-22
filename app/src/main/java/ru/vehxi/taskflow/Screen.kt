package ru.vehxi.taskflow

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*
import kotlin.math.roundToInt

/** Сеанс хранится только до выхода или завершения процесса. */
class TaskFlow : Application() {
    val db by lazy { TaskDatabase(this) }
    var user: User? = null
}

private const val MATCH = -1
private const val WRAP = -2

/** Общие компоненты экрана, навигация и запуск запросов вне UI-потока. */
abstract class Screen : Activity() {
    protected val app get() = application as TaskFlow
    protected val user get() = requireNotNull(app.user)
    protected val ink = Color.rgb(32, 33, 35)
    protected val muted = Color.rgb(95, 96, 99)
    protected val line = Color.rgb(222, 222, 222)
    protected val soft = Color.rgb(238, 238, 238)
    protected val overdueInk = Color.rgb(153, 41, 50)
    protected val overdueFill = Color.rgb(255, 242, 242)
    protected val overdueLine = Color.rgb(234, 173, 176)
    private val scope = MainScope()
    protected lateinit var root: LinearLayout
    protected lateinit var body: LinearLayout
    protected lateinit var scroll: ScrollView
    private var primaryAction: Button? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (this !is LoginActivity && app.user == null) {
            signOut()
            return
        }
        root = column()
        if (Build.VERSION.SDK_INT >= 30) {
            // С Android 15 режим от края до края включён самой системой.
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 35) window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener { view, insets ->
                val space = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(space.left, space.top, space.right, space.bottom)
                insets
            }
        }
        body = column().apply { setPadding(dp(20), dp(18), dp(20), dp(32)) }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val frame = android.widget.FrameLayout(this)
        val maxWidth = if (this is LoginActivity) 480 else 660
        val width = if (resources.configuration.screenWidthDp > maxWidth) dp(maxWidth) else MATCH
        frame.addView(root, android.widget.FrameLayout.LayoutParams(width, MATCH, Gravity.CENTER_HORIZONTAL))
        setContentView(frame)
        setup(state)
    }

    /** Строит содержимое страницы после проверки сеанса. */
    protected abstract fun setup(state: Bundle?)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    protected fun signOut() {
        app.user = null
        startActivity(Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    protected fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    /** Кнопка блокируется на время операции, результат возвращается в основной поток. */
    protected fun <T> load(button: Button? = null, query: TaskDatabase.() -> T, show: (T) -> Unit): Job =
        scope.launch {
            val caption = button?.text
            button?.isEnabled = false
            button?.text = "Подождите…"
            try {
                val result = withContext(Dispatchers.IO) { app.db.query() }
                show(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                message(invalid.message ?: "Проверьте введённые данные")
            } catch (error: android.database.SQLException) {
                android.util.Log.e("TaskFlow", "Ошибка SQLite", error)
                message("Не удалось выполнить запрос. Повторите попытку.")
            } finally {
                button?.text = caption
                button?.isEnabled = true
            }
        }

    protected fun dp(size: Int) = (size * resources.displayMetrics.density).roundToInt()
    protected fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    protected fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

    /** Основная кнопка остаётся над клавиатурой, пока содержимое прокручивается. */
    protected fun setBottomAction(button: Button?) {
        primaryAction?.let { root.removeView(it) }
        primaryAction = button
        if (button != null) {
            root.addView(button, LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(20), dp(10), dp(20), dp(14))
            })
        }
    }

    protected fun LinearLayout.place(child: View, top: Int = 0, weight: Float = 0f, left: Int = 0) {
        val width = when {
            weight > 0f -> 0
            orientation == LinearLayout.VERTICAL -> MATCH
            else -> WRAP
        }
        addView(child, LinearLayout.LayoutParams(width, WRAP, weight).apply {
            topMargin = dp(top)
            marginStart = dp(left)
        })
    }

    protected fun label(value: String, size: Int = 15, bold: Boolean = false, color: Int = ink) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            includeFontPadding = false
            setLineSpacing(dp(2).toFloat(), 1f)
        }

    protected fun heading(value: String) = label(value, 30, true).apply {
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = -0.035f
    }

    protected fun brand() = row().apply {
        addView(ImageView(context).apply { setImageResource(R.drawable.taskflow) }, dp(30), dp(30))
        place(label("TaskFlow", 22, true).apply {
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = -0.035f
        }, left = 9)
    }

    protected fun panel(fill: Int = Color.WHITE, border: Int? = null, radius: Int = 10) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (border != null) setStroke(dp(1), border)
        }

    protected fun interactive(fill: Int, border: Int? = null) = RippleDrawable(
        ColorStateList.valueOf(if (fill == ink) 0x33FFFFFF else 0x18000000), panel(fill, border), null)

    protected fun action(title: String, primary: Boolean = true, click: (Button) -> Unit) =
        Button(this).apply {
            text = title
            textSize = 15f
            isAllCaps = false
            letterSpacing = 0f
            minWidth = 0
            minimumWidth = 0
            setTextColor(if (primary) Color.WHITE else ink)
            stateListAnimator = null
            background = interactive(if (primary) ink else soft)
            setPadding(dp(15), dp(10), dp(15), dp(10))
            minHeight = dp(50)
            setOnClickListener { click(this) }
        }

    protected fun back() {
        val b = action("‹   Назад", false) { finish() }.apply {
            background = interactive(Color.TRANSPARENT)
            setPadding(0, 0, dp(12), 0)
            setTextColor(muted)
            gravity = Gravity.CENTER_VERTICAL
        }
        body.place(row().apply { place(b) })
    }

    protected fun field(title: String, limit: Int, lines: Int = 1, trailing: View? = null): EditText {
        body.place(label(title, 14, true), 18)
        return EditText(this).apply {
            contentDescription = title
            textSize = 16f
            setTextColor(ink)
            setHintTextColor(muted)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = lines == 1
            if (lines > 1) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = lines
                gravity = Gravity.TOP
            }
            filters = arrayOf(InputFilter.LengthFilter(limit))
            minHeight = dp(52)
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = panel(border = Color.GRAY)
            setOnFocusChangeListener { _, focused ->
                background = panel(border = Color.GRAY).apply { if (focused) setStroke(dp(2), ink) }
            }
            if (trailing == null) {
                body.place(this, 7)
            } else {
                setPaddingRelative(dp(13), dp(13), dp(54), dp(13))
                val frame = FrameLayout(context)
                frame.addView(this, MATCH, WRAP)
                frame.addView(trailing, FrameLayout.LayoutParams(dp(48), dp(48),
                    Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = dp(2) })
                body.place(frame, 7)
            }
        }
    }

    protected fun choice(text: String, click: () -> Unit) = action(text, false) { click() }.apply {
        gravity = Gravity.CENTER_VERTICAL
        background = interactive(Color.WHITE, Color.GRAY)
        setSingleLine()
        ellipsize = TextUtils.TruncateAt.END
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.chevron, 0)
        compoundDrawablePadding = dp(5)
        setPadding(dp(12), dp(10), dp(10), dp(10))
        textSize = 14f
    }

    protected fun options(title: String, values: List<String>, index: Int, select: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(values.toTypedArray(), index) { dialog, item ->
                dialog.dismiss()
                select(item)
            }.setNegativeButton("Отмена", null).show()
    }
}
