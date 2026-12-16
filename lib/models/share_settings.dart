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
    required this.apiLevel,
    required this.customNetworkSupported,
    this.band = 'auto',
    this.noInternetAlert = true,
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
      apiLevel: map['apiLevel'] as int? ?? 0,
      customNetworkSupported: map['customNetworkSupported'] == true,
      band: map['band'] as String? ?? 'auto',
      noInternetAlert: map['noInternetAlert'] != false,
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

  /// Show an alert when this phone's Wi-Fi has no internet.
  final bool noInternetAlert;

  /// How many devices are blocked for good.
  final int blockedCount;

  /// `system`, `en` or `ar`.
  final String language;

  /// `system`, `light` or `dark`.
  final String themeMode;

  /// Android API level of this phone.
  final int apiLevel;

  /// Custom name/password need Android 10+; older versions get an auto-generated group.
  final bool customNetworkSupported;

  String get fullSsid => ssidPrefix + networkName;
}
