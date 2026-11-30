import 'package:flutter/services.dart';

import '../models/blocked_device.dart';
import '../models/client_status.dart';
import '../models/share_settings.dart';
import '../models/share_status.dart';

class PermissionResult {
  const PermissionResult({
    required this.granted,
    required this.notificationsGranted,
    required this.permanentlyDenied,
  });

  factory PermissionResult.fromMap(Map<Object?, Object?> map) {
    return PermissionResult(
      granted: map['granted'] == true,
      notificationsGranted: map['notificationsGranted'] == true,
      permanentlyDenied: map['permanentlyDenied'] == true,
    );
  }

  final bool granted;
  final bool notificationsGranted;
  final bool permanentlyDenied;
}

/// Thin wrapper over the native MethodChannel (commands) and EventChannel (status).
class ShareChannel {
  static const _control = MethodChannel('share_link/control');
  static const _status = EventChannel('share_link/status');
  static const _clientStatus = EventChannel('share_link/client_status');

  static final Stream<ShareStatus> statusStream = _status
      .receiveBroadcastStream()
      .map((event) => ShareStatus.fromMap(event as Map<Object?, Object?>));

  static Future<ShareStatus> getStatus() async {
    final map = await _control.invokeMapMethod<Object?, Object?>('getStatus');
    return map == null ? ShareStatus.stopped : ShareStatus.fromMap(map);
  }

  /// Returns false if a pre-start check failed; the reason arrives on [statusStream].
  static Future<bool> start() async =>
      await _control.invokeMethod<bool>('start') ?? false;

  static Future<void> stop() => _control.invokeMethod<void>('stop');

  static Future<PermissionResult> checkPermissions() async {
    final map = await _control.invokeMapMethod<Object?, Object?>(
      'checkPermissions',
    );
    return PermissionResult.fromMap(map ?? const {});
  }

  static Future<PermissionResult> requestPermissions() async {
    final map = await _control.invokeMapMethod<Object?, Object?>(
      'requestPermissions',
    );
    return PermissionResult.fromMap(map ?? const {});
  }

  /// [target] is one of `location`, `wifi` or `app`.
  static Future<void> openSystemSettings(String target) =>
      _control.invokeMethod<void>('openSystemSettings', {'target': target});

  /// Stops sharing, waits for the service to wind down, then starts again.
  static Future<void> restart() async {
    await stop();
    for (var i = 0; i < 25; i++) {
      if (!(await getStatus()).isActive) break;
      await Future<void>.delayed(const Duration(milliseconds: 200));
    }
    await start();
  }

  static Future<ShareSettingsData> getSettings() async {
    final map = await _control.invokeMapMethod<Object?, Object?>('getSettings');
    return ShareSettingsData.fromMap(map ?? const {});
  }

  /// Throws a [PlatformException] whose code is `invalid_name`, `name_too_long`,
  /// `invalid_password` or `invalid_port` when validation fails.
  static Future<ShareSettingsData> saveSettings({
    required String networkName,
    required String passphrase,
    required int port,
  }) async {
    final map = await _control.invokeMapMethod<Object?, Object?>(
      'saveSettings',
      {'networkName': networkName, 'passphrase': passphrase, 'port': port},
    );
    return ShareSettingsData.fromMap(map ?? const {});
  }

  /// [language] is `system`, `en` or `ar`.
  static Future<void> setLanguage(String language) =>
      _control.invokeMethod<void>('setLanguage', {'language': language});

  /// `auto`, `2.4` or `5`; applies the next time sharing starts.
  static Future<void> setBand(String band) =>
      _control.invokeMethod<void>('setBand', {'band': band});

  static Future<void> setNoInternetAlert(bool enabled) =>
      _control.invokeMethod<void>('setNoInternetAlert', {'enabled': enabled});

  static Future<void> setTellBlockedDevices(bool enabled) => _control
      .invokeMethod<void>('setTellBlockedDevices', {'enabled': enabled});

  static Future<void> setThemeMode(String themeMode) =>
      _control.invokeMethod<void>('setThemeMode', {'themeMode': themeMode});

  /// Version name and build number of the installed app.
  static Future<({String version, int build})> getAppInfo() async {
    final map = await _control.invokeMapMethod<Object?, Object?>('getAppInfo');
    return (
      version: map?['version'] as String? ?? '',
      build: map?['build'] as int? ?? 0,
    );
  }

  static Future<bool> isIgnoringBatteryOptimizations() async =>
      await _control.invokeMethod<bool>('isIgnoringBatteryOptimizations') ??
      false;

  static Future<void> requestIgnoreBatteryOptimizations() =>
      _control.invokeMethod<void>('requestIgnoreBatteryOptimizations');

  // Client mode (Phone B)

  static Future<ClientStatus> getClientStatus() async {
    final map = await _control.invokeMapMethod<Object?, Object?>(
      'getClientStatus',
    );
    return map == null ? ClientStatus.disconnected : ClientStatus.fromMap(map);
  }

  static final Stream<ClientStatus> clientStatusStream = _clientStatus
      .receiveBroadcastStream()
      .map((event) => ClientStatus.fromMap(event as Map<Object?, Object?>));

  /// Shows Android's VPN "Connection request" dialog if needed; true when allowed.
  static Future<bool> prepareVpn() async =>
      await _control.invokeMethod<bool>('prepareVpn') ?? false;

  /// Saves the connection details and starts client mode. Returns false if a
  /// pre-check failed (the reason arrives on [clientStatusStream]); throws a
  /// [PlatformException] with a settings error code if a value is invalid.
  static Future<bool> connectClient({
    required int port,
    required String ssid,
    required String passphrase,
    required bool autoJoin,
  }) async =>
      await _control.invokeMethod<bool>('connectClient', {
        'port': port,
        'ssid': ssid,
        'passphrase': passphrase,
        'autoJoin': autoJoin,
      }) ??
      false;

  /// Android 13+ prompt to add the Quick Settings tile. Returns `added`,
  /// `alreadyAdded`, `notAdded`, `error` or `unsupported` (below Android 13).
  static Future<String> requestAddTile() async =>
      await _control.invokeMethod<String>('requestAddTile') ?? 'error';

  static Future<void> disconnectClient() =>
      _control.invokeMethod<void>('disconnectClient');

  // Devices list (Phone A)

  /// Blocks a device for good (it stays blocked in later sessions) or unblocks
  /// it. Returns false for a block while sharing isn't running.
  static Future<bool> setDeviceBlocked(String address, bool blocked) async =>
      await _control.invokeMethod<bool>('setDeviceBlocked', {
        'address': address,
        'blocked': blocked,
      }) ??
      false;

  /// Devices blocked for good, newest last.
  static Future<List<BlockedDevice>> getBlockedDevices() async {
    final list = await _control.invokeListMethod<Object?>('getBlockedDevices');
    return [
      for (final item in list ?? const [])
        if (item is Map) BlockedDevice.fromMap(item),
    ];
  }

  /// Unblocks a device; also works while sharing is off.
  static Future<void> unblockDevice(String ip) => setDeviceBlocked(ip, false);

  /// Saves a nickname for the device at [address]; an empty one removes it.
  static Future<void> renameDevice(String address, String nickname) =>
      _control.invokeMethod<void>('renameDevice', {
        'address': address,
        'nickname': nickname,
      });
}
