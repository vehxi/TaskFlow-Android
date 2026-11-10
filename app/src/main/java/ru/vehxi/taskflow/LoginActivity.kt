package ru.vehxi.taskflow

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo

/** Вход в локальный профиль по логину и паролю. */
class LoginActivity : Screen() {
    override fun setup(state: Bundle?) {
        body.place(brand(), 12)
        body.place(heading("Вход в TaskFlow"), 48)
        val login = field("Логин", 50).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(state?.getString("login"))
        }
        val password = field("Пароль", 72).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        val feedback = label("", 14, true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        body.place(feedback, 12)
        val enter = action("Войти") { button ->
            val name = login.text.toString()
            val pass = password.text.toString()
            if (name.isBlank() || pass.isEmpty()) {
                feedback.text = "Заполните логин и пароль"
                feedback.visibility = View.VISIBLE
                return@action
            }
            button.text = "Входим…"
            load(button, { login(name, pass) }) { account ->
                button.text = "Войти"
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
        body.place(label("Учебные профили", 14, true), 30)
        body.place(label("Администратор — admin\nИсполнители — anna и ivan\nОбщий пароль — demo2026", 14, color = muted)
            .apply { setLineSpacing(dp(5).toFloat(), 1f) }, 8)
        loginField = login
    }

    private lateinit var loginField: android.widget.EditText

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("login", loginField.text.toString())
        super.onSaveInstanceState(outState)
    }
}
