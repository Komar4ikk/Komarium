# Komarium

An XMPP messenger for Android. Komarium is an unofficial fork of [Yarthorn](https://github.com/yarthorn/android) with its own look.

No phone number needed: use an account on any XMPP server and write to people on other servers.

## What's different from Yarthorn

- **MD3 style:** large colorful settings tiles, rounder cards, a warm palette and new switches. Turn it on in Settings → Appearance.
- Installs next to the original app.

Changes started in December 2026, on top of Yarthorn 1.2.1. The commit history shows them in detail.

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

Open [Actions](../../actions/workflows/build.yml), choose the latest successful run and download the `apk` file (you need to be signed in to GitHub).

These are test builds. Each one is signed with a new key, so make a backup, then uninstall the old build before installing a new one.

## Building

```
./gradlew assembleDebug
```

You need JDK 17 and Android SDK 35.

## Credits and license

Based on [Yarthorn](https://github.com/yarthorn/android). Licensed under [GPLv3](LICENSE).