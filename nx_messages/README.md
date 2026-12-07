# NX Messages

SMS and MMS: thread list, conversation view, compose, picture MMS download / send / store, quick reply from notifications (`RespondService`), cell broadcasts.

| | |
|---|---|
| Package | `dev.nx1.messages` |
| Version | 1.1.1 (versionCode 5) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXMessages`. Holds the SMS role once the user makes it default (in-app "Make default"); NXIdentity sets `config_defaultSms` = `dev.nx1.messages` for a new phone. Stock Messaging's `ConversationListActivity` launcher is turned off but the app stays installed.

## Components

| Type | Class |
|---|---|
| Activity | `.ThreadsActivity` |
| Activity | `.ConversationActivity` |
| Receiver | `.SmsDeliverReceiver` |
| Receiver | `.MmsReceiver` |
| Receiver | `.SentReceiver` |
| Receiver | `.MmsDownloadedReceiver` |
| Receiver | `.MmsSentReceiver` |
| Provider | `.MmsFiles` |
| Service | `.RespondService` |

## Permissions

`READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`, `READ_CELL_BROADCASTS`, `READ_CONTACTS`, `POST_NOTIFICATIONS`

## Build and install

```bash
cd nx_messages
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- 1.1.1 fixes the download timeout, stale "downloading" bubble, picture snippets and adds `READ_CELL_BROADCASTS`.
