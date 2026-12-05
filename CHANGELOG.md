# Changelog

## [1.0.0] - 2026-12-05
Based on Fossify Messages 1.10.1.

### Added
- Conversation list for the keys: top bar with jump to letter (Ab, `*`), search and menu, a "+ New conversation" row
  first, the newest conversation selected at start, holding OK shows the conversation's actions, the green key calls,
  a digit starts a new message with that number, Back jumps to the first conversation
- Conversations for the keys: ↑ / ↓ through the messages (dates skipped, long messages scroll in steps), a frame around
  the selected bubble, the newest message selected when it opens, ↓ under it to the text field, ← / → to Send and ⋮,
  OK in the text field adds a new line, the Menu key and ⋮ list the conversation's actions, the green key calls,
  holding OK on a message shows its actions as a popup (no selection bar), no sender photos
- Settings and dialogs for the keys, *Allow touch input* (off by default), own About page with the keypad shortcuts
- New message like the dialer of DumberKit Phone: the keypad types the number, the contacts below split by letters,
  as you type only the ones whose number or name (T9) matches; local numbers (0911…) find +421911…; the green key
  calls, Menu adds the typed number to the contacts; the contacts of the last time show right away
- Launcher icon in the DumberKit style (a round speech bubble), lime by default

### Changed
- Touch is ignored inside the app unless allowed in the settings
- Compact top bars without back arrows, the top bar of a conversation only shows the name
- Compact rows without photos (like DumberKit Contacts) in the conversation list, search results and contact lists; the
  conversations are split by days (Today, Yesterday, a date, Pinned)
- Smaller send button without the "SMS" label, thinner scroll indicator
- Opens straight on the conversations (no splash screen, no app icon over the whole screen on Android 12+), the saved
  conversations are read while the app starts
- The first starts after installing or updating are as fast as the later ones (baseline profile)
- Only languages with a real translation, Fossify's About, license, FAQ and donation screens left out (smaller app)
