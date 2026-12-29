@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics

object Color {
    const val BLACK = 0xFF000000.toInt()
    const val DKGRAY = 0xFF444444.toInt()
    const val GRAY = 0xFF888888.toInt()
    const val LTGRAY = 0xFFCCCCCC.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val RED = 0xFFFF0000.toInt()
    const val GREEN = 0xFF00FF00.toInt()
    const val BLUE = 0xFF0000FF.toInt()
    const val YELLOW = 0xFFFFFF00.toInt()
    const val CYAN = 0xFF00FFFF.toInt()
    const val MAGENTA = 0xFFFF00FF.toInt()
    const val TRANSPARENT = 0

    @JvmStatic fun alpha(color: Int): Int = (color ushr 24) and 0xFF
    @JvmStatic fun red(color: Int): Int = (color ushr 16) and 0xFF
    @JvmStatic fun green(color: Int): Int = (color ushr 8) and 0xFF
    @JvmStatic fun blue(color: Int): Int = color and 0xFF
    @JvmStatic fun rgb(red: Int, green: Int, blue: Int): Int = argb(255, red, green, blue)
    @JvmStatic fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xFF) shl 24) or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    @JvmStatic
    fun parseColor(colorString: String): Int {
        val s = colorString.trim()
        if (s.startsWith("#")) {
            val hex = s.substring(1)
            return when (hex.length) {
                6 -> (0xFF000000L or hex.toLong(16)).toInt()
                8 -> hex.toLong(16).toInt()
                3 -> {
                    val r = "${hex[0]}${hex[0]}".toInt(16)
                    val g = "${hex[1]}${hex[1]}".toInt(16)
                    val b = "${hex[2]}${hex[2]}".toInt(16)
                    rgb(r, g, b)
                }
                else -> throw IllegalArgumentException("Unknown color: $colorString")
            }
        }
        return when (s.lowercase()) {
            "black" -> BLACK
            "darkgray", "darkgrey" -> DKGRAY
            "gray", "grey" -> GRAY
            "lightgray", "lightgrey" -> LTGRAY
            "white" -> WHITE
            "red" -> RED
            "green" -> GREEN
            "blue" -> BLUE
            "yellow" -> YELLOW
            "cyan" -> CYAN
            "magenta" -> MAGENTA
            "transparent" -> TRANSPARENT
            else -> throw IllegalArgumentException("Unknown color: $colorString")
        }
    }
}
