<p align="center"><img src="docs/cover.png" alt="Yarthorn for Android: chat list, a chat and a group in the dark theme"></p>

<p align="center">
<a href="https://github.com/yarthorn/android/releases/latest"><img src="docs/download.svg" height="58" alt="Download APK"></a>
</p>

<p align="center">
<a href="https://github.com/yarthorn/desktop">Windows version</a> · <a href="#before-you-rely-on-it">What to know first</a> · <a href="#building">Build it yourself</a>
</p>

---

Yarthorn is a messenger for XMPP. Create an account right in the app, or sign in with one you have, and write to people on other servers, the way e-mail works. No phone number and no Yarthorn account: your server is the only one you deal with.

<table>
<tr>
<td width="50%" valign="top">
<img src="docs/groups.png" alt="Group chat in the dark theme">
<h3>Encrypted groups</h3>
OMEMO for private chats, groups and files. If someone in a group can't read your message, it says who, right under it.
</td>
<td width="50%" valign="top">
<img src="docs/calls.png" alt="Voice call screens">
<h3>Calls</h3>
Audio, video and screen sharing, straight between the two devices. Compatible with Conversations.
</td>
</tr>
<tr>
<td width="50%" valign="top">
<img src="docs/themes.png" alt="Light and dark theme">
<h3>Light, dark, six colors</h3>
Follows the system or stays the way you set it. Pure black for AMOLED screens. Your own chat background if you like.
</td>
<td width="50%" valign="top">
<img src="docs/backup.png" alt="Backup screen">
<h3>Take your chats with you</h3>
One password-protected file with messages and keys. Opens on a new phone and in the desktop app.
</td>
</tr>
</table>

### And the rest

Voice messages and round videos. Stickers, reactions, replies, editing. Pinned messages for everyone in the chat. Scheduled and silent messages. Search in one chat or in all of them. History from the server and several devices on one account. App lock with a code or a fingerprint. English, Ukrainian, Russian.

### Strangers

Messages, calls and group invitations from people you don't know go to Requests. Until you accept, they can't see if you are online or have read the message, and their calls don't ring. Blocking works on all your devices.

### Coming from Conversations?

Make a backup there, choose "Restore from backup" on the Yarthorn sign-in screen and open the `.ceb` file. Messages, groups and encryption keys move over. There is a way back too, in Settings, Backup.

After moving, don't use both apps on the same account: two apps with one set of keys break encryption.

## Before you rely on it

The app is new. Things to keep in mind:

<table>
<tr><td valign="top" nowrap><b>Audit</b></td><td>Nobody has checked the code independently.</td></tr>
<tr><td valign="top" nowrap><b>New keys</b></td><td>You see a notice when a contact gets a new device, but messages are not held back. Fingerprints are in the profile, compare them if it matters. A new device on your own account is not announced yet.</td></tr>
<tr><td valign="top" nowrap><b>No keys</b></td><td>If a contact has no OMEMO keys, your messages wait until you allow plain text in that chat. A closed lock on a message means it was encrypted.</td></tr>
<tr><td valign="top" nowrap><b>Your IP</b></td><td>Calls are direct, so the other side can see it. Link previews show it to the site, you can turn them off. If your server has no STUN, Google's public one is used. The daily check for a new version goes to GitHub, you can turn it off in Settings, About. The sign-up form loads its server list from yarthorn.github.io, also on GitHub.</td></tr>
<tr><td valign="top" nowrap><b>The server</b></td><td>It still sees who you talk to and when.</td></tr>
</table>

## Check the APK

Every release is signed with the same key. Compare the SHA-256 with `apksigner verify --print-certs`:

```
35:3A:58:17:15:30:92:51:C9:89:AF:6B:3C:39:FA:01:EA:A0:84:5F:E9:40:0C:7D:DA:40:AC:F6:CC:77:AF:73
```

## Building

Open the folder in Android Studio and press Run, or:

```
./gradlew assembleDebug
```

You need JDK 17 and Android SDK 35.

## Found a bug?

[Open an issue](https://github.com/yarthorn/android/issues) with the app version, your phone model and the server software if you know it. Please remove real addresses from logs.

## License

[GPLv3](LICENSE). Built on [Smack](https://github.com/igniterealtime/Smack), libsignal, WebRTC and Jetpack Compose. The font is Roboto (OFL).
