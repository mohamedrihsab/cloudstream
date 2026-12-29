@file:Suppress("unused", "UNUSED_PARAMETER")

package android.view

import android.content.Context

open class KeyEvent(val action: Int = 0, val keyCode: Int = 0) {
    companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1
    }
}

open class MotionEvent(val action: Int = 0, val x: Float = 0f, val y: Float = 0f) {
    companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1
        const val ACTION_MOVE = 2
    }
}

open class View(open val context: Context? = null) {
    open var visibility: Int = VISIBLE
    open var isEnabled: Boolean = true
    open var isFocusable: Boolean = false
    open var id: Int = NO_ID
    open var tag: Any? = null

    open fun setOnClickListener(l: OnClickListener?) = Unit
    open fun setOnLongClickListener(l: OnLongClickListener?) = Unit
    open fun setOnKeyListener(l: OnKeyListener?) = Unit
    open fun setOnFocusChangeListener(l: OnFocusChangeListener?) = Unit
    open fun setOnTouchListener(l: OnTouchListener?) = Unit
    open fun requestFocus(): Boolean = false
    open fun <T : View> findViewById(id: Int): T? = null

    interface OnClickListener {
        fun onClick(v: View?)
    }

    interface OnLongClickListener {
        fun onLongClick(v: View?): Boolean
    }

    interface OnKeyListener {
        fun onKey(v: View?, keyCode: Int, event: KeyEvent?): Boolean
    }

    interface OnFocusChangeListener {
        fun onFocusChange(v: View?, hasFocus: Boolean)
    }

    interface OnTouchListener {
        fun onTouch(v: View?, event: MotionEvent?): Boolean
    }

    companion object {
        const val VISIBLE = 0
        const val INVISIBLE = 4
        const val GONE = 8
        const val NO_ID = -1
    }
}

open class ViewGroup(context: Context? = null) : View(context) {
    open fun addView(child: View?) = Unit
    open fun removeView(child: View?) = Unit
    open fun removeAllViews() = Unit
    open fun getChildCount(): Int = 0
    open fun getChildAt(index: Int): View? = null
}

open class LayoutInflater {
    open fun inflate(resource: Int, root: ViewGroup?): View? = null
    open fun inflate(resource: Int, root: ViewGroup?, attachToRoot: Boolean): View? = null

    companion object {
        @JvmStatic fun from(context: Context?): LayoutInflater = LayoutInflater()
    }
}
