import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:share_link/l10n/app_localizations.dart';
import 'package:share_link/models/blocked_device.dart';
import 'package:share_link/screens/blocked_devices_screen.dart';
import 'package:share_link/theme.dart';

void main() {
  test('BlockedDevice parses the stored entry', () {
    final device = BlockedDevice.fromMap({
      'ip': '192.168.49.37',
      'mac': 'aa:bb:cc:dd:ee:01',
      'name': 'Ali',
      'blockedAt': 1700000000000,
    });
    expect(device.ip, '192.168.49.37');
    expect(device.mac, 'aa:bb:cc:dd:ee:01');
    expect(device.name, 'Ali');
    expect(
      device.blockedAt,
      DateTime.fromMillisecondsSinceEpoch(1700000000000),
    );
    expect(
      BlockedDevice.fromMap({'ip': 'x', 'blockedAt': 0}).blockedAt,
      isNull,
    );
  });

  Future<List<String>> pump(
    WidgetTester tester,
    Locale locale,
    List<BlockedDevice> start,
  ) async {
    final devices = [...start];
    final unblocked = <String>[];
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: buildTheme(Brightness.light),
        locale: locale,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: BlockedDevicesScreen(
          load: () async => [...devices],
          unblock: (ip) async {
            unblocked.add(ip);
            devices.removeWhere((d) => d.ip == ip);
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
    return unblocked;
  }

  final devices = [
    BlockedDevice(
      ip: '192.168.49.137',
      mac: 'aa:bb:cc:dd:ee:01',
      name: 'Samsung Galaxy S24 Ultra of a very long name',
      blockedAt: DateTime(2026, 11, 30),
    ),
    const BlockedDevice(ip: '192.168.49.80'),
  ];

  for (final locale in const [Locale('en'), Locale('ar')]) {
    testWidgets('Blocked devices fit a 320 px screen ($locale)', (
      tester,
    ) async {
      await pump(tester, locale, devices);
      expect(tester.takeException(), isNull);
      expect(find.text('192.168.49.80'), findsOneWidget);
    });
  }

  testWidgets('Unblock removes the device from the list', (tester) async {
    final unblocked = await pump(tester, const Locale('en'), devices);
    await tester.tap(find.text('Unblock').last);
    await tester.pumpAndSettle();
    expect(unblocked, ['192.168.49.80']);
    expect(find.text('192.168.49.80'), findsNothing);
  });

  testWidgets('Empty list says so', (tester) async {
    await pump(tester, const Locale('en'), const []);
    expect(find.text('No blocked devices.'), findsOneWidget);
  });
}
