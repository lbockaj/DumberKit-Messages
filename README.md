# DumberKit: Messages
<img alt="Logo" src="graphics/icon.png" width="120" />

[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-ffdd00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black)](https://ko-fi.com/lbockaj)

A messaging (SMS / MMS) app made for **keypad phones** – the Qin F21, Dumber Mini, Doov R77 Pro and other small Android
phones with a D-pad and a T9 keypad. The conversation list and the conversations themselves work with the keys alone:
the arrows move through the conversations and the messages, holding OK shows the actions, the green key calls and the
Menu key holds everything that used to be a button in the top bar. There are no floating buttons, and the layout fits a
480×640 screen.

It's built on [Fossify Messages](https://github.com/FossifyOrg/Messages) and works like the other DumberKit apps
([Contacts](https://github.com/lbockaj/DumberKit-Contacts), [Phone](https://github.com/lbockaj/DumberKit-Phone)).
Touch is switched off inside the app, so nothing gets pressed by accident in your pocket.

> **Work in progress:** the conversation list, the conversations, the settings and the About page are reworked for the
> keys. The screen for a new message is still Fossify's own and comes next.

<div align="center">
<img alt="Conversations" src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="19%">
<img alt="Conversation actions" src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="19%">
<img alt="Jump to letter" src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="19%">
<img alt="Search" src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="19%">
<img alt="A conversation" src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="19%">
</div>

## Using it with the keys

### Conversations

The app opens on the list of conversations with the newest one selected. The first row, above the conversations, is
**+ New conversation**.

| Key | What it does |
| --- | --- |
| **↑ / ↓** | Move in the list; above the first conversation: *New conversation*, then the top bar (jump to letter, search, menu) |
| **OK** | Open the conversation |
| **Hold OK** | Actions: pin, call, archive, delete, mark as read / unread, add to contacts, copy the number, details, block… |
| **0–9** | Start a new message, the number begins with that digit |
| **Call** (green key) | Call the selected conversation |
| **\*** or the **Ab** button | Jump to a letter (A–Z grid, the keys 2–9 jump like on the keypad) |
| **Menu** | Archived conversations, recycle bin (when it's on), settings, about |
| **Back** | Jump to the first conversation; Back again leaves the app |

Search looks through the conversations and the messages; **OK** in the search field moves to the results.

### A conversation

A conversation opens with its newest message selected (an empty one with the text field). The top bar only shows who
you're writing with. The selected message gets a frame around its bubble; dates and the "sent / delivered" marks are
skipped by the arrows.

| Key | What it does |
| --- | --- |
| **↑ / ↓** | Move through the messages – a message longer than the screen scrolls in steps first; under the newest one: the text field |
| **← / →** | In the text field's row: from the end of the text to *Send*, then to the menu button ⋮ (with nothing typed straight to ⋮) |
| **OK** | In the text field: a new line (or send, with *Send message on Enter* in the settings) · on *Send*: send the message, then back to the text field · on ⋮: the menu |
| **Call** (green key) | Call (conversations with one person) |
| **Menu** | Call, archive, add a person, copy the number, details, mark as unread, block, delete… |
| **Back** | Back to the conversations |

Typing works with the phone's own keyboard, e.g. [Traditional T9](https://github.com/sspanak/tt9); while typing, Back
deletes the last letter like the keyboard does.

<div align="center">
<img alt="The selected sent message" src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="19%">
<img alt="Send" src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="19%">
<img alt="Conversation menu" src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="19%">
<img alt="Settings" src="fastlane/metadata/android/en-US/images/phoneScreenshots/9.png" width="19%">
<img alt="About" src="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png" width="19%">
</div>

### Settings

Every option is a row you can reach with the arrows, the lists open as dialogs with the current choice selected.

- **Allow touch input** – off by default.
- The usual Fossify options: notifications, blocked numbers and keywords, date format, font size, character counter,
  delivery reports, MMS options, archive, recycle bin, password protection, exporting and importing messages.
- **Colors** – *System* (follows Android), light, dark and other themes; the app icon is teal by default and any other
  color can be picked.
- **About** – the version and the keys of every screen.
- **Language** – on Android 13 and newer the app's own language can be picked; it comes in over 50 languages from
  Fossify's translations, the keypad texts are in English and Slovak.

## Install

There's no release yet; build the APK yourself (see below), open it on the phone and allow installing apps from that
source when Android asks. Start **Messages** with the teal icon, let it become the default SMS app and allow access to
the messages and contacts.

Requires Android 8.0 or newer.

## Build

```bash
./gradlew assembleFossRelease
```

The release build is signed with the key from `keystore.properties` (see `keystore.properties_sample`), the APK ends
up in `app/build/outputs/apk/foss/release/`.

## License

DumberKit: Messages is free software under the [GNU General Public License v3.0](LICENSE).

## Credits

The core of the app is [Fossify Messages](https://github.com/FossifyOrg/Messages) and its
[Commons](https://github.com/FossifyOrg/Commons) library (GPL-3.0) – sending and receiving SMS and MMS, the message
database, blocking, themes and translations come from there. DumberKit: Messages is a modified version, reworked in
2026 for keypad navigation and small screens. Thanks to the Fossify team and its translators.
