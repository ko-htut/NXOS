"""Google apps that NX icon packs draw with their own icon: package -> kind (google_art.py).

The second kinds table in gen_dart.py SOURCES, next to the third-party table (apps.py). Package names are the
long-standing ids of Google's Play apps (and their Go / Lite / beta builds).

Left to NX Home's built-in kinds on purpose (nx_icons.dart matches them by package words, and the pack's own art for
that job is the right icon): Google Phone (`com.google.android.dialer` -> phone), Messages
(`...apps.messaging` -> messaging), Contacts, Calendar, Clock (`...deskclock`), Calculator, Camera
(`...GoogleCamera`), Recorder. Google Photos gets its own kind, so it does not look like NX Gallery.

ON_PHONE lists the Google apps with a launcher entry on the NX1 on 2026-11-28 (cmd package query-activities).
"""

# (kind, label, category, packages). The first package is the main one; the others are the same app's other builds.
APPS = [
    # Google and the Play Store
    ("play_store", "Play Store", "store", ["com.android.vending"]),
    ("google", "Google", "search", ["com.google.android.googlequicksearchbox", "com.google.android.apps.searchlite"]),
    ("gemini", "Gemini", "assistant", ["com.google.android.apps.bard"]),
    ("assistant", "Assistant", "assistant", ["com.google.android.apps.googleassistant"]),
    ("lens", "Lens", "search", ["com.google.ar.lens"]),
    # web, mail, maps
    ("chrome", "Chrome", "web", ["com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary"]),
    ("gmail", "Gmail", "mail", ["com.google.android.gm", "com.google.android.gm.lite"]),
    ("maps", "Maps", "maps", ["com.google.android.apps.maps", "com.google.android.apps.mapslite"]),
    ("earth", "Earth", "maps", ["com.google.earth"]),
    ("translate", "Translate", "tools", ["com.google.android.apps.translate"]),
    # video and music
    ("youtube", "YouTube", "video", ["com.google.android.youtube", "com.google.android.apps.youtube.mango"]),
    ("youtube_music", "YouTube Music", "music", ["com.google.android.apps.youtube.music"]),
    ("youtube_kids", "YouTube Kids", "video", ["com.google.android.apps.youtube.kids"]),
    ("google_tv", "Google TV", "video", ["com.google.android.videos"]),
    ("play_games", "Play Games", "games", ["com.google.android.play.games"]),
    ("play_books", "Play Books", "reading", ["com.google.android.apps.books"]),
    ("news", "Google News", "reading", ["com.google.android.apps.magazines"]),
    # files and work
    ("drive", "Drive", "files", ["com.google.android.apps.docs"]),
    ("docs", "Docs", "work", ["com.google.android.apps.docs.editors.docs"]),
    ("sheets", "Sheets", "work", ["com.google.android.apps.docs.editors.sheets"]),
    ("slides", "Slides", "work", ["com.google.android.apps.docs.editors.slides"]),
    ("keep", "Keep Notes", "work", ["com.google.android.keep"]),
    ("files_go", "Files by Google", "files", ["com.google.android.apps.nbu.files"]),
    ("google_photos", "Photos", "photos", ["com.google.android.apps.photos"]),
    ("snapseed", "Snapseed", "photos", ["com.niksoftware.snapseed"]),
    ("classroom", "Classroom", "work", ["com.google.android.apps.classroom"]),
    # talk
    ("meet", "Meet", "messaging", ["com.google.android.apps.tachyon", "com.google.android.apps.meetings"]),
    ("google_chat", "Google Chat", "messaging", ["com.google.android.apps.dynamite"]),
    # account, money, safety
    ("google_one", "Google One", "account", ["com.google.android.apps.subscriptions.red"]),
    ("wallet", "Wallet", "money", ["com.google.android.apps.walletnfcrel"]),
    ("authenticator", "Authenticator", "account", ["com.google.android.apps.authenticator2"]),
    ("find_hub", "Find Hub", "account", ["com.google.android.apps.adm"]),
    ("family_link", "Family Link", "account", ["com.google.android.apps.kids.familylink"]),
    # home, health, car, keyboard
    ("google_home", "Google Home", "home", ["com.google.android.apps.chromecast.app"]),
    ("fit", "Fit", "health", ["com.google.android.apps.fitness"]),
    ("android_auto", "Android Auto", "car", ["com.google.android.projection.gearhead"]),
    ("gboard", "Gboard", "tools", ["com.google.android.inputmethod.latin"]),
]

PREFIXES = {}

# Launcher activities seen on the NX1 (2026-11-28).
ON_PHONE = {
    "com.android.vending": "com.android.vending/.AssetBrowserActivity",
    "com.google.android.youtube": "com.google.android.youtube/.app.honeycomb.Shell$HomeActivity",
    "com.google.android.googlequicksearchbox": "com.google.android.googlequicksearchbox/.SearchActivity",
}


def package_kinds():
    out = {}
    for kind, _label, _category, packages in APPS:
        for p in packages:
            assert p not in out, p
            out[p] = kind
    return out


def markdown():
    rows = ["| Kind | App | Category | Package(s) | On the NX1 (2026-11-28) |", "|---|---|---|---|---|"]
    for kind, label, category, packages in APPS:
        pk = ", ".join(f"`{p}`" for p in packages)
        seen = "; ".join(f"yes: `{ON_PHONE[p]}`" for p in packages if p in ON_PHONE) or "no"
        rows.append(f"| `{kind}` | {label} | {category} | {pk} | {seen} |")
    return "\n".join(rows)


if __name__ == "__main__":
    print(markdown())
