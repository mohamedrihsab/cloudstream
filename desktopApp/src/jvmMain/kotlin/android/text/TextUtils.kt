@file:Suppress("unused", "UNUSED_PARAMETER")

package android.text

object TextUtils {
    @JvmStatic
    fun isEmpty(str: CharSequence?): Boolean = str == null || str.isEmpty()

    @JvmStatic
    fun isDigitsOnly(str: CharSequence?): Boolean = !str.isNullOrEmpty() && str.all { it.isDigit() }

    @JvmStatic
    fun equals(a: CharSequence?, b: CharSequence?): Boolean =
        if (a === b) true else if (a == null || b == null) false else a.toString() == b.toString()

    @JvmStatic
    fun join(delimiter: CharSequence, tokens: Iterable<*>): String = tokens.joinToString(delimiter)

    @JvmStatic
    fun join(delimiter: CharSequence, tokens: Array<*>): String = tokens.joinToString(delimiter)

    @JvmStatic
    fun htmlEncode(s: String): String = Html.escapeHtml(s)
}
