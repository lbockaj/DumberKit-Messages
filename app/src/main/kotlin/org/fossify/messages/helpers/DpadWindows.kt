package org.fossify.messages.helpers

import android.content.res.ColorStateList
import android.graphics.Color
import com.google.android.material.button.MaterialButton
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.NumberPicker
import android.widget.ScrollView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import org.fossify.messages.R

/**
 * Dialogs from Commons (radio lists, sort options, alarm sounds…) were made for touch: their rows don't show the
 * focus and the focus starts on a button. Every new dialog window is prepared once (see NoTouch.kt): clickable rows
 * get the focus highlight, and if nothing else was focused yet, the checked option (or the first row) gets the focus.
 * Dialog buttons keep their own style, our own dialogs set up their focus themselves.
 */
fun prepareWindowForKeys(root: View) {
    val rows = ArrayList<View>()
    fun collect(view: View) {
        if (!view.isShown) {
            return
        }

        // lists, pickers and popup menus handle their own items
        if (view is AbsListView || view is RecyclerView || view is NumberPicker) {
            return
        }

        // radio buttons and checkboxes are buttons too, the dialog's own buttons are not rows
        val isDialogButton = view is Button && view !is CompoundButton
        // the focused dialog button: frame in the app's primary color (the dialog theme's one was too pale to see) and
        // the text color, its label in the primary color was hard to read on the tinted background
        if (isDialogButton && view is MaterialButton && view.getTag(R.id.dpad_focus_prepared) == null) {
            view.setTag(R.id.dpad_focus_prepared, true)
            val focusedState = arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf())
            val primary = view.context.getProperPrimaryColor()
            view.setTextColor(ColorStateList(focusedState, intArrayOf(view.context.getProperTextColor(), view.currentTextColor)))
            view.strokeColor = ColorStateList(focusedState, intArrayOf(primary, Color.TRANSPARENT))
            view.backgroundTintList = ColorStateList(focusedState, intArrayOf(primary.adjustAlpha(0.3f), Color.TRANSPARENT))
        }
        if (view.isClickable && !isDialogButton && view !is EditText && view.getTag(R.id.dpad_focus_prepared) == null) {
            rows.add(view)
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collect(view.getChildAt(i))
            }
        }
    }
    collect(root)

    rows.forEach {
        it.setTag(R.id.dpad_focus_prepared, true)
        it.isFocusable = true
        it.applyDpadFocusHighlight()
    }

    val focused = root.findFocus()
    // the dialog's scroll container can take the focus first (unit list), it doesn't show where the keys are
    if (focused == null || focused is Button || focused is ScrollView || focused is NestedScrollView) {
        val target = rows.firstOrNull { it is CompoundButton && it.isChecked } ?: rows.firstOrNull()
        target?.requestFocus()
    }
}
