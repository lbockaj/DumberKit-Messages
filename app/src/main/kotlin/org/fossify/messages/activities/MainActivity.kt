package org.fossify.messages.activities

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.provider.Telephony
import android.text.TextUtils
import androidx.appcompat.content.res.AppCompatResources
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.core.view.doOnNextLayout
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.setSystemBarsAppearance
import org.fossify.messages.adapters.DpadAddRowAdapter
import org.fossify.messages.helpers.dayHeaders
import org.fossify.messages.helpers.ConversationsPreload
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.isAutoTheme
import org.fossify.commons.extensions.isSystemInDarkMode
import org.fossify.messages.dialogs.DPAD_OTHER_LETTER
import org.fossify.messages.dialogs.DpadLetterDialog
import org.fossify.messages.extensions.dialNumber
import org.fossify.messages.helpers.DPAD_START_NUMBER
import org.fossify.messages.helpers.applyDpadButtonFocusHighlight
import org.fossify.messages.helpers.dpadPopupMenu
import org.fossify.messages.helpers.focusItem
import org.fossify.messages.helpers.focusedAdapterPosition
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.appLaunched
import org.fossify.commons.extensions.appLockManager
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.checkAppSideloading
import org.fossify.commons.extensions.checkWhatsNew
import org.fossify.commons.extensions.convertToBitmap
import org.fossify.commons.extensions.formatDateOrTime
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.openNotificationSettings
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.LOWER_ALPHA
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_READ_SMS
import org.fossify.commons.helpers.PERMISSION_SEND_SMS
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isQPlus
import org.fossify.commons.models.Release
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.adapters.ConversationsAdapter
import org.fossify.messages.adapters.SearchResultsAdapter
import org.fossify.messages.databinding.ActivityMainBinding
import org.fossify.messages.extensions.checkAndDeleteOldRecycleBinMessages
import org.fossify.messages.extensions.clearAllMessagesIfNeeded
import org.fossify.messages.extensions.clearExpiredScheduledMessages
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getConversations
import org.fossify.messages.extensions.getMessages
import org.fossify.messages.extensions.insertOrUpdateConversation
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Events
import org.fossify.messages.models.Message
import org.fossify.messages.models.SearchResult
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class MainActivity : SimpleActivity() {
    private val MAKE_DEFAULT_APP_REQUEST = 1

    private var storedTextColor = 0
    private var storedFontSize = 0
    private var lastSearchedText = ""
    private var bus: EventBus? = null

    private val binding by viewBinding(ActivityMainBinding::inflate)

    private val isSearchOpen get() = binding.mainSearchBar.visibility == View.VISIBLE
    private val toolbarButtons get() = listOf(binding.mainLetters, binding.mainSearch, binding.mainMore)
    private var conversationsAdapter: ConversationsAdapter? = null
    private val addRowAdapter by lazy { DpadAddRowAdapter(getString(R.string.new_conversation)) { launchNewConversation() } }

    @SuppressLint("InlinedApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        useAutoThemeColors()
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        appLaunched(BuildConfig.APPLICATION_ID)
        setupToolbar()

        setupEdgeToEdge(
            padTopSystem = listOf(binding.mainTopBar),
            padBottomImeAndSystem = listOf(binding.conversationsList, binding.searchResultsList)
        )
        getOrCreateConversationsAdapter()
        keepFocusInList()
        focusListAtStart()

        checkAndDeleteOldRecycleBinMessages()
        clearAllMessagesIfNeeded {
            loadMessages()
        }

        if (checkAppSideloading()) {
            return
        }
    }

    override fun onResume() {
        super.onResume()
        updateToolbarColors()

        getOrCreateConversationsAdapter().apply {
            if (storedTextColor != getProperTextColor()) {
                updateTextColor(getProperTextColor())
            }

            if (storedFontSize != config.fontSize) {
                updateFontSize()
            }

            updateDrafts()
        }

        updateTextColors(binding.mainCoordinator)
        binding.searchHolder.setBackgroundColor(getProperBackgroundColor())
        binding.root.setBackgroundColor(getProperBackgroundColor())

        val properPrimaryColor = getProperPrimaryColor()
        binding.conversationsFastscroller.updateColors(properPrimaryColor)
        binding.conversationsProgressBar.setIndicatorColor(properPrimaryColor)
        binding.conversationsProgressBar.trackColor = properPrimaryColor.adjustAlpha(LOWER_ALPHA)
        checkShortcut()
    }

    override fun onPause() {
        super.onPause()
        storeStateVariables()
    }

    override fun onDestroy() {
        super.onDestroy()
        bus?.unregister(this)
    }

    override fun onBackPressedCompat(): Boolean {
        if (isSearchOpen) {
            closeSearch()
            return true
        }

        // anywhere else than on the first conversation (under "+ New conversation"), Back first jumps there, only then
        // it leaves the app
        val list = binding.conversationsList
        val first = if ((conversationsAdapter?.itemCount ?: 0) > 0) 1 else 0
        if (list.focusedAdapterPosition() != first) {
            focusRowAt(list, first)
            return true
        }

        appLockManager.lock()
        return false
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        super.onActivityResult(requestCode, resultCode, resultData)
        if (requestCode == MAKE_DEFAULT_APP_REQUEST) {
            if (resultCode == RESULT_OK) {
                askPermissions()
            } else {
                finish()
            }
        }
    }

    private fun storeStateVariables() {
        storedTextColor = getProperTextColor()
        storedFontSize = config.fontSize
    }

    private fun loadMessages() {
        if (isQPlus()) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager!!.isRoleAvailable(RoleManager.ROLE_SMS)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                    askPermissions()
                } else {
                    val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                    startActivityForResult(intent, MAKE_DEFAULT_APP_REQUEST)
                }
            } else {
                toast(org.fossify.commons.R.string.unknown_error_occurred)
                finish()
            }
        } else {
            if (Telephony.Sms.getDefaultSmsPackage(this) == packageName) {
                askPermissions()
            } else {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                intent.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
                startActivityForResult(intent, MAKE_DEFAULT_APP_REQUEST)
            }
        }
    }

    // while SEND_SMS and READ_SMS permissions are mandatory, READ_CONTACTS is optional.
    // If we don't have it, we just won't be able to show the contact name in some cases
    private fun askPermissions() {
        handlePermission(PERMISSION_READ_SMS) {
            if (it) {
                handlePermission(PERMISSION_SEND_SMS) {
                    if (it) {
                        handlePermission(PERMISSION_READ_CONTACTS) {
                            handleNotificationPermission { granted ->
                                if (!granted) {
                                    PermissionRequiredDialog(
                                        activity = this,
                                        textId = org.fossify.commons.R.string.allow_notifications_incoming_messages,
                                        positiveActionCallback = { openNotificationSettings() })
                                }
                            }

                            initMessenger()
                            bus = EventBus.getDefault()
                            try {
                                bus!!.register(this)
                            } catch (_: Exception) {
                            }
                        }
                    } else {
                        finish()
                    }
                }
            } else {
                finish()
            }
        }
    }

    private fun initMessenger() {
        checkWhatsNewDialog()
        storeStateVariables()
        getCachedConversations()
    }

    private fun getCachedConversations() {
        ensureBackgroundThread {
            // read already when the app started, see ConversationsPreload
            val preloaded = ConversationsPreload.take()
            val conversations = preloaded?.conversations ?: try {
                conversationsDB.getNonArchived().toMutableList() as ArrayList<Conversation>
            } catch (_: Exception) {
                ArrayList()
            }

            val archived = preloaded?.archived ?: try {
                conversationsDB.getAllArchived()
            } catch (_: Exception) {
                listOf()
            }

            runOnUiThread {
                setupConversations(conversations, cached = true)
                getNewConversations(
                    (conversations + archived).toMutableList() as ArrayList<Conversation>
                )
            }
            conversations.forEach {
                clearExpiredScheduledMessages(it.threadId)
            }
        }
    }

    private fun getNewConversations(cachedConversations: ArrayList<Conversation>) {
        ensureBackgroundThread {
            // a content provider query, not on the main thread while the list is being shown
            val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
            val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
            val conversations = getConversations(privateContacts = privateContacts)

            conversations.forEach { clonedConversation ->
                val threadIds = cachedConversations.map { it.threadId }
                if (!threadIds.contains(clonedConversation.threadId)) {
                    conversationsDB.insertOrUpdate(clonedConversation)
                    cachedConversations.add(clonedConversation)
                }
            }

            cachedConversations.forEach { cachedConversation ->
                val threadId = cachedConversation.threadId

                val isTemporaryThread = cachedConversation.isScheduled
                val isConversationDeleted = !conversations.map { it.threadId }.contains(threadId)
                if (isConversationDeleted && !isTemporaryThread) {
                    conversationsDB.deleteThreadId(threadId)
                }

                val newConversation =
                    conversations.find { it.phoneNumber == cachedConversation.phoneNumber }
                if (isTemporaryThread && newConversation != null) {
                    // delete the original temporary thread and move any scheduled messages
                    // to the new thread
                    conversationsDB.deleteThreadId(threadId)
                    messagesDB.getScheduledThreadMessages(threadId)
                        .forEach { message ->
                            messagesDB.insertOrUpdate(
                                message.copy(threadId = newConversation.threadId)
                            )
                        }
                    insertOrUpdateConversation(newConversation, cachedConversation)
                }
            }

            cachedConversations.forEach { cachedConv ->
                val conv = conversations.find {
                    it.threadId == cachedConv.threadId && !Conversation.areContentsTheSame(
                        old = cachedConv, new = it
                    )
                }
                if (conv != null) {
                    // FIXME: Scheduled message date is being reset here. Conversations with
                    //  scheduled messages will have their original date.
                    insertOrUpdateConversation(conv)
                }
            }

            val allConversations = conversationsDB.getNonArchived() as ArrayList<Conversation>
            runOnUiThread {
                setupConversations(allConversations)
            }

            if (config.appRunCount == 1) {
                conversations.map { it.threadId }.forEach { threadId ->
                    val messages = getMessages(threadId, includeScheduledMessages = false)
                    messages.chunked(30).forEach { currentMessages ->
                        messagesDB.insertMessages(*currentMessages.toTypedArray())
                    }
                }
            }
        }
    }

    /** The conversations behind the "+ New conversation" row, both in one list. */
    private fun getOrCreateConversationsAdapter(): ConversationsAdapter {
        conversationsAdapter?.let { return it }
        val adapter = ConversationsAdapter(
            activity = this,
            recyclerView = binding.conversationsList,
            onRefresh = { notifyDatasetChanged() },
            itemClick = { handleConversationClick(it) }
        )
        conversationsAdapter = adapter
        binding.conversationsList.adapter = ConcatAdapter(addRowAdapter, adapter)
        binding.conversationsList.addItemDecoration(dayHeaders { adapter.currentList.getOrNull(it - 1) })
        return adapter
    }

    private fun setupConversations(
        conversations: ArrayList<Conversation>,
        cached: Boolean = false,
    ) {
        val sortedConversations = conversations
            .sortedWith(
                compareByDescending<Conversation> {
                    config.pinnedConversations.contains(it.threadId.toString())
                }.thenByDescending { it.date }
            ).toMutableList() as ArrayList<Conversation>

        if (cached && config.appRunCount == 1) {
            // there are no cached conversations on the first run so we show the
            // loading placeholder and progress until we are done loading from telephony
            showOrHideProgress(conversations.isEmpty())
        } else {
            showOrHideProgress(false)
            showOrHidePlaceholder(conversations.isEmpty())
        }

        try {
            getOrCreateConversationsAdapter().apply {
                updateConversations(sortedConversations) {
                    if (!cached) {
                        showOrHidePlaceholder(currentList.isEmpty())
                    }
                    // the conversations came after the start: the first one gets the focus unless a key was pressed
                    if (startFocusPending && currentList.isNotEmpty()) {
                        binding.conversationsList.post { focusListAtStart() }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun showOrHideProgress(show: Boolean) {
        if (show) {
            binding.conversationsProgressBar.show()
            binding.noConversationsPlaceholder.beVisible()
            binding.noConversationsPlaceholder.text = getString(R.string.loading_messages)
        } else {
            binding.conversationsProgressBar.hide()
            binding.noConversationsPlaceholder.beGone()
        }
    }

    private fun showOrHidePlaceholder(show: Boolean) {
        // the "+ New conversation" row stays, the text shows under it
        binding.noConversationsPlaceholder.beVisibleIf(show)
        binding.noConversationsPlaceholder.text = getString(R.string.no_conversations_found)
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun notifyDatasetChanged() {
        getOrCreateConversationsAdapter().notifyDataSetChanged()
    }

    private fun handleConversationClick(any: Any) {
        Intent(this, ThreadActivity::class.java).apply {
            val conversation = any as Conversation
            putExtra(THREAD_ID, conversation.threadId)
            putExtra(THREAD_TITLE, conversation.title)
            startActivity(this)
        }
    }

    /** [number]: a digit pressed on the list starts the recipient with it. */
    private fun launchNewConversation(number: String = "") {
        hideKeyboardKeepingFocus()
        Intent(this, NewConversationActivity::class.java).apply {
            if (number.isNotEmpty()) {
                putExtra(DPAD_START_NUMBER, number)
            }
            startActivity(this)
        }
    }

    @SuppressLint("NewApi")
    private fun checkShortcut() {
        val appIconColor = config.appIconColor
        if (config.lastHandledShortcutColor != appIconColor) {
            val newConversation = getCreateNewContactShortcut(appIconColor)

            val manager = getSystemService(ShortcutManager::class.java)
            try {
                manager.dynamicShortcuts = listOf(newConversation)
                config.lastHandledShortcutColor = appIconColor
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("NewApi")
    private fun getCreateNewContactShortcut(appIconColor: Int): ShortcutInfo {
        val newEvent = getString(R.string.new_conversation)
        val drawable =
            AppCompatResources.getDrawable(this, org.fossify.commons.R.drawable.shortcut_plus)

        (drawable as LayerDrawable).findDrawableByLayerId(
            org.fossify.commons.R.id.shortcut_plus_background
        ).applyColorFilter(appIconColor)

        val bmp = drawable.convertToBitmap()

        val intent = Intent(this, NewConversationActivity::class.java)
        intent.action = Intent.ACTION_VIEW
        return ShortcutInfo.Builder(this, "new_conversation")
            .setShortLabel(newEvent)
            .setLongLabel(newEvent)
            .setIcon(Icon.createWithBitmap(bmp))
            .setIntent(intent)
            .setRank(0)
            .build()
    }

    private fun searchTextChanged(text: String, forceUpdate: Boolean = false) {
        if (!isSearchOpen && !forceUpdate) {
            return
        }

        lastSearchedText = text
        binding.searchPlaceholder2.beGoneIf(text.length >= 2)
        if (text.length >= 2) {
            ensureBackgroundThread {
                val searchQuery = "%$text%"
                val messages = messagesDB.getMessagesWithText(searchQuery)
                val conversations = conversationsDB.getConversationsWithText(searchQuery)
                if (text == lastSearchedText) {
                    showSearchResults(messages, conversations, text)
                }
            }
        } else {
            binding.searchPlaceholder.beVisible()
            binding.searchResultsList.beGone()
        }
    }

    private fun showSearchResults(
        messages: List<Message>,
        conversations: List<Conversation>,
        searchedText: String,
    ) {
        val searchResults = ArrayList<SearchResult>()
        conversations.forEach { conversation ->
            val date = (conversation.date * 1000L).formatDateOrTime(
                context = this,
                hideTimeOnOtherDays = true,
                showCurrentYear = true
            )

            val searchResult = SearchResult(
                messageId = -1,
                title = conversation.title,
                snippet = conversation.phoneNumber,
                date = date,
                threadId = conversation.threadId,
                photoUri = conversation.photoUri
            )
            searchResults.add(searchResult)
        }

        messages.sortedByDescending { it.id }.forEach { message ->
            var recipient = message.senderName
            if (recipient.isEmpty() && message.participants.isNotEmpty()) {
                val participantNames = message.participants.map { it.name }
                recipient = TextUtils.join(", ", participantNames)
            }

            val date = (message.date * 1000L).formatDateOrTime(
                context = this,
                hideTimeOnOtherDays = true,
                showCurrentYear = true
            )

            val searchResult = SearchResult(
                messageId = message.id,
                title = recipient,
                snippet = message.body,
                date = date,
                threadId = message.threadId,
                photoUri = message.senderPhotoUri
            )
            searchResults.add(searchResult)
        }

        runOnUiThread {
            binding.searchResultsList.beVisibleIf(searchResults.isNotEmpty())
            binding.searchPlaceholder.beVisibleIf(searchResults.isEmpty())

            val currAdapter = binding.searchResultsList.adapter
            if (currAdapter == null) {
                SearchResultsAdapter(this, searchResults, binding.searchResultsList, searchedText) {
                    hideKeyboardKeepingFocus()
                    Intent(this, ThreadActivity::class.java).apply {
                        putExtra(THREAD_ID, (it as SearchResult).threadId)
                        putExtra(THREAD_TITLE, it.title)
                        putExtra(SEARCHED_MESSAGE_ID, it.messageId)
                        startActivity(this)
                    }
                }.apply {
                    binding.searchResultsList.adapter = this
                }
            } else {
                (currAdapter as SearchResultsAdapter).updateItems(searchResults, searchedText)
            }
        }
    }

    private fun launchRecycleBin() {
        hideKeyboardKeepingFocus()
        startActivity(Intent(applicationContext, RecycleBinConversationsActivity::class.java))
    }

    private fun launchArchivedConversations() {
        hideKeyboardKeepingFocus()
        startActivity(Intent(applicationContext, ArchivedConversationsActivity::class.java))
    }

    private fun launchSettings() {
        hideKeyboardKeepingFocus()
        startActivity(Intent(applicationContext, SettingsActivity::class.java))
    }

    /**
     * The launcher opens this screen directly (no splash screen in between, it only delayed the start): what Commons'
     * splash screen did, the light or dark colors of the "Auto light / dark" theme, is done here.
     */
    private fun useAutoThemeColors() {
        if (isAutoTheme()) {
            val dark = isSystemInDarkMode()
            baseConfig.textColor = getColor(if (dark) org.fossify.commons.R.color.theme_dark_text_color else org.fossify.commons.R.color.theme_light_text_color)
            baseConfig.backgroundColor = getColor(
                if (dark) org.fossify.commons.R.color.theme_dark_background_color else org.fossify.commons.R.color.theme_light_background_color
            )
        }
    }

    private fun launchAbout() {
        startActivity(Intent(applicationContext, DpadAboutActivity::class.java))
    }

    // ---- top bar ----

    private fun setupToolbar() {
        (toolbarButtons + binding.mainSearchClose).forEach { it.applyDpadButtonFocusHighlight() }
        binding.mainLetters.setOnClickListener { showLetterDialog() }
        binding.mainSearch.setOnClickListener { openSearch() }
        binding.mainMore.setOnClickListener { showMoreMenu() }
        binding.mainSearchClose.setOnClickListener { closeSearch() }
        binding.mainSearchInput.doAfterTextChanged { text ->
            if (isSearchOpen) {
                searchTextChanged(text?.toString() ?: "")
            }
        }
    }

    private fun updateToolbarColors() {
        val textColor = getProperTextColor()
        val barColor = getProperBackgroundColor()
        binding.mainTopBar.setBackgroundColor(barColor)
        binding.mainTitle.setTextColor(textColor)
        binding.mainSearchInput.setTextColor(textColor)
        binding.mainSearchInput.setHintTextColor(textColor.adjustAlpha(0.5f))
        (toolbarButtons + binding.mainSearchClose).forEach { it.applyColorFilter(textColor) }
        window.setSystemBarsAppearance(barColor)
    }

    private fun showMoreMenu() {
        dpadPopupMenu(binding.mainMore).apply {
            inflate(R.menu.menu_main)
            menu.findItem(R.id.show_recycle_bin).isVisible = config.useRecycleBin
            menu.findItem(R.id.show_archived).isVisible = config.isArchiveAvailable
            setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    R.id.show_recycle_bin -> launchRecycleBin()
                    R.id.show_archived -> launchArchivedConversations()
                    R.id.settings -> launchSettings()
                    R.id.about -> launchAbout()
                    else -> return@setOnMenuItemClickListener false
                }
                true
            }
            show()
        }
    }

    /** The conversation focused when the search opened, it gets the focus back when the search closes. */
    private var positionBeforeSearch = -1

    private fun openSearch() {
        if (!isSearchOpen) {
            positionBeforeSearch = binding.conversationsList.focusedAdapterPosition()
            binding.mainToolbar.beGone()
            binding.mainSearchBar.beVisible()
            binding.searchHolder.beVisible()
        }

        binding.mainSearchInput.apply {
            setText("")
            requestFocus()
            showSearchKeyboard(this)
        }
        searchTextChanged("", true)
    }

    /** Connects the phone's keyboard (e.g. Traditional T9) right away, so it's active before the first key press. */
    private fun showSearchKeyboard(input: EditText, attemptsLeft: Int = 10) {
        input.postDelayed({
            if (!isSearchOpen || isDestroyed) {
                return@postDelayed
            }

            val inputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            if (!input.hasWindowFocus() || !inputMethodManager.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)) {
                if (attemptsLeft > 0) {
                    showSearchKeyboard(input, attemptsLeft - 1)
                }
            }
        }, 50)
    }

    private fun closeSearch() {
        if (!isSearchOpen) {
            return
        }

        hideKeyboardKeepingFocus()
        binding.mainSearchInput.setText("")
        binding.mainSearchBar.beGone()
        binding.searchHolder.beGone()
        binding.mainToolbar.beVisible()
        searchTextChanged("", true)
        binding.root.post {
            val first = if ((conversationsAdapter?.itemCount ?: 0) > 0) 1 else 0
            val position = positionBeforeSearch.takeIf { it >= 0 } ?: first
            if (!binding.conversationsList.focusItem(position)) {
                binding.mainSearch.requestFocus()
            }
        }
    }

    /** Unlike Commons' hideKeyboard() this keeps the focus, which would otherwise flash on the top bar. */
    private fun hideKeyboardKeepingFocus() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    // ---- jump to letter ----

    /** The "Ab" button or *: pick a letter, the list jumps to the first conversation whose name starts with it. */
    private fun showLetterDialog() {
        val adapter = conversationsAdapter ?: return
        val firstPositions = LinkedHashMap<String, Int>()
        adapter.currentList.forEachIndexed { index, conversation ->
            // + 1: the "+ New conversation" row comes first
            firstPositions.putIfAbsent(letterOf(conversation.title.normalizeString().take(1).uppercase()), index + 1)
        }

        if (firstPositions.isEmpty()) {
            return
        }

        val list = binding.conversationsList
        val focusedPosition = list.focusedAdapterPosition()
        val current = firstPositions.entries.lastOrNull { it.value <= focusedPosition }?.key
        DpadLetterDialog(this, firstPositions.keys, current) { letter ->
            firstPositions[letter]?.let { focusRowAt(list, it) }
        }
    }

    /** Anything else than A–Z (numbers without a name too) under "#". */
    private fun letterOf(letter: String) = if (letter.length == 1 && letter[0] in 'A'..'Z') letter else DPAD_OTHER_LETTER

    // ---- focus ----

    /** The row the focus is put back on when Commons' hideKeyboard() or a refresh throws it to the top bar. */
    private var lastListPosition = -1
    private var allowLeavingList = false

    private fun keepFocusInList() {
        binding.root.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            val list = currentList()
            val item = newFocus?.let { list.findContainingItemView(it) }
            when {
                item != null -> lastListPosition = list.getChildAdapterPosition(item)
                allowLeavingList || newFocus == null || newFocus == binding.mainSearchInput -> lastListPosition = -1
                lastListPosition >= 0 && newFocus in toolbarButtons -> {
                    val position = lastListPosition
                    val row = list.findViewHolderForAdapterPosition(position)?.itemView
                    if (row != null) {
                        row.requestFocus()
                    } else {
                        list.post { list.focusItem(position) }
                    }
                }
            }
        }
    }

    private fun moveFocusOutOfList(action: () -> Unit) {
        allowLeavingList = true
        try {
            action()
        } finally {
            allowLeavingList = false
        }
    }

    /** The visible list: the search results while searching, the conversations otherwise. */
    private fun currentList(): RecyclerView = if (isSearchOpen) binding.searchResultsList else binding.conversationsList

    /** Until the first key press the focus waits for the first conversation, the list can load after the start. */
    private var startFocusPending = true

    /** At start the first conversation (or "+ New conversation" if there are none) gets the focus, not "Ab". */
    private fun focusListAtStart(attemptsLeft: Int = 60) {
        if (!startFocusPending) {
            return
        }

        val list = binding.conversationsList
        val target = if ((conversationsAdapter?.itemCount ?: 0) > 0) 1 else 0
        val row = list.findViewHolderForAdapterPosition(target)?.itemView
        when {
            row != null && (target == 1 || attemptsLeft < 40) -> {
                toolbarButtons.forEach { it.isFocusable = true }
                row.requestFocus()
            }

            attemptsLeft > 0 -> {
                // meanwhile the top bar can't take the focus, else it blinks on "Ab"
                toolbarButtons.forEach { it.isFocusable = false }
                list.postDelayed({ focusListAtStart(attemptsLeft - 1) }, 30)
            }

            else -> {
                toolbarButtons.forEach { it.isFocusable = true }
                list.focusItem(0)
            }
        }
    }

    /** Focuses the row at [position], scrolled to the top of the list unless it's fully on screen already. */
    private fun focusRowAt(list: RecyclerView, position: Int) {
        val holder = list.findViewHolderForAdapterPosition(position)?.itemView
        val fullyShown = holder != null && holder.top >= 0 && holder.bottom <= list.height
        if (holder != null && (fullyShown || position <= 1)) {
            holder.requestFocus()
            if (position <= 1) {
                list.scrollToPosition(0)
            }
            return
        }

        // a jump recycles the focused row, the list itself holds the focus meanwhile
        val wasFocusable = list.isFocusable
        list.isFocusable = true
        list.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        list.requestFocus()
        list.doOnNextLayout {
            list.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            list.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus()
            list.isFocusable = wasFocusable
        }
        (list.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(position, 0) ?: list.scrollToPosition(position)
    }

    /**
     * ↑ / ↓ in a list: the list scrolls right away and only then the row gets the focus. Android's own way scrolls with
     * an animation once the focus is on a half visible row, and a held arrow made the focus jump around.
     */
    private fun stepInList(list: RecyclerView, direction: Int): Boolean {
        val adapter = list.adapter ?: return false
        val target = list.focusedAdapterPosition() + direction
        if (target < 0) {
            list.scrollToPosition(0)
            focusTopBar()
            return true
        }

        if (target >= adapter.itemCount) {
            return true
        }

        var row = list.findViewHolderForAdapterPosition(target)?.itemView
        if (row == null) {
            // not laid out yet: one row further, the layout happens right in scrollBy
            val focusedRow = currentFocus?.let { list.findContainingItemView(it) }
            list.scrollBy(0, direction * (focusedRow?.height ?: (list.height / 4)))
            row = list.findViewHolderForAdapterPosition(target)?.itemView
        }

        if (row == null) {
            (list.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(target, 0)
            list.post { list.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
            return true
        }

        // fully into view before the focus moves, so nothing animates afterwards
        val top = list.paddingTop
        val bottom = list.height - list.paddingBottom
        when {
            row.bottom > bottom -> list.scrollBy(0, row.bottom - bottom)
            row.top < top -> list.scrollBy(0, row.top - top)
        }
        row.requestFocus()
        return true
    }

    private fun focusTopBar() = moveFocusOutOfList {
        if (isSearchOpen) {
            binding.mainSearchInput.requestFocus()
        } else {
            binding.mainLetters.requestFocus()
        }
    }

    // ---- keys ----

    private fun getFocusedConversation(): Conversation? {
        val list = binding.conversationsList
        val focused = currentFocus ?: return null
        if (isSearchOpen || list.findContainingItemView(focused) == null) {
            return null
        }
        // - 1: the "+ New conversation" row comes first
        return conversationsAdapter?.currentList?.getOrNull(list.focusedAdapterPosition() - 1)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val inEditText = currentFocus is EditText
        if (event.action == KeyEvent.ACTION_DOWN) {
            startFocusPending = false
            toolbarButtons.forEach { it.isFocusable = true }
        }

        // open the popup and the letter grid on key up, otherwise the new window receives the key up and stops
        // reacting to keys
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                showMoreMenu()
            }
            return true
        }

        if (event.keyCode == KeyEvent.KEYCODE_STAR && !inEditText && !isSearchOpen) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                showLetterDialog()
            }
            return true
        }

        // a digit starts a new message with it as the recipient's number
        if (!inEditText && !isSearchOpen && event.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                launchNewConversation(('0' + (event.keyCode - KeyEvent.KEYCODE_0)).toString())
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_DOWN && handleKeyDown(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleKeyDown(event: KeyEvent): Boolean {
        val focused = currentFocus
        val list = currentList()
        val inList = focused != null && list.findContainingItemView(focused) != null
        val inTopBar = focused != null && (focused in toolbarButtons || focused == binding.mainSearchClose || focused == binding.mainSearchInput)

        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (inTopBar) {
                    return true
                }
                if (inList) {
                    return stepInList(list, -1)
                }
                return false
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (inTopBar) {
                    if (!list.focusItem(0)) {
                        return true
                    }
                    return true
                }
                if (inList) {
                    return stepInList(list, 1)
                }
                return false
            }

            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (focused == binding.mainSearchInput) {
                    hideKeyboardKeepingFocus()
                    binding.searchResultsList.focusItem(0)
                    return true
                }
                return false
            }

            KeyEvent.KEYCODE_SEARCH -> {
                openSearch()
                return true
            }

            KeyEvent.KEYCODE_CALL -> {
                val conversation = getFocusedConversation()
                if (conversation != null && !conversation.isGroupConversation && !isShortCodeWithLetters(conversation.phoneNumber)) {
                    dialNumber(conversation.phoneNumber)
                }
                return true
            }
        }

        return false
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refreshConversations(@Suppress("unused") event: Events.RefreshConversations) {
        initMessenger()
    }

    private fun checkWhatsNewDialog() {
        arrayListOf<Release>().apply {
            checkWhatsNew(this, BuildConfig.VERSION_CODE)
        }
    }
}
