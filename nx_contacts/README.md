# NX Contacts

Contact list with search, contact details and add / edit through `ContactsContract`.

| | |
|---|---|
| Package | `dev.nx1.contacts` |
| Version | 1.0.2 (versionCode 3) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXContactsApp`. Stock Contacts' `PeopleActivity` is turned off; `APP_CONTACTS` opens NX Contacts. The stock Contacts provider stays.

## Components

| Type | Class |
|---|---|
| Activity | `.ContactsActivity` |
| Activity | `.PersonActivity` |
| Activity | `.EditActivity` |

## Permissions

`READ_CONTACTS`, `WRITE_CONTACTS`

## Build and install

```bash
cd nx_contacts
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).
