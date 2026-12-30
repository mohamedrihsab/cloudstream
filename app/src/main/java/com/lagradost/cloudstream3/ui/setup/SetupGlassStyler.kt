package com.lagradost.cloudstream3.ui.setup

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.lagradost.cloudstream3.R

/**
 * Applies the Liquid Glass Obsidian Black visual system to the XML setup fragments
 * while preserving all existing view IDs, adapters, focus navigation, and listeners.
 */
object SetupGlassStyler {

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics,
        ).toInt()

    private fun buildAmbientBackground(): LayerDrawable {
        val base = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#0A0F1D"),
                Color.parseColor("#05060A"),
                Color.parseColor("#080B14"),
            ),
        )
        val topBloom = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 900f
            setGradientCenter(0.85f, 0.08f)
            colors = intArrayOf(
                Color.parseColor("#4463B3FF"),
                Color.parseColor("#0063B3FF"),
            )
        }
        val bottomBloom = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 850f
            setGradientCenter(0.15f, 0.90f)
            colors = intArrayOf(
                Color.parseColor("#338A5CF6"),
                Color.parseColor("#008A5CF6"),
            )
        }
        return LayerDrawable(arrayOf(base, topBloom, bottomBloom))
    }

    private fun buildGlassCard(context: Context): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 24f).toFloat()
        colors = intArrayOf(
            Color.parseColor("#2E1A2236"),
            Color.parseColor("#CC0C101A"),
        )
        orientation = GradientDrawable.Orientation.TOP_BOTTOM
        setStroke(dp(context, 1f).coerceAtLeast(1), Color.parseColor("#33FFFFFF"))
    }

    private fun buildActionDock(context: Context): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 28f).toFloat()
        setColor(Color.parseColor("#B8101522"))
        setStroke(dp(context, 1f).coerceAtLeast(1), Color.parseColor("#2EFFFFFF"))
    }

    private fun stylePillButton(
        button: MaterialButton,
        isPrimary: Boolean,
        context: Context,
    ) {
        val hPad = dp(context, 22f)
        val vPad = dp(context, 10f)
        button.cornerRadius = dp(context, 999f)
        button.minHeight = dp(context, 44f)
        button.setPadding(hPad, vPad, hPad, vPad)
        button.isAllCaps = false
        button.textSize = 14f
        button.setTypeface(button.typeface, Typeface.BOLD)
        button.elevation = 0f
        button.stateListAnimator = null

        if (isPrimary) {
            button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#63B3FF"))
            button.setTextColor(Color.parseColor("#04111F"))
            button.strokeWidth = 0
            button.rippleColor = ColorStateList.valueOf(Color.parseColor("#3304111F"))
        } else {
            button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#24FFFFFF"))
            button.setTextColor(Color.parseColor("#F4F7FC"))
            button.strokeWidth = dp(context, 1f).coerceAtLeast(1)
            button.strokeColor = ColorStateList.valueOf(Color.parseColor("#40FFFFFF"))
            button.rippleColor = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
        }
    }

    private fun styleHeaderTexts(root: ViewGroup, context: Context) {
        var foundFirstText = false
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            when (child) {
                is TextView -> {
                    if (!foundFirstText) {
                        child.setTextColor(Color.parseColor("#F4F7FC"))
                        child.textSize = 22f
                        child.setTypeface(child.typeface, Typeface.BOLD)
                        child.letterSpacing = -0.02f
                        foundFirstText = true
                    } else {
                        child.setTextColor(Color.parseColor("#B8E2EAF8"))
                        child.textSize = 13.5f
                        child.setPadding(
                            dp(context, 12f),
                            dp(context, 4f),
                            dp(context, 12f),
                            dp(context, 8f),
                        )
                    }
                }
                is ViewGroup -> {
                    if (child.id == R.id.apply_btt_holder ||
                        child.id == R.id.blank_repo_screen ||
                        child is ListView ||
                        child is RecyclerView
                    ) {
                        continue
                    }
                    styleHeaderTexts(child, context)
                }
            }
        }
    }

    fun apply(root: View) {
        val context = root.context ?: return
        val group = root as? ViewGroup ?: return

        group.background = buildAmbientBackground()
        val sidePad = dp(context, 16f)
        val bottomPad = dp(context, 16f)
        group.updatePadding(
            left = group.paddingLeft.coerceAtLeast(sidePad),
            right = group.paddingRight.coerceAtLeast(sidePad),
            bottom = group.paddingBottom.coerceAtLeast(bottomPad),
        )

        styleHeaderTexts(group, context)

        group.findViewById<ListView>(R.id.listview1)?.apply {
            background = buildGlassCard(context)
            clipToOutline = true
            divider = ColorDrawable(Color.parseColor("#1AFFFFFF"))
            dividerHeight = dp(context, 1f).coerceAtLeast(1)
            setPadding(dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 16f))
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = dp(context, 12f)
                lp.bottomMargin = dp(context, 78f)
                layoutParams = lp
            }
        }

        group.findViewById<RecyclerView>(R.id.repo_recycler_view)?.apply {
            background = buildGlassCard(context)
            clipToOutline = true
            setPadding(dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 84f))
            clipToPadding = false
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = dp(context, 12f)
                layoutParams = lp
            }
        }

        group.findViewById<View>(R.id.blank_repo_screen)?.apply {
            background = buildGlassCard(context)
            clipToOutline = true
            updatePadding(
                left = dp(context, 24f),
                top = dp(context, 28f),
                right = dp(context, 24f),
                bottom = dp(context, 28f),
            )
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = dp(context, 16f)
                lp.bottomMargin = dp(context, 84f)
                layoutParams = lp
            }
            if (this is ViewGroup) {
                for (i in 0 until childCount) {
                    val c = getChildAt(i)
                    if (c is TextView) {
                        c.setTextColor(Color.parseColor("#D8E2EAF8"))
                    }
                }
            }
        }

        group.findViewById<ViewGroup>(R.id.apply_btt_holder)?.apply {
            background = buildActionDock(context)
            updatePadding(
                left = dp(context, 12f),
                top = dp(context, 8f),
                right = dp(context, 12f),
                bottom = dp(context, 8f),
            )
            updateLayoutParams<ViewGroup.MarginLayoutParams> {
                height = dp(context, 62f)
                topMargin = -dp(context, 68f)
            }
        }

        group.findViewById<MaterialButton>(R.id.next_btt)?.let { btn ->
            stylePillButton(btn, isPrimary = true, context = context)
            (btn.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginStart = dp(context, 8f)
                lp.marginEnd = dp(context, 6f)
                btn.layoutParams = lp
            }
        }
        group.findViewById<MaterialButton>(R.id.prev_btt)?.let { btn ->
            stylePillButton(btn, isPrimary = false, context = context)
            (btn.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginStart = dp(context, 6f)
                btn.layoutParams = lp
            }
        }
        group.findViewById<MaterialButton>(R.id.skip_btt)?.let { btn ->
            stylePillButton(btn, isPrimary = false, context = context)
            (btn.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginStart = dp(context, 6f)
                btn.layoutParams = lp
            }
        }
    }
}
