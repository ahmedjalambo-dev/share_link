// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appTitle => 'Share Link';

  @override
  String get start => 'START';

  @override
  String get stop => 'STOP';

  @override
  String get statusStopped => 'Stopped';

  @override
  String get statusStarting => 'Starting…';

  @override
  String get statusRunning => 'Running';

  @override
  String get statusError => 'Error';

  @override
  String get hintStopped => 'Connect to Wi-Fi, then tap Start.';

  @override
  String get networkName => 'Network name';

  @override
  String get password => 'Password';

  @override
  String get proxyIp => 'Proxy IP';

  @override
  String get proxyPort => 'Proxy port';

  @override
  String get copy => 'Copy';

  @override
  String copied(String label) {
    return '$label copied';
  }

  @override
  String get connections => 'Connections';

  @override
  String get upload => 'Upload';

  @override
  String get download => 'Download';

  @override
  String get wifiLost => 'Wi-Fi lost. Sharing resumes when it\'s back.';

  @override
  String get permissionRequired => 'Sharing needs the Wi-Fi Direct permission.';

  @override
  String get settingsAction => 'Settings';

  @override
  String get errorPermissionDenied =>
      'Wi-Fi Direct permission denied. Allow it in the app settings.';

  @override
  String get errorLocationDisabled =>
      'Turn on Location. Android needs it for Wi-Fi Direct.';

  @override
  String get errorWifiDisabled => 'Turn on Wi-Fi and connect to a network.';

  @override
  String get errorWifiNotConnected =>
      'Connect this phone to a Wi-Fi network with internet.';

  @override
  String get errorP2pUnsupported => 'This phone does not support Wi-Fi Direct.';

  @override
  String get errorP2pBusy =>
      'Wi-Fi Direct is busy. Turn Wi-Fi off and on, then try again.';

  @override
  String get errorInvalidSettings => 'The network name or password is invalid.';

  @override
  String get errorServiceFailed => 'Could not start the background service.';

  @override
  String get errorPortInUse =>
      'Another app uses this port. Choose another one in Settings.';

  @override
  String get errorProxyFailed => 'Could not start the proxy server.';

  @override
  String get errorGeneric => 'Could not create the Wi-Fi Direct group.';

  @override
  String get openAppSettings => 'App settings';

  @override
  String get openLocationSettings => 'Location settings';

  @override
  String get openWifiSettings => 'Wi-Fi settings';

  @override
  String get qrTitle => 'Scan to join';

  @override
  String get qrCaption =>
      'Scan it with the other phone\'s camera to join the network.';

  @override
  String guideStep1(String ssid) {
    return 'Join \"$ssid\" in Wi-Fi settings, or scan the QR code.';
  }

  @override
  String guideStep2(String password) {
    return 'Password: $password';
  }

  @override
  String get guideStep3 =>
      'Open the network\'s settings (gear icon or long-press) → Advanced.';

  @override
  String guideStep4(String host, String port) {
    return 'Proxy: Manual, host $host, port $port. Save.';
  }

  @override
  String get guideStep5 => 'If it says \"No internet\", stay connected anyway.';

  @override
  String get guideNote =>
      'Browsers and most apps use the manual proxy, and Telegram has its own SOCKS5 setting. Calls don\'t go through the proxy.';

  @override
  String get settingsTitle => 'Settings';

  @override
  String get sectionNetwork => 'Wi-Fi Direct network';

  @override
  String networkNameHelper(String fullName) {
    return 'Full name: $fullName';
  }

  @override
  String get customNetworkUnsupported =>
      'On this Android version the name and password are set automatically. Only the port can change.';

  @override
  String get passwordHelper => '8–63 characters';

  @override
  String get showPassword => 'Show password';

  @override
  String get hidePassword => 'Hide password';

  @override
  String get generatePassword => 'Generate password';

  @override
  String get portHelper => '1024–65535 (default 8282)';

  @override
  String get save => 'Save';

  @override
  String get saved => 'Settings saved';

  @override
  String get restartToApply => 'Saved. Restart sharing to apply.';

  @override
  String get restart => 'Restart';

  @override
  String get sectionLanguage => 'Language';

  @override
  String get languageSystem => 'System';

  @override
  String get languageEnglish => 'English';

  @override
  String get languageArabic => 'العربية';

  @override
  String get batteryRestricted => 'Battery optimization is on';

  @override
  String get batteryRestrictedBody =>
      'Android may stop sharing when the screen is off.';

  @override
  String get batteryAllow => 'Allow';

  @override
  String get batteryUnrestricted => 'Battery optimization is off';

  @override
  String get batteryUnrestrictedBody =>
      'Sharing keeps running in the background.';

  @override
  String get errorInvalidName => 'Enter a network name.';

  @override
  String get errorNameTooLong => 'The name is too long.';

  @override
  String get errorInvalidPassword =>
      'Use 8–63 English letters, numbers or symbols.';

  @override
  String get errorInvalidPort => 'Use a port between 1024 and 65535.';

  @override
  String get sectionTile => 'Quick Settings tile';

  @override
  String get tileAddButton => 'Add Quick Settings tile';

  @override
  String get tileAddHint =>
      'Open Quick Settings, tap the pencil, and drag the Share Link tile in.';

  @override
  String get tileAdded => 'Tile added.';

  @override
  String get tileAlreadyAdded => 'The tile is already added.';

  @override
  String get tileNotAdded => 'The tile wasn\'t added.';

  @override
  String get guideTelegramTitle => 'Telegram';

  @override
  String guideTelegram(String host, String port) {
    return 'Settings → Data and Storage → Proxy Settings → Add Proxy → SOCKS5, with server $host and port $port.';
  }

  @override
  String get guideWhatsAppTitle => 'WhatsApp';

  @override
  String guideWhatsApp(String host) {
    return 'Settings → Storage and data → Proxy → Use proxy. Host $host, chat port 5222, media port 7777. Calls won\'t work.';
  }

  @override
  String get guideNoteWithWhatsApp =>
      'Browsers and most apps use the manual proxy, and Telegram and WhatsApp have their own proxy settings. Calls don\'t go through the proxy.';

  @override
  String get guideDnsTitle => 'If an app says it isn\'t connected';

  @override
  String guideDnsTip(String host) {
    return 'In this network\'s Wi-Fi settings, set DNS to Manual: keep $host and add 1.1.1.1. On iPhone: Wi-Fi → ⓘ → Configure DNS.';
  }

  @override
  String get navHome => 'Home';

  @override
  String get navConnect => 'Connect a device';

  @override
  String get showQr => 'QR code';

  @override
  String get howToConnect => 'How to connect';

  @override
  String get guideProxyTitle => 'Wi-Fi + manual proxy';

  @override
  String get guideProxySubtitle => 'Browsers and most apps';

  @override
  String get guideTelegramSubtitle => 'SOCKS5 proxy in Telegram\'s settings';

  @override
  String get guideWhatsAppSubtitle => 'Messages and media (no calls)';

  @override
  String get guideDnsSubtitle => 'Wallets and bank apps';

  @override
  String get chipHost => 'Host';

  @override
  String get chipPort => 'Port';

  @override
  String get chipChatPort => 'Chat port';

  @override
  String get chipMediaPort => 'Media port';

  @override
  String get chipDns1 => 'DNS 1';

  @override
  String get chipDns2 => 'DNS 2';

  @override
  String get qrPlaceholder => 'Start sharing to show the QR code.';

  @override
  String get goToHome => 'Go to Home';

  @override
  String get sectionAppearance => 'Appearance';

  @override
  String get themeTitle => 'Theme';

  @override
  String get themeSystem => 'System';

  @override
  String get themeLight => 'Light';

  @override
  String get themeDark => 'Dark';

  @override
  String get sectionDevice => 'Device';

  @override
  String get sectionAbout => 'About';

  @override
  String get version => 'Version';

  @override
  String get licenses => 'Open-source licences';

  @override
  String get sessionTime => 'Session time';

  @override
  String totalAmount(String size) {
    return '$size total';
  }

  @override
  String get devicesTitle => 'Connected devices';

  @override
  String get devicesEmpty => 'Devices appear here when they use the internet.';

  @override
  String get deviceUnnamed => 'Device';

  @override
  String get deviceRename => 'Rename';

  @override
  String get deviceNickname => 'Device name';

  @override
  String get deviceNicknameHelper => 'Leave empty to use its own name.';

  @override
  String get deviceBlocked => 'Blocked';

  @override
  String get band => 'Wi-Fi band';

  @override
  String get bandAuto => 'Automatic (recommended)';

  @override
  String get band24 => '2.4 GHz · reaches farther';

  @override
  String get band5 => '5 GHz · faster up close';

  @override
  String get bandNotHonored =>
      'Couldn\'t use the chosen band, so the phone picked one that suits the current Wi-Fi.';

  @override
  String get networkRecovering =>
      'Restarting the network… The other phones rejoin by themselves.';

  @override
  String get sectionAlerts => 'Alerts';

  @override
  String get noInternetAlert => 'Alert when there\'s no internet';

  @override
  String get noInternetAlertBody =>
      'Shows an alert when this phone\'s Wi-Fi has no internet.';

  @override
  String get noInternetHere =>
      'The Wi-Fi is connected but has no internet right now.';

  @override
  String get channelMismatch =>
      'The network is on another channel than your Wi-Fi, which slows this phone\'s internet.';

  @override
  String get bandOtherHint =>
      'May slow this phone\'s internet if your Wi-Fi is on the other band.';

  @override
  String get errorSubnetConflict =>
      'Your Wi-Fi uses the same addresses as Wi-Fi Direct (192.168.49.x), so it can\'t be shared. Change the router\'s addresses.';

  @override
  String get deviceBlock => 'Block';

  @override
  String get deviceBlockConfirm =>
      'It won\'t get internet until you unblock it (here or in Settings).';

  @override
  String get deviceUnblock => 'Unblock';

  @override
  String get blockedDevicesTitle => 'Blocked devices';

  @override
  String get blockedEmpty => 'No blocked devices.';

  @override
  String blockedOn(String date) {
    return 'Blocked on $date';
  }

  @override
  String get waysTitle => 'Ways to connect';

  @override
  String get waysSubtitle => 'Works on any phone, including iPhone.';

  @override
  String get vpnBlocking =>
      'A VPN on this phone is blocking sharing. Turn it off, or exclude Share Link in its settings.';

  @override
  String get openVpnSettings => 'VPN settings';
}
