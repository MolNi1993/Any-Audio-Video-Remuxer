package de.streamschnitt.app.core

import android.content.Context
import androidx.annotation.StringRes

/** A user-visible text that is resolved in the current UI language only when it is shown. */
class UserMessage(@StringRes val res: Int, vararg args: Any) {
    val args: List<Any> = args.toList()
    fun text(context: Context): String = context.getString(res, *args.map { it.toString() }.toTypedArray())
    override fun toString(): String = "msg#$res" + if (args.isEmpty()) "" else args.joinToString(prefix = "(", postfix = ")")
}

/** Error with one or more localizable messages. */
class LocalizedException(val messages: List<UserMessage>, cause: Throwable? = null) :
    IllegalArgumentException(messages.joinToString("; "), cause) {
    constructor(@StringRes res: Int, vararg args: Any) : this(listOf(UserMessage(res, *args)))
    fun text(context: Context): String = messages.joinToString("\n") { it.text(context) }
}

/** Localized text for any exception, with a technical fallback. */
fun Throwable.userText(context: Context): String = when (this) {
    is LocalizedException -> text(context)
    else -> message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
}
