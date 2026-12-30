import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:share_link/l10n/app_localizations.dart';
import 'package:share_link/models/share_status.dart';
import 'package:share_link/theme.dart';
import 'package:share_link/widgets/share_panel.dart';

void main() {
  test('ShareStatus reads the VPN alert, off by default', () {
    expect(ShareStatus.fromMap({'vpnBlocking': true}).vpnBlocking, isTrue);
    expect(ShareStatus.fromMap({}).vpnBlocking, isFalse);
  });

  late MockStreamHandlerEventSink status;
  Map<String, Object?> running({required bool vpnBlocking}) => {
    'status': 'running',
    'ssid': 'DIRECT-ab-ShareLink',
    'passphrase': 'secret123',
    'vpnBlocking': vpnBlocking,
  };

  Future<List<MethodCall>> pump(WidgetTester tester, Locale locale) async {
    final calls = <MethodCall>[];
    final messenger = tester.binding.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(
      const MethodChannel('share_link/control'),
      (call) async {
        calls.add(call);
        return null;
      },
    );
    messenger.setMockStreamHandler(
      const EventChannel('share_link/status'),
      MockStreamHandler.inline(
        onListen: (_, events) {
          status = events;
          events.success(running(vpnBlocking: true));
        },
      ),
    );
    tester.view.physicalSize = const Size(320, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: buildTheme(Brightness.light),
        locale: locale,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(
            child: SharePanel(onShowGuide: () {}, onOpenSettings: () {}),
          ),
        ),
      ),
    );
    // Not pumpAndSettle: the power button pulses for as long as sharing runs.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    return calls;
  }

  for (final locale in const [Locale('en'), Locale('ar')]) {
    testWidgets('VPN alert shows while blocked, then goes away ($locale)', (
      tester,
    ) async {
      final l = lookupAppLocalizations(locale);
      final calls = await pump(tester, locale);
      expect(tester.takeException(), isNull);
      expect(find.text(l.vpnBlocking), findsOneWidget);

      await tester.tap(find.text(l.openVpnSettings));
      expect(calls.single.method, 'openSystemSettings');
      expect(calls.single.arguments, {'target': 'vpn'});

      status.success(running(vpnBlocking: false));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      expect(find.text(l.vpnBlocking), findsNothing);
      await tester.pumpWidget(const SizedBox());
    });
  }
}
