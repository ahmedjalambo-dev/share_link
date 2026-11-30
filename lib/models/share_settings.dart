import '../utils/constants.dart';

/// User settings stored on the native side (see ShareSettings.kt).
class ShareSettingsData {
  const ShareSettingsData({
    required this.ssidPrefix,
    required this.networkName,
    required this.passphrase,
    required this.port,
    required this.language,
    required this.themeMode,
    required this.mode,
    required this.clientPort,
    required this.clientSsid,
    required this.clientPassphrase,
    required this.clientAutoJoin,
    required this.apiLevel,
    required this.customNetworkSupported,
    this.band = 'auto',
    this.noInternetAlert = true,
    this.tellBlockedDevices = false,
    this.blockedCount = 0,
  });

  factory ShareSettingsData.fromMap(Map<Object?, Object?> map) {
    return ShareSettingsData(
      ssidPrefix: map['ssidPrefix'] as String? ?? 'DIRECT-',
      networkName: map['networkName'] as String? ?? '',
      passphrase: map['passphrase'] as String? ?? '',
      port: map['port'] as int? ?? kDefaultPort,
      language: map['language'] as String? ?? 'system',
      themeMode: map['themeMode'] as String? ?? 'system',
      mode: map['mode'] as String? ?? 'share',
      clientPort: map['clientPort'] as int? ?? kDefaultPort,
      clientSsid: map['clientSsid'] as String? ?? '',
      clientPassphrase: map['clientPassphrase'] as String? ?? '',
      clientAutoJoin: map['clientAutoJoin'] != false,
      apiLevel: map['apiLevel'] as int? ?? 0,
      customNetworkSupported: map['customNetworkSupported'] == true,
      band: map['band'] as String? ?? 'auto',
      noInternetAlert: map['noInternetAlert'] != false,
      tellBlockedDevices: map['tellBlockedDevices'] == true,
      blockedCount: map['blockedCount'] as int? ?? 0,
    );
  }

  /// "DIRECT-xy-", required by Android for custom group names.
  final String ssidPrefix;
  final String networkName;
  final String passphrase;
  final int port;

  /// Wi-Fi Direct band: `auto`, `2.4` or `5` (Android 10+).
  final String band;

  /// Show an alert when the Wi-Fi (this phone's, or the sharing phone's in
  /// Receive mode) has no internet.
  final bool noInternetAlert;

  /// Sharing phone: a device cut off from the devices list sees that it's blocked.
  final bool tellBlockedDevices;

  /// How many devices are blocked for good.
  final int blockedCount;

  /// `system`, `en` or `ar`.
  final String language;

  /// `system`, `light` or `dark`.
  final String themeMode;

  /// Last thing started: `share` (Phone A) or `connect` (Phone B); the Quick Settings tile follows it.
  final String mode;

  /// Phone A's proxy port, as last entered on Phone B.
  final int clientPort;

  /// Phone A's network name as entered on Phone B; may be empty from Android 10
  /// (Android then shows a list of DIRECT- networks).
  final String clientSsid;
  final String clientPassphrase;

  /// Join Phone A's network from the app when CONNECT is tapped.
  final bool clientAutoJoin;

  /// Android API level of this phone.
  final int apiLevel;

  /// Android 10+ can show a network picker, so the network name is optional.
  bool get canPickNetwork => apiLevel >= 29;

  /// Custom name/password need Android 10+; older versions get an auto-generated group.
  final bool customNetworkSupported;

  String get fullSsid => ssidPrefix + networkName;
}
