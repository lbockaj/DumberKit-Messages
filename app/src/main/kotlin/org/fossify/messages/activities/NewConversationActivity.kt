package org.fossify.messages.activities

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import com.google.gson.Gson
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.launchActivityIntent
import org.fossify.commons.extensions.maybeShowNumberPickerDialog
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.KEY_PHONE
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.R
import org.fossify.messages.adapters.ContactsAdapter
import org.fossify.messages.databinding.ActivityNewConversationBinding
import org.fossify.messages.extensions.dialNumber
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.helpers.ContactsCache
import org.fossify.messages.helpers.DPAD_START_NUMBER
import org.fossify.messages.helpers.SmsIntentParser
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.dpadPopupMenu
import org.fossify.messages.helpers.focusItem
import org.fossify.messages.helpers.letterHeaders
import org.fossify.messages.helpers.matchesT9
import org.fossify.messages.helpers.matchingDigits
import java.net.URLDecoder

/**
 * A new message with the phone's keypad, like the dialer of DumberKit Phone: the digits type the number (no keyboard),
 * the contacts below are all of them split by letters, or the ones whose number or T9 name matches the typed digits.
 * OK on the number writes to it, OK on a contact writes to the contact, Back deletes, hold Back clears, hold 0 types +,
 * the green key calls, Menu: call, add the typed number to the contacts.
 */
private const val CURSOR = "|"
private const val CURSOR_BLINK_MS = 530L
private const val MENU_CALL = 1
private const val MENU_ADD_TO_CONTACTS = 2

class NewConversationActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityNewConversationBinding::inflate)

    private var number = ""
    private var allContacts = ArrayList<SimpleContact>()
    // until the contacts come (the saved ones or the fresh ones) an empty list isn't "no contacts"
    private var contactsLoaded = false
    private var freshContactsLoaded = false
    private var backLongPressed = false
    private val cursorHandler = Handler(Looper.getMainLooper())
    private var cursorShown = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        title = getString(R.string.new_conversation)
        setupEdgeToEdge(padTopSystem = listOf(binding.newConversationHolder), padBottomImeAndSystem = listOf(binding.contactsList))

        if (isThirdPartyIntent()) {
            return
        }

        // a digit pressed on the conversation list starts the number
        number = intent.getStringExtra(DPAD_START_NUMBER).orEmpty()
        intent.removeExtra(DPAD_START_NUMBER)

        // the typed number holds the focus, ↓ moves into the contacts
        binding.newConversationAddress.requestFocusFromTouch()
        // the cursor shows only while the keys type into the number
        binding.newConversationAddress.setOnFocusChangeListener { _, _ -> showNumber() }
        binding.contactsList.addItemDecoration(letterHeaders { position ->
            // split by letters only while nothing is typed, the matches aren't in alphabetical order
            if (number.isEmpty()) (binding.contactsList.adapter as? ContactsAdapter)?.contacts?.getOrNull(position) else null
        })
        numberChanged()

        // READ_CONTACTS isn't mandatory, without it only typed numbers work
        handlePermission(PERMISSION_READ_CONTACTS) {
            fetchContacts()
        }
    }

    override fun onResume() {
        super.onResume()
        val textColor = getProperTextColor()
        binding.newConversationHolder.setBackgroundColor(getProperBackgroundColor())
        updateTextColors(binding.newConversationHolder)
        binding.newConversationDivider.setBackgroundColor(textColor)
        binding.newConversationIcon.applyColorFilter(getProperPrimaryColor())
        restartCursorBlink()
        window.statusBarColor = getProperBackgroundColor()
    }

    override fun onPause() {
        super.onPause()
        cursorHandler.removeCallbacksAndMessages(null)
    }

    private fun isThirdPartyIntent(): Boolean {
        val result = SmsIntentParser.parse(intent)

        if (result != null && (result.first.isNotEmpty() || result.second.isNotEmpty())) {
            val (body, recipients) = result
            launchThreadActivity(
                phoneNumber = URLDecoder.decode(recipients.replace("+", "%2b").trim()),
                name = "",
                body = body
            )
            return true
        }
        return false
    }

    // ---- keys ----

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val char = numberChar(keyCode)
        if (char != null) {
            if (event.repeatCount == 0) {
                event.startTracking()
                setNumber(number + char)
            }
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL -> {
                if (event.repeatCount == 0) {
                    backLongPressed = false
                    event.startTracking()
                }
                return true
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                // OK on a contact is its click, on the number it writes to the number
                if (binding.newConversationAddress.isFocused) {
                    if (event.repeatCount == 0) {
                        writeToTypedNumber()
                    }
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (binding.newConversationAddress.isFocused) {
                    binding.contactsList.focusItem(0)
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_UP -> {
                val list = binding.contactsList
                val row = currentFocus?.let { list.findContainingItemView(it) }
                if (row != null && list.getChildAdapterPosition(row) == 0) {
                    binding.newConversationAddress.requestFocus()
                    return true
                }
            }

            KeyEvent.KEYCODE_CALL -> {
                if (event.repeatCount == 0) {
                    pickedNumber()?.let { dialNumber(it) }
                }
                return true
            }

            KeyEvent.KEYCODE_MENU -> return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL -> {
                backLongPressed = true
                setNumber("")
                return true
            }

            // hold 0: + for international numbers, instead of the 0 typed on the press
            KeyEvent.KEYCODE_0 -> {
                if (number.endsWith("0")) {
                    setNumber(number.dropLast(1) + "+")
                }
                return true
            }
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (numberChar(keyCode) != null) {
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL -> {
                if (event.isTracking && !event.isCanceled && !backLongPressed) {
                    if (number.isEmpty()) {
                        finish()
                    } else {
                        setNumber(number.dropLast(1))
                    }
                }
                return true
            }

            // opened on key up: a popup opened on key down gets the key up and stops reacting to keys
            KeyEvent.KEYCODE_MENU -> {
                if (!event.isCanceled) {
                    showMenu()
                }
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun numberChar(keyCode: Int): Char? = when (keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0' + (keyCode - KeyEvent.KEYCODE_0)
        KeyEvent.KEYCODE_STAR -> '*'
        KeyEvent.KEYCODE_POUND -> '#'
        KeyEvent.KEYCODE_PLUS -> '+'
        else -> null
    }

    private fun setNumber(newNumber: String) {
        number = newNumber
        numberChanged()
    }

    // ---- menu ----

    private fun showMenu() {
        val picked = pickedNumber() ?: return
        val canAddContact = !isContactPicked() && exactContact() == null
        dpadPopupMenu(binding.newConversationAddress).apply {
            menu.add(0, MENU_CALL, 0, org.fossify.commons.R.string.dial_number)
            if (canAddContact) {
                menu.add(0, MENU_ADD_TO_CONTACTS, 1, org.fossify.commons.R.string.add_number_to_contact)
            }
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_CALL -> dialNumber(picked)
                    MENU_ADD_TO_CONTACTS -> Intent().apply {
                        action = Intent.ACTION_INSERT_OR_EDIT
                        type = "vnd.android.cursor.item/contact"
                        putExtra(KEY_PHONE, picked)
                        launchActivityIntent(this)
                    }
                }
                true
            }
            show()
        }
    }

    private fun isContactPicked() = currentFocus?.let { binding.contactsList.findContainingItemView(it) } != null

    /** The number the green key and the menu act on: of the picked contact (the one the digits matched), else the typed one. */
    private fun pickedNumber(): String? {
        val list = binding.contactsList
        val row = currentFocus?.let { list.findContainingItemView(it) }
        if (row != null) {
            val contact = (list.adapter as? ContactsAdapter)?.contacts?.getOrNull(list.getChildAdapterPosition(row)) ?: return null
            val digits = number.filter { it.isDigit() }
            val phoneNumber = contact.phoneNumbers.firstOrNull { it.normalizedNumber.matchingDigits(digits) != null }
                ?: contact.phoneNumbers.firstOrNull()
            return phoneNumber?.normalizedNumber
        }

        return number.filterNot { it.isWhitespace() }.ifEmpty { null }
    }

    // ---- the number ----

    /**
     * The number with a blinking cursor after it, so it's clear the keys type into it; while a contact below is picked
     * the cursor is hidden. The hidden cursor stays as an invisible character, so the number doesn't move.
     */
    private fun showNumber() {
        val cursorColor = if (!isContactPicked() && cursorShown) getProperPrimaryColor() else Color.TRANSPARENT
        binding.newConversationAddress.text = SpannableStringBuilder(number).append(CURSOR, ForegroundColorSpan(cursorColor), 0)
    }

    /** Typing keeps the cursor on, it starts blinking again after a pause. */
    private fun restartCursorBlink() {
        cursorHandler.removeCallbacksAndMessages(null)
        cursorShown = true
        showNumber()
        cursorHandler.postDelayed(blinkCursor, CURSOR_BLINK_MS)
    }

    private val blinkCursor = object : Runnable {
        override fun run() {
            cursorShown = !cursorShown
            showNumber()
            cursorHandler.postDelayed(this, CURSOR_BLINK_MS)
        }
    }

    /** The contact the typed number belongs to (the end of one of its numbers), for its name under the number. */
    private fun exactContact(): SimpleContact? {
        // the local format without its leading 0 (0911… = +421911…)
        val typed = number.filter { it.isDigit() }.trimStart('0')
        if (typed.length < 3) {
            return null
        }

        return allContacts.firstOrNull { contact ->
            contact.phoneNumbers.any {
                val numberDigits = it.normalizedNumber.filter { c -> c.isDigit() }
                numberDigits.endsWith(typed) && numberDigits.length - typed.length <= 4
            }
        }
    }

    private fun numberChanged() {
        restartCursorBlink()
        // typing goes on in the number even when a contact below was picked
        if (!binding.newConversationAddress.isFocused) {
            binding.newConversationAddress.requestFocus()
        }

        // the contact of the typed number under it, the hint while nothing is typed
        val exact = exactContact()
        binding.newConversationName.apply {
            text = when {
                number.isEmpty() -> getString(R.string.dpad_new_message_hint)
                else -> exact?.name.orEmpty()
            }
            alpha = if (number.isEmpty()) 0.6f else 1f
            beVisibleIf(number.isEmpty() || exact != null)
        }

        val digits = number.filter { it.isDigit() }
        val shown = if (number.isEmpty()) {
            allContacts
        } else if (digits.isEmpty()) {
            arrayListOf()
        } else {
            // names first (a word starts with the T9 letters), then the contacts whose number contains the digits
            allContacts.filter { contact ->
                contact.name.matchesT9(digits) || contact.phoneNumbers.any { it.normalizedNumber.matchingDigits(digits) != null }
            }.sortedBy { !it.name.matchesT9(digits) }.toCollection(ArrayList())
        }
        showContacts(shown)
    }

    // ---- contacts ----

    private fun fetchContacts() {
        // the contacts of the last time right away, the fresh ones replace them a moment later
        ensureBackgroundThread {
            val cached = ContactsCache.load(this) ?: return@ensureBackgroundThread
            runOnUiThread {
                if (!freshContactsLoaded && !isDestroyed) {
                    allContacts = cached
                    contactsLoaded = true
                    numberChanged()
                }
            }
        }

        val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
        SimpleContactsHelper(this).getAvailableContacts(false) { contacts ->
            ensureBackgroundThread {
                val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
                if (privateContacts.isNotEmpty()) {
                    contacts.addAll(privateContacts)
                    contacts.sort()
                }

                ContactsCache.save(this, contacts)
                runOnUiThread {
                    allContacts = contacts
                    contactsLoaded = true
                    freshContactsLoaded = true
                    numberChanged()
                }
            }
        }
    }

    private fun showContacts(contacts: ArrayList<SimpleContact>) {
        binding.contactsList.beVisibleIf(contacts.isNotEmpty())
        // a placeholder only for an empty contact list, not for a number nobody has
        val placeholder = when {
            number.isNotEmpty() -> null
            !hasPermission(PERMISSION_READ_CONTACTS) -> org.fossify.commons.R.string.no_access_to_contacts
            !contactsLoaded -> null
            contacts.isEmpty() -> org.fossify.commons.R.string.no_contacts_found
            else -> null
        }
        binding.noContactsPlaceholder.beVisibleIf(placeholder != null)
        placeholder?.let { binding.noContactsPlaceholder.setText(it) }

        val adapter = binding.contactsList.adapter as? ContactsAdapter
        if (adapter == null) {
            binding.contactsList.adapter = ContactsAdapter(this, contacts, binding.contactsList) {
                val contact = it as SimpleContact
                maybeShowNumberPickerDialog(contact.phoneNumbers) { phoneNumber ->
                    launchThreadActivity(phoneNumber.normalizedNumber, contact.name)
                }
            }.apply { updateContacts(contacts, number) }
        } else {
            adapter.updateContacts(contacts, number)
        }
    }

    // ---- writing ----

    private fun writeToTypedNumber() {
        val typed = number.filterNot { it.isWhitespace() }
        if (typed.isEmpty()) {
            return
        }

        launchThreadActivity(typed, exactContact()?.name ?: typed)
    }

    private fun launchThreadActivity(phoneNumber: String, name: String, body: String = "") {
        val numbers = phoneNumber.split(";").toSet()
        val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, getThreadId(numbers))
            putExtra(THREAD_TITLE, name)
            putExtra(THREAD_TEXT, body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) })
            putExtra(THREAD_NUMBER, number)

            if (intent.action == Intent.ACTION_SEND && intent.extras?.containsKey(Intent.EXTRA_STREAM) == true) {
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                putExtra(THREAD_ATTACHMENT_URI, uri?.toString())
            } else if (intent.action == Intent.ACTION_SEND_MULTIPLE && intent.extras?.containsKey(
                    Intent.EXTRA_STREAM
                ) == true
            ) {
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                putExtra(THREAD_ATTACHMENT_URIS, uris)
            }

            startActivity(this)
        }
        // Back in the conversation returns to the conversation list, not to the typed number
        finish()
    }
}
