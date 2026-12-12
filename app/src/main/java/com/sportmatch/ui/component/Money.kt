package com.sportmatch.ui.component

fun formatAmount(value: Double, currency: String): String {
    val text = if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(value)
    return "$text $currency".trim()
}

/** Показывает имя человека; если в имени хранится email, оставляет часть до «@». */
fun displayPersonName(raw: String?): String {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return "Игрок"
    return if ('@' in value) value.substringBefore('@').ifBlank { "Игрок" } else value
}
