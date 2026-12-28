import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:share_link/app_theme_mode.dart';
import 'package:share_link/models/share_settings.dart';
import 'package:share_link/models/share_status.dart';
import 'package:share_link/utils/format.dart';
import 'package:share_link/l10n/app_localizations.dart';
import 'package:share_link/utils/messages.dart';

void main() {
  test('ShareStatus parses a running snapshot', () {
    final status = ShareStatus.fromMap({
      'status': 'running',
      'ssid': 'DIRECT-ab-ShareLink',
      'passphrase': 'secret123',
      'ownerIp': '192.168.49.1',
      'port': 8282,
    });

    expect(status.kind, ShareStatusKind.running);
    expect(status.isActive, isTrue);
    expect(status.ssid, 'DIRECT-ab-ShareLink');
    expect(status.port, 8282);
    expect(status.activeConnections, 0);
    expect(status.upstreamAvailable, isTrue);
  });

  test('ShareStatus parses proxy stats', () {
    final status = ShareStatus.fromMap({
      'status': 'running',
      'activeConnections': 3,
      'bytesUp': 2048,
      'bytesDown': 5 * 1024 * 1024,
      'upstreamAvailable': false,
    });
    expect(status.activeConnections, 3);
    expect(status.bytesDown, 5 * 1024 * 1024);
    expect(status.upstreamAvailable, isFalse);
  });

  test('ShareStatus falls back to stopped for unknown values', () {
    final status = ShareStatus.fromMap({'status': 'weird'});
    expect(status.kind, ShareStatusKind.stopped);
    expect(status.isActive, isFalse);
  });

  test('WhatsApp proxy status flag parses and defaults to off', () {
    expect(ShareStatus.fromMap({'whatsAppProxy': true}).whatsAppProxy, isTrue);
    expect(ShareStatus.fromMap({}).whatsAppProxy, isFalse);
  });

  test('formatBytes picks a readable unit', () {
    expect(formatBytes(512), '512 B');
    expect(formatBytes(1536), '1.5 KB');
    expect(formatBytes(5 * 1024 * 1024), '5.0 MB');
    expect(formatBytes(200 * 1024 * 1024), '200 MB');
  });

  test('ShareStatus parses the connected devices', () {
    final status = ShareStatus.fromMap({
      'devices': [
        {
          'address': '192.168.49.37',
          'name': 'Redmi Note 14',
          'bytesDown': 5000,
          'speedDown': 1024,
          'connections': 2,
        },
        {'address': '192.168.49.80', 'nickname': 'Ali', 'blocked': true},
        'junk',
      ],
    });
    expect(status.devices, hasLength(2));
    final redmi = status.devices[0];
    expect(redmi.displayName, 'Redmi Note 14');
    expect(redmi.bytesDown, 5000);
    expect(redmi.active, isTrue);
    final ali = status.devices[1];
    expect(ali.displayName, 'Ali');
    expect(ali.blocked, isTrue);
    expect(ali.active, isFalse);
    expect(ShareStatus.fromMap({}).devices, isEmpty);
    expect(
      const ConnectedDevice(address: 'x', name: 'A', nickname: 'B').displayName,
      'B',
    );
    expect(const ConnectedDevice(address: 'x').displayName, isNull);
  });

  test(
    'Wi-Fi band: setting defaults to auto, status reports the real band',
    () {
      expect(ShareSettingsData.fromMap({}).band, 'auto');
      expect(ShareSettingsData.fromMap({'band': '5'}).band, '5');

      final status = ShareStatus.fromMap({
        'band': '2.4',
        'bandNotHonored': true,
      });
      expect(status.band, '2.4');
      expect(status.bandNotHonored, isTrue);
      expect(ShareStatus.fromMap({}).band, isNull);
      expect(ShareStatus.fromMap({}).bandNotHonored, isFalse);
      expect(
        ShareStatus.fromMap({'channelMismatch': true}).channelMismatch,
        isTrue,
      );
      expect(ShareStatus.fromMap({}).channelMismatch, isFalse);
      expect(ShareStatus.fromMap({'recovering': true}).recovering, isTrue);
      expect(ShareStatus.fromMap({}).recovering, isFalse);
      expect(formatBand('5'), '5 GHz');
      expect(ltrIsolate('87.5 KB'), '\u206687.5 KB\u2069');
    },
  );

  test('No-internet alert setting defaults to on', () {
    expect(ShareSettingsData.fromMap({}).noInternetAlert, isTrue);
    expect(
      ShareSettingsData.fromMap({'noInternetAlert': false}).noInternetAlert,
      isFalse,
    );
    expect(ShareSettingsData.fromMap({'blockedCount': 3}).blockedCount, 3);
  });

  test('Sharing errors have messages', () {
    final l = lookupAppLocalizations(const Locale('en'));
    expect(shareErrorMessage(l, 'wifi_subnet_conflict'), l.errorSubnetConflict);
    expect(shareErrorMessage(l, 'port_in_use'), l.errorPortInUse);
    expect(shareErrorMessage(l, 'something_new'), l.errorGeneric);
  });

  test('ShareStatus reports missing internet', () {
    expect(ShareStatus.fromMap({}).upstreamInternet, isTrue);
    expect(
      ShareStatus.fromMap({'upstreamInternet': false}).upstreamInternet,
      isFalse,
    );
  });

  test('formatSpeed never goes below KB/s', () {
    expect(formatSpeed(0), '0 KB/s');
    expect(formatSpeed(512), '0.5 KB/s');
    expect(formatSpeed(85 * 1024), '85 KB/s');
    expect(formatSpeed(1258291), '1.2 MB/s');
  });

  test('formatDuration shows hours only when needed', () {
    expect(formatDuration(const Duration(seconds: 5)), '0:05');
    expect(formatDuration(const Duration(minutes: 4, seconds: 5)), '4:05');
    expect(
      formatDuration(const Duration(hours: 1, minutes: 2, seconds: 33)),
      '1:02:33',
    );
  });

  test('Statuses parse live speed and session start', () {
    final share = ShareStatus.fromMap({
      'speedUp': 1024,
      'speedDown': 4096,
      'startedAt': 1700000000000,
    });
    expect(share.speedUp, 1024);
    expect(share.speedDown, 4096);
    expect(share.startedAt, DateTime.fromMillisecondsSinceEpoch(1700000000000));
    expect(ShareStatus.fromMap({}).startedAt, isNull);
  });

  test('wifiQrPayload builds a WPA QR string', () {
    expect(
      wifiQrPayload('DIRECT-ab-ShareLink', 'secret123'),
      'WIFI:T:WPA;S:DIRECT-ab-ShareLink;P:secret123;;',
    );
  });

  test('wifiQrPayload escapes special characters', () {
    expect(
      wifiQrPayload(r'a;b,c:d"e\f', 'p;w'),
      r'WIFI:T:WPA;S:a\;b\,c\:d\"e\\f;P:p\;w;;',
    );
  });

  test('AppThemeMode maps stored codes, defaulting to system', () {
    expect(AppThemeMode.fromCode('light'), ThemeMode.light);
    expect(AppThemeMode.fromCode('dark'), ThemeMode.dark);
    expect(AppThemeMode.fromCode('system'), ThemeMode.system);
    expect(AppThemeMode.fromCode('bogus'), ThemeMode.system);
  });

  test('ShareSettingsData reads the theme mode, defaulting to system', () {
    expect(ShareSettingsData.fromMap({'themeMode': 'dark'}).themeMode, 'dark');
    expect(ShareSettingsData.fromMap({}).themeMode, 'system');
  });
}
