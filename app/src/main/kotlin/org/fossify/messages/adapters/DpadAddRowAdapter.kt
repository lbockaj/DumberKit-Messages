package org.fossify.messages.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.views.MyTextView
import org.fossify.messages.R
import org.fossify.messages.helpers.applyDpadFocusHighlight

/** The "+ New conversation" row in front of the conversations (in a ConcatAdapter), reached with ↑ from the first one. */
class DpadAddRowAdapter(private val label: String, private val onClick: () -> Unit) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var isShown = true
        set(value) {
            if (field != value) {
                field = value
                if (value) notifyItemInserted(0) else notifyItemRemoved(0)
            }
        }

    override fun getItemCount() = if (isShown) 1 else 0

    override fun getItemViewType(position: Int) = R.layout.dpad_add_row

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.dpad_add_row, parent, false)
        view.applyDpadFocusHighlight()
        return object : RecyclerView.ViewHolder(view) {}
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val view = holder.itemView
        val textColor = view.context.getProperTextColor()
        view.findViewById<ImageView>(R.id.dpad_add_row_icon).applyColorFilter(textColor)
        view.findViewById<MyTextView>(R.id.dpad_add_row_label).apply {
            text = label
            setTextColor(textColor)
        }
        view.setOnClickListener { onClick() }
    }
}
