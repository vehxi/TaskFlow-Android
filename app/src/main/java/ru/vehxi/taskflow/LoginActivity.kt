package ru.vehxi.taskflow

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton

/** Вход в локальный профиль по логину и паролю. */
class LoginActivity : Screen() {
    private lateinit var password: EditText
    private lateinit var eye: ImageButton

    private fun showPassword(visible: Boolean) {
        val start = password.selectionStart
        val end = password.selectionEnd
        password.transformationMethod = if (visible) null else PasswordTransformationMethod.getInstance()
        if (start >= 0 && end >= 0) password.setSelection(start, end)
        eye.setImageResource(if (visible) R.drawable.eye_off else R.drawable.eye)
        eye.contentDescription = if (visible) "Скрыть пароль" else "Показать пароль"
    }

    override fun onPause() {
        showPassword(false)
        super.onPause()
    }

    override fun setup(state: Bundle?) {
        body.place(brand(), 12)
        body.place(heading("Вход"), 32)
        val login = field("Логин", 50).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(state?.getString("login"))
        }
        eye = ImageButton(this).apply {
            background = interactive(android.graphics.Color.TRANSPARENT)
            setOnClickListener { showPassword(password.transformationMethod != null) }
        }
        password = field("Пароль", 72, trailing = eye).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        showPassword(false)
        val feedback = label("", 14, true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        body.place(feedback, 12)
        val enter = action("Войти") { button ->
            showPassword(false)
            val name = login.text.toString()
            val pass = password.text.toString()
            if (name.isBlank() || pass.isEmpty()) {
                feedback.text = "Заполните логин и пароль"
                feedback.visibility = View.VISIBLE
                return@action
            }
            feedback.visibility = View.GONE
            load(button, { login(name, pass) }) { account ->
                password.text.clear()
                if (account == null) {
                    feedback.text = "Неверный логин или пароль"
                    feedback.visibility = View.VISIBLE
                } else {
                    app.user = account
                    startActivity(Intent(this, HomeActivity::class.java))
                    finish()
                }
            }
        }
        password.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE && enter.isEnabled) enter.performClick() else false
        }
        body.place(enter, 24)
        body.place(column().apply {
            background = panel(soft)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            place(label("Профили на устройстве", 15, true))
            place(label("Администратор — admin\nИсполнители — anna и ivan\nОбщий пароль — demo2026", 14, color = muted)
                .apply { setLineSpacing(dp(5).toFloat(), 1f) }, 8)
        }, 24)
        loginField = login
    }

    private lateinit var loginField: android.widget.EditText

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("login", loginField.text.toString())
        super.onSaveInstanceState(outState)
    }
}
