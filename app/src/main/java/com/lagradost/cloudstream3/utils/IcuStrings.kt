package com.lagradost.cloudstream3.utils

import android.content.Context
import android.icu.text.MessageFormat
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources

/**
 * Formats an ICU MessageFormat string resource (`{count, plural, ...}`) on API 24+,
 * with a clean fallback for API 23 devices (`minSdk = 23`).
 */
fun Context.formatIcuString(@StringRes resId: Int, vararg args: Pair<String, Any>): String {
    val template = getString(resId)
    return formatIcuPattern(template, args.toMap())
}

fun formatIcuPattern(template: String, args: Map<String, Any>): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        return runCatching {
            MessageFormat.format(template, args)
        }.getOrElse { fallbackFormatIcu(template, args) }
    }
    return fallbackFormatIcu(template, args)
}

private fun fallbackFormatIcu(template: String, args: Map<String, Any>): String {
    val count = (args["count"] as? Number)?.toInt() ?: return template
    val match = Regex("\\{count,\\s*plural,\\s*(.*)\\}", RegexOption.DOT_MATCHES_ALL).find(template)
        ?: return template.replace("#", count.toString())
    val body = match.groupValues[1]
    val zero = Regex("=0\\s*\\{([^}]*)\\}").find(body)?.groupValues?.get(1)
    val one = Regex("one\\s*\\{([^}]*)\\}").find(body)?.groupValues?.get(1)
    val other = Regex("other\\s*\\{([^}]*)\\}").find(body)?.groupValues?.get(1)
    val chosen = when {
        count == 0 && zero != null -> zero
        count == 1 && one != null -> one
        else -> other ?: template
    }
    return chosen.replace("#", count.toString())
}

@Composable
fun icuStringResource(@StringRes id: Int, vararg args: Pair<String, Any>): String {
    val resources = LocalResources.current
    val argList = args.toList()
    return remember(resources, id, argList) {
        formatIcuPattern(resources.getString(id), argList.toMap())
    }
}
