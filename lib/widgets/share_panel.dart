import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../l10n/app_localizations.dart';
import '../models/share_status.dart';
import '../services/share_channel.dart';
import 'devices_card.dart';
import 'error_card.dart';
import 'network_card.dart';
import 'power_button.dart';
import 'qr_sheet.dart';
import 'stats_card.dart';
import 'status_banner.dart';

/// Share mode (Phone A): the power button, then the network and live stats while running.
/// The QR opens in a bottom sheet and the full guide lives in the Connect a device tab.
class SharePanel extends StatefulWidget {
  const SharePanel({
    super.key,
    required this.onShowGuide,
    required this.onOpenSettings,
    this.noInternetAlert = true,
  });

  /// Switches to the Connect a device tab.
  final VoidCallback onShowGuide;

  /// Switches to the Settings tab (from the band notice).
  final VoidCallback onOpenSettings;

  /// Show the "Wi-Fi has no internet" alert (a setting).
  final bool noInternetAlert;

  @override
  State<SharePanel> createState() => _SharePanelState();
}

class _SharePanelState extends State<SharePanel> {
  ShareStatus _status = ShareStatus.stopped;
  StreamSubscription<ShareStatus>? _subscription;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _subscription = ShareChannel.statusStream.listen((status) {
      setState(() => _status = status);
    });
  }

  @override
  void dispose() {
    _subscription?.cancel();
    super.dispose();
  }

  Future<void> _toggle() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      if (_status.isActive) {
        await ShareChannel.stop();
        return;
      }
      final permissions = await ShareChannel.requestPermissions();
      if (!permissions.granted) {
        _showPermissionDenied(permissions.permanentlyDenied);
        return;
      }
      await ShareChannel.start();
    } on PlatformException catch (e) {
      _showSnack(e.message ?? e.code);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _showSnack(String message, {SnackBarAction? action}) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message), action: action));
  }

  void _showPermissionDenied(bool permanently) {
    final l = AppLocalizations.of(context);
    _showSnack(
      l.permissionRequired,
      action: permanently
          ? SnackBarAction(
              label: l.settingsAction,
              onPressed: () => ShareChannel.openSystemSettings('app'),
            )
          : null,
    );
  }

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final (state, statusLabel) = switch (_status.kind) {
      ShareStatusKind.stopped => (PowerState.idle, l.statusStopped),
      ShareStatusKind.starting => (PowerState.working, l.statusStarting),
      ShareStatusKind.running => (PowerState.active, l.statusRunning),
      ShareStatusKind.error => (PowerState.error, l.statusError),
    };

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Center(
          child: PowerButton(
            state: state,
            label: _status.isActive ? l.stop : l.start,
            busy: _busy,
            onPressed: _toggle,
          ),
        ),
        Center(
          child: StatusChip(state: state, label: statusLabel),
        ),
        const SizedBox(height: 20),
        AnimatedSize(
          duration: const Duration(milliseconds: 250),
          curve: Curves.easeOutCubic,
          alignment: Alignment.topCenter,
          child: AnimatedSwitcher(
            duration: const Duration(milliseconds: 250),
            child: KeyedSubtree(
              key: ValueKey(_status.kind),
              child: _details(context, l),
            ),
          ),
        ),
      ],
    );
  }

  /// What sits under the button for the current state.
  Widget _details(BuildContext context, AppLocalizations l) {
    switch (_status.kind) {
      case ShareStatusKind.running:
        final ssid = _status.ssid ?? '';
        final password = _status.passphrase ?? '';
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (_status.vpnBlocking) ...[
              const _VpnBlockingBanner(),
              const SizedBox(height: 12),
            ],
            if (!_status.upstreamAvailable) ...[
              const _WifiLostBanner(),
              const SizedBox(height: 12),
            ],
            if (widget.noInternetAlert &&
                _status.upstreamAvailable &&
                !_status.upstreamInternet &&
                !_status.recovering) ...[
              const _NoInternetBanner(),
              const SizedBox(height: 12),
            ],
            if (_status.recovering) ...[
              const _RecoveringBanner(),
              const SizedBox(height: 12),
            ] else if (_status.channelMismatch) ...[
              _BandBanner(
                message: l.channelMismatch,
                onOpenSettings: widget.onOpenSettings,
              ),
              const SizedBox(height: 12),
            ] else if (_status.bandNotHonored) ...[
              _BandBanner(
                message: l.bandNotHonored,
                onOpenSettings: widget.onOpenSettings,
              ),
              const SizedBox(height: 12),
            ],
            NetworkCard(
              ssid: ssid,
              password: password,
              band: _status.band,
              onShowQr: () =>
                  showQrSheet(context, ssid: ssid, password: password),
              onShowGuide: widget.onShowGuide,
            ),
            const SizedBox(height: 12),
            StatsCard(
              connections: _status.activeConnections,
              bytesUp: _status.bytesUp,
              bytesDown: _status.bytesDown,
              speedUp: _status.speedUp,
              speedDown: _status.speedDown,
              startedAt: _status.startedAt,
            ),
            const SizedBox(height: 12),
            DevicesCard(devices: _status.devices),
          ],
        );
      case ShareStatusKind.error:
        return ErrorCard(code: _status.errorCode, detail: _status.errorDetail);
      case ShareStatusKind.stopped:
        return Text(
          l.hintStopped,
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodyMedium?.copyWith(
            color: Theme.of(context).colorScheme.onSurfaceVariant,
          ),
        );
      case ShareStatusKind.starting:
        return const SizedBox.shrink();
    }
  }
}

/// A VPN on this phone blocks sharing; the alert goes away by itself once the VPN
/// is off or leaves this app out.
class _VpnBlockingBanner extends StatelessWidget {
  const _VpnBlockingBanner();

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    return StatusBanner(
      icon: Icons.vpn_lock,
      message: l.vpnBlocking,
      background: scheme.errorContainer,
      foreground: scheme.onErrorContainer,
      actionLabel: l.openVpnSettings,
      onAction: () => ShareChannel.openSystemSettings('vpn'),
    );
  }
}

class _WifiLostBanner extends StatelessWidget {
  const _WifiLostBanner();

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    return StatusBanner(
      icon: Icons.wifi_off,
      message: l.wifiLost,
      background: scheme.tertiaryContainer,
      foreground: scheme.onTertiaryContainer,
      actionLabel: l.openWifiSettings,
      onAction: () => ShareChannel.openSystemSettings('wifi'),
    );
  }
}

/// This phone's Wi-Fi is connected but Android's internet check fails: the
/// provider is down, or the network wants a login page (opened from Wi-Fi settings).
class _NoInternetBanner extends StatelessWidget {
  const _NoInternetBanner();

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    return StatusBanner(
      icon: Icons.public_off,
      message: l.noInternetHere,
      background: scheme.errorContainer,
      foreground: scheme.onErrorContainer,
      actionLabel: l.openWifiSettings,
      onAction: () => ShareChannel.openSystemSettings('wifi'),
    );
  }
}

/// The network vanished and is coming back by itself; the other phones rejoin
/// on their own.
class _RecoveringBanner extends StatelessWidget {
  const _RecoveringBanner();

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    return StatusBanner(
      icon: Icons.sync,
      message: l.networkRecovering,
      background: scheme.tertiaryContainer,
      foreground: scheme.onTertiaryContainer,
    );
  }
}

/// A band or channel problem with a way to Settings: the chosen band couldn't
/// be used, or the network sits on another channel than the shared Wi-Fi.
class _BandBanner extends StatelessWidget {
  const _BandBanner({required this.message, required this.onOpenSettings});

  final String message;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    return StatusBanner(
      icon: Icons.network_wifi,
      message: message,
      background: scheme.secondaryContainer,
      foreground: scheme.onSecondaryContainer,
      actionLabel: l.settingsAction,
      onAction: onOpenSettings,
    );
  }
}
