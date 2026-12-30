# Komarium

An XMPP messenger for Android with several looks to choose from. Komarium is an unofficial fork of [Yarthorn](https://github.com/yarthorn/android).

**[Download the latest APK](../../releases/latest)**

No phone number needed: use an account on any XMPP server and write to people on other servers.

## Styles

Pick one in Settings → Appearance.

- **Classic:** the original Yarthorn look.
- **MD3:** large colorful settings tiles, chats as cards, round bubbles.
- **Fluent:** small corners, thin borders, a blue accent.
- **Glass:** glossy edges and a floating tab bar. An early version without real blur or refraction.

Light and dark themes, and pure black for AMOLED screens.

## Features from Yarthorn

- OMEMO encryption for private chats, groups and files
- Audio and video calls, screen sharing
- Voice messages, round videos, stickers, reactions, replies
- Pinned, scheduled and silent messages
- Password-protected backups, app lock, blocking and message requests
- English, Ukrainian and Russian

## Before you rely on it

- Nobody has checked the code independently.
- A closed lock on a message means it was encrypted. Compare key fingerprints if it matters.
- Calls are direct, so the other side can see your IP address.
- Your server can see who you talk to and when.

## Building

```
./gradlew assembleDebug
```

You need JDK 17 and Android SDK 35.

## Credits and license

Komarium 1.1.0 is based on Yarthorn 1.2.1. Changes started in December 2026, see the commit history. Licensed under [GPLv3](LICENSE).
