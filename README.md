# Komarium

An XMPP messenger for Android. Komarium is an unofficial fork of [Yarthorn](https://github.com/yarthorn/android) with its own look.

No phone number needed: use an account on any XMPP server and write to people on other servers.

## What's different from Yarthorn

- **MD3 style:** large colorful settings tiles, rounder cards, a warm palette and new switches. Turn it on in Settings → Appearance.
- Its own name, icon and package, so it installs next to the original app.

Komarium 1.0.0 is based on Yarthorn 1.2.1. Changes started in December 2026. The commit history shows them in detail.

## From Yarthorn

- OMEMO encryption for private chats, groups and files
- Audio and video calls, screen sharing
- Voice messages, round videos, stickers, reactions, replies
- Pinned, scheduled and silent messages
- Light and dark themes, pure black for AMOLED screens
- Password-protected backups, app lock, blocking and message requests
- English, Ukrainian and Russian

## Before you rely on it

- Nobody has checked the code independently.
- A closed lock on a message means it was encrypted. Compare key fingerprints if it matters.
- Calls are direct, so the other side can see your IP address.
- Your server can see who you talk to and when.

## Download

Download the latest APK from [Releases](../../releases/latest).

Releases are signed with the same key, so new versions install over old ones.

## Building

```
./gradlew assembleDebug
```

You need JDK 17 and Android SDK 35.

## Credits and license

Based on [Yarthorn](https://github.com/yarthorn/android). Licensed under [GPLv3](LICENSE).
