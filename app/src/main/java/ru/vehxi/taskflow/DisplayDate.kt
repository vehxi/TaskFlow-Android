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
