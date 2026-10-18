# Changelog

## [0.1.0] - unreleased
Based on Fossify Messages 1.10.1.

### Added
- Conversation list for the keys: top bar with jump to letter (Ab, `*`), search and menu, a "+ New conversation" row
  first, the newest conversation selected at start, holding OK shows the conversation's actions, the green key calls,
  a digit starts a new message with that number, Back jumps to the first conversation
- Conversations for the keys: ↑ / ↓ through the messages (dates skipped, long messages scroll in steps), a frame around
  the selected bubble, the newest message selected when it opens, ↓ under it to the text field, ← / → to Send and ⋮,
  OK in the text field adds a new line, the Menu key and ⋮ list the conversation's actions, the green key calls
- Settings and dialogs for the keys, *Allow touch input* (off by default), own About page with the keypad shortcuts
- Launcher icon in the DumberKit style (a speech bubble), teal by default

### Changed
- Touch is ignored inside the app unless allowed in the settings
- Compact top bars without back arrows, the top bar of a conversation only shows the name
- Smaller send button without the "SMS" label, thinner scroll indicator
- Opens straight on the conversations (no splash screen), the saved conversations are read while the app starts
- Only languages with a real translation, Fossify's About, license, FAQ and donation screens left out (smaller app)
