import 'package:flutter/widgets.dart';

/// NX Home's user-visible text in English and Myanmar (Burmese).
///
/// The language follows the app locale: the phone's language, or the per-app
/// language chosen in Android Settings → Apps → NX Home → Language. In Myanmar,
/// numbers in dates, counts and percentages use Myanmar digits.
class NxStrings {
  const NxStrings(this.my);

  /// True when showing Myanmar text.
  final bool my;

  static const supportedLocales = [Locale('en'), Locale('my')];

  static NxStrings of(BuildContext context) =>
      NxStrings(Localizations.maybeLocaleOf(context)?.languageCode == 'my');

  String _t(String en, String my) => this.my ? my : en;

  /// Myanmar digits (၀–၉) in Myanmar, unchanged otherwise.
  String n(Object value) {
    final text = '$value';
    if (!my) return text;
    const digits = '၀၁၂၃၄၅၆၇၈၉';
    return text.replaceAllMapped(
      RegExp(r'[0-9]'),
      (m) => digits[int.parse(m[0]!)],
    );
  }

  // ---- Dates -------------------------------------------------------------------------
  static const _weekdaysEn = [
    'Monday',
    'Tuesday',
    'Wednesday',
    'Thursday',
    'Friday',
    'Saturday',
    'Sunday',
  ];
  static const _weekdaysMy = [
    'တနင်္လာ',
    'အင်္ဂါ',
    'ဗုဒ္ဓဟူး',
    'ကြာသပတေး',
    'သောကြာ',
    'စနေ',
    'တနင်္ဂနွေ',
  ];
  static const _monthsEn = [
    'January',
    'February',
    'March',
    'April',
    'May',
    'June',
    'July',
    'August',
    'September',
    'October',
    'November',
    'December',
  ];
  static const _monthsMy = [
    'ဇန်နဝါရီ',
    'ဖေဖော်ဝါရီ',
    'မတ်',
    'ဧပြီ',
    'မေ',
    'ဇွန်',
    'ဇူလိုင်',
    'ဩဂုတ်',
    'စက်တင်ဘာ',
    'အောက်တိုဘာ',
    'နိုဝင်ဘာ',
    'ဒီဇင်ဘာ',
  ];

  String weekday(DateTime d) => (my ? _weekdaysMy : _weekdaysEn)[d.weekday - 1];
  String month(DateTime d) => (my ? _monthsMy : _monthsEn)[d.month - 1];

  /// "Mon, Nov 23" / "တနင်္လာ၊ နိုဝင်ဘာ ၂၃"
  String shortDate(DateTime d) => my
      ? '${weekday(d)}၊ ${month(d)} ${n(d.day)}'
      : '${weekday(d).substring(0, 3)}, ${month(d).substring(0, 3)} ${d.day}';

  /// "23 November" / "နိုဝင်ဘာ ၂၃"
  String dayMonth(DateTime d) =>
      my ? '${month(d)} ${n(d.day)}' : '${d.day} ${month(d)}';

  String time(DateTime d) => n(
    '${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}',
  );

  // ---- Home, dock and search ----------------------------------------------------------
  String get searchApps => _t('Search apps', 'အက်ပ်များ ရှာရန်');
  String get allApps => _t('All apps', 'အက်ပ်အားလုံး');
  String get clearSearch => _t('Clear search', 'ရှာဖွေမှု ရှင်းရန်');
  String get noAppsFound => _t('No apps found', 'အက်ပ် မတွေ့ပါ');
  String get tryAnotherName =>
      _t('Try another name.', 'အခြားအမည်ဖြင့် ရှာကြည့်ပါ။');
  String homeScreen(int number) =>
      _t('Home screen $number', 'ပင်မစခရင် ${n(number)}');
  String get chooseDockApp => _t('Choose dock app', 'Dock အက်ပ် ရွေးရန်');
  String batteryPercent(String date, int battery) => _t(
    '$date, battery $battery percent',
    '$date၊ ဘက်ထရီ ${n(battery)} ရာခိုင်နှုန်း',
  );
  String hasNotifications(String label) =>
      _t('$label, has notifications', '$label၊ အသိပေးချက် ရှိသည်');
  String get appsNotLoaded =>
      _t('Your apps could not be loaded.', 'အက်ပ်များကို ဖွင့်၍ မရပါ။');
  String get tryAgain => _t('Try again', 'ထပ်ကြိုးစားရန်');
  String get retryWidgets => _t('Retry widgets', 'ဝစ်ဂျက်များ ပြန်ဖွင့်ရန်');

  // ---- App menu ----------------------------------------------------------------------
  String get addToHome => _t('Add to Home', 'ပင်မစခရင်သို့ ထည့်ရန်');
  String get removeFromHome => _t('Remove from Home', 'ပင်မစခရင်မှ ဖယ်ရန်');
  String get addToDock => _t('Add to dock', 'Dock သို့ ထည့်ရန်');
  String get removeFromDock => _t('Remove from dock', 'Dock မှ ဖယ်ရန်');
  String get appInfo => _t('App info', 'အက်ပ် အချက်အလက်');
  String get uninstall => _t('Uninstall', 'ဖြုတ်ရန်');
  String get remove => _t('Remove', 'ဖယ်ရန်');
  String placeInDock(String app) =>
      _t('Place $app in dock', '$app ကို Dock တွင် ထားရန်');
  String get emptySlot => _t('Empty slot', 'နေရာလွတ်');
  String addedToHome(String app, int screen) => _t(
    '$app added to Home screen $screen',
    '$app ကို ပင်မစခရင် ${n(screen)} တွင် ထည့်ပြီးပါပြီ',
  );

  // ---- Home settings sheet ---------------------------------------------------------------
  String get wallpaperStyle => _t('Wallpaper & style', 'နောက်ခံပုံနှင့် ပုံစံ');
  String get widgets => _t('Widgets', 'ဝစ်ဂျက်များ');
  String get homeSettings => _t('Home settings', 'ပင်မ ဆက်တင်များ');
  String get homeScreenGrid => _t('Home screen grid', 'အိုင်ကွန် ဇယားကွက်');
  String get grid4 => n('4 × 5');
  String get grid3 => _t('3 × 4 · larger', '${n('3 × 4')} · ပိုကြီး');
  String get addNewApps => _t(
    'Add new apps to Home screen',
    'အက်ပ်အသစ်များကို ပင်မစခရင်တွင် ထည့်ရန်',
  );
  String get backupLayout =>
      _t('Back up home layout', 'ပင်မ အပြင်အဆင်ကို အရန်သိမ်းရန်');
  String get restoreLayout =>
      _t('Restore home layout', 'ပင်မ အပြင်အဆင်ကို ပြန်ယူရန်');
  String get notificationDots => _t('Notification dots', 'အသိပေးချက် အစက်များ');
  String get on => _t('On', 'ဖွင့်ထားသည်');
  String get dotsOff => _t(
    'Off · allow Notification access for NX Home',
    'ပိတ်ထားသည် · NX Home ကို အသိပေးချက် ဝင်ရောက်ခွင့် ပေးပါ',
  );
  String get language => _t('Language', 'ဘာသာစကား');
  String get languageValue => _t('English', 'မြန်မာ');
  String get lockScreen => _t('Cute NX lock screen', 'Cute NX လော့ခ်စခရင်');
  String get lockScreenHint => _t(
    'Apply the matching sprout wallpaper',
    'ကိုက်ညီသော အပင်ပေါက်လေး နောက်ခံပုံကို သုံးရန်',
  );
  String get androidSettings => _t('Android settings', 'Android ဆက်တင်များ');

  // ---- Messages -----------------------------------------------------------------------
  String iconsMoved(int count) => count == 1
      ? _t(
          'An icon moved to the next screen to make room.',
          'နေရာလွတ်စေရန် အိုင်ကွန်တစ်ခုကို နောက်စခရင်သို့ ရွှေ့ထားပါသည်။',
        )
      : _t(
          '$count icons moved to the next screen to make room.',
          'နေရာလွတ်စေရန် အိုင်ကွန် ${n(count)} ခုကို နောက်စခရင်သို့ ရွှေ့ထားပါသည်။',
        );
  String get layoutNotSavedRetry => _t(
    'Your layout could not be saved. Please try again.',
    'အပြင်အဆင်ကို သိမ်း၍ မရပါ။ ထပ်ကြိုးစားပါ။',
  );
  String get widgetNotUpdated => _t(
    'The widget could not be updated. Please try again.',
    'ဝစ်ဂျက်ကို ပြင်ဆင်၍ မရပါ။ ထပ်ကြိုးစားပါ။',
  );
  String get noWidgets => _t(
    'No widgets are available from your installed apps.',
    'ထည့်သွင်းထားသော အက်ပ်များတွင် ဝစ်ဂျက် မရှိပါ။',
  );
  String get screenNotOpened =>
      _t('Android could not open that screen.', 'ထိုစခရင်ကို ဖွင့်၍ မရပါ။');
  String folderRemoved(String name) => _t(
    'Folder "$name" removed from Home',
    '"$name" ဖိုင်တွဲကို ပင်မစခရင်မှ ဖယ်လိုက်ပါပြီ',
  );
  String get pageFull => _t(
    'This page is full. Remove a shortcut to make room.',
    'ဤစခရင် ပြည့်နေပါပြီ။ နေရာရရန် အိုင်ကွန်တစ်ခု ဖယ်ပါ။',
  );
  String get alreadyInFolder => _t(
    'This app is already in the folder.',
    'ဤအက်ပ်သည် ဖိုင်တွဲထဲတွင် ရှိပြီးသား ဖြစ်သည်။',
  );
  String get folderFull =>
      _t('This folder is full.', 'ဤဖိုင်တွဲ ပြည့်နေပါပြီ။');
  String get screensFull => _t(
    'Your home screens are full. Remove a shortcut to add another.',
    'ပင်မစခရင်များ ပြည့်နေပါပြီ။ အသစ်ထည့်ရန် အိုင်ကွန်တစ်ခု ဖယ်ပါ။',
  );
  String get layoutSaved =>
      _t('Home layout saved.', 'ပင်မ အပြင်အဆင်ကို သိမ်းပြီးပါပြီ။');
  String get layoutNotSaved =>
      _t('The layout could not be saved.', 'အပြင်အဆင်ကို သိမ်း၍ မရပါ။');
  String get notALayout => _t(
    "That file isn't an NX Home layout.",
    'ဤဖိုင်သည် NX Home အပြင်အဆင် ဖိုင် မဟုတ်ပါ။',
  );
  String get layoutRestored =>
      _t('Home layout restored.', 'ပင်မ အပြင်အဆင်ကို ပြန်ယူပြီးပါပြီ။');
  String get layoutNotRestored =>
      _t('The layout could not be restored.', 'အပြင်အဆင်ကို ပြန်ယူ၍ မရပါ။');
  String get lockApplied => _t(
    'Cute NX lock wallpaper applied',
    'Cute NX လော့ခ် နောက်ခံပုံ ထားပြီးပါပြီ',
  );
  String get lockFailed => _t(
    'The lock wallpaper could not be changed',
    'လော့ခ် နောက်ခံပုံကို ပြောင်း၍ မရပါ',
  );

  // ---- Folders ------------------------------------------------------------------------
  String get folder => _t('Folder', 'ဖိုင်တွဲ');
  String get renameFolder => _t('Rename folder', 'ဖိုင်တွဲ အမည်ပြောင်းရန်');
  String get ungroupFolder => _t('Ungroup folder', 'ဖိုင်တွဲ ဖြည်ရန်');
  String get folderName => _t('Folder name', 'ဖိုင်တွဲ အမည်');
  String get closeFolder => _t('Close folder', 'ဖိုင်တွဲ ပိတ်ရန်');
  String get emptyFolder => _t(
    'No available apps in this folder.',
    'ဤဖိုင်တွဲတွင် အသုံးပြုနိုင်သော အက်ပ် မရှိပါ။',
  );
  String get moveOutOfFolder => _t('Move out of folder', 'ဖိုင်တွဲမှ ထုတ်ရန်');
  String get enterFolderName =>
      _t('Enter a name for the folder.', 'ဖိုင်တွဲအတွက် အမည် ထည့်ပါ။');
  String get cancel => _t('Cancel', 'မလုပ်တော့ပါ');
  String get save => _t('Save', 'သိမ်းရန်');

  // ---- Widgets ------------------------------------------------------------------------
  String get addWidget => _t('Add widget', 'ဝစ်ဂျက် ထည့်ရန်');
  String get configureWidget => _t('Configure widget', 'ဝစ်ဂျက် ပြင်ဆင်ရန်');
  String get resizeWidget => _t('Resize widget', 'ဝစ်ဂျက် အရွယ်ပြောင်းရန်');
  String get removeWidget => _t('Remove widget', 'ဝစ်ဂျက် ဖယ်ရန်');
  String get widgetUnavailable => _t('Widget unavailable', 'ဝစ်ဂျက် မရနိုင်ပါ');
  String holdToMove(String label) =>
      _t('Hold to move $label widget', '$label ဝစ်ဂျက်ကို ရွှေ့ရန် ဖိထားပါ');
  String manageWidget(String label) =>
      _t('Manage $label widget', '$label ဝစ်ဂျက် စီမံရန်');
  String resizeTitle(String label) =>
      _t('Resize $label', '$label အရွယ်ပြောင်းရန်');
  String sizeName(String key) => switch (key) {
    'Tall' => _t('Tall', 'မြင့်'),
    'Taller' => _t('Taller', 'ပိုမြင့်'),
    _ => _t('Default', 'မူလ'),
  };
  String dpTall(int height) => _t('$height dp tall', 'အမြင့် ${n(height)} dp');

  // ---- NX cards -------------------------------------------------------------------------
  String get clock => _t('Clock', 'နာရီ');
  String get wifi => 'Wi-Fi';
  String get battery => _t('Battery', 'ဘက်ထရီ');
  String get wifiTitle => _t('WI-FI', 'Wi-Fi');
  String get batteryTitle => _t('BATTERY', 'ဘက်ထရီ');
  String get connected => _t('Connected', 'ချိတ်ထားသည်');
  String get noWifi => _t('No Wi-Fi', 'Wi-Fi မရှိပါ');
  String get wifiConnected => _t('Wi-Fi connected', 'Wi-Fi ချိတ်ဆက်ထားသည်');
  String get unavailable => _t('Unavailable', 'မသိရပါ');
  String batteryLevel(int level) =>
      _t('Battery, $level percent', 'ဘက်ထရီ ${n(level)} ရာခိုင်နှုန်း');
  String get batteryUnknown =>
      _t('Battery level unavailable', 'ဘက်ထရီ အဆင့် မသိရပါ');
  String get openClock => _t('Open Clock', 'နာရီ ဖွင့်ရန်');
  String get openWifiSettings =>
      _t('Open Wi-Fi settings', 'Wi-Fi ဆက်တင် ဖွင့်ရန်');
}
