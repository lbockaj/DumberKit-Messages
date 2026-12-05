package org.fossify.messages.adapters

import android.text.TextUtils
import android.util.TypedValue
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import org.fossify.commons.adapters.MyRecyclerViewAdapter
import org.fossify.commons.databinding.ItemContactWithNumberBinding
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.highlightTextPart
import org.fossify.commons.models.SimpleContact
import org.fossify.commons.views.MyRecyclerView
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.helpers.applyDpadFocusHighlight
import org.fossify.messages.helpers.highlightT9
import org.fossify.messages.helpers.matchesT9
import org.fossify.messages.helpers.matchingDigits

class ContactsAdapter(
    activity: SimpleActivity, var contacts: ArrayList<SimpleContact>, recyclerView: MyRecyclerView, itemClick: (Any) -> Unit
) : MyRecyclerViewAdapter(activity, recyclerView, itemClick) {
    private var fontSize = activity.getTextSize()

    /** The typed digits: the T9 letters of the names and the digits of the numbers they match are colored. */
    private var textToHighlight = ""

    override fun getActionMenuId() = 0

    override fun prepareActionMode(menu: Menu) {}

    override fun actionItemPressed(id: Int) {}

    override fun getSelectableItemCount() = contacts.size

    override fun getIsItemSelectable(position: Int) = true

    override fun getItemSelectionKey(position: Int) = contacts.getOrNull(position)?.rawId

    override fun getItemKeyPosition(key: Int) = contacts.indexOfFirst { it.rawId == key }

    override fun onActionModeCreated() {}

    override fun onActionModeDestroyed() {}

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemContactWithNumberBinding.inflate(layoutInflater, parent, false)
        return createViewHolder(binding.root)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val contact = contacts[position]
        holder.bindView(contact, allowSingleClick = true, allowLongClick = false) { itemView, _ ->
            setupView(itemView, contact)
        }
        bindViewHolder(holder)
    }

    override fun getItemCount() = contacts.size

    fun updateContacts(newContacts: ArrayList<SimpleContact>, highlightText: String = "") {
        val oldHashCode = contacts.hashCode()
        val newHashCode = newContacts.hashCode()
        if (newHashCode != oldHashCode || highlightText != textToHighlight) {
            contacts = newContacts
            textToHighlight = highlightText
            notifyDataSetChanged()
        }
    }

    private fun setupView(view: View, contact: SimpleContact) {
        ItemContactWithNumberBinding.bind(view).apply {
            // keys: the focus frame instead of the grey touch background
            root.background = null
            if (root.getTag(R.id.dpad_focus_prepared) == null) {
                root.applyDpadFocusHighlight()
            }

            val digits = textToHighlight.filter { it.isDigit() }
            itemContactName.apply {
                text = if (digits.isNotEmpty() && contact.name.matchesT9(digits)) {
                    contact.name.highlightT9(digits, properPrimaryColor)
                } else {
                    contact.name
                }
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
            }

            itemContactNumber.apply {
                // the number the typed digits matched, else all of them
                val matching = contact.phoneNumbers.firstOrNull { it.normalizedNumber.matchingDigits(digits) != null }
                text = if (matching != null) {
                    val part = matching.normalizedNumber.matchingDigits(digits).orEmpty()
                    matching.value.highlightTextPart(part, properPrimaryColor, false, true)
                } else {
                    TextUtils.join(", ", contact.phoneNumbers.map { it.value })
                }
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * 0.8f)
            }
        }
    }
}
