import 'package:flutter/material.dart';
import 'package:intl/intl.dart' show DateFormat;

import '../l10n/app_localizations.dart';
import '../models/blocked_device.dart';
import '../services/share_channel.dart';

/// Devices blocked for good, with a way to unblock each one. Works while
/// sharing is off too (unblocking then applies from the next session).
class BlockedDevicesScreen extends StatefulWidget {
  const BlockedDevicesScreen({super.key, this.load, this.unblock});

  /// Loads the list; defaults to the native side. Replaceable for tests.
  final Future<List<BlockedDevice>> Function()? load;

  /// Unblocks one device by IP; defaults to the native side.
  final Future<void> Function(String ip)? unblock;

  @override
  State<BlockedDevicesScreen> createState() => _BlockedDevicesScreenState();
}

class _BlockedDevicesScreenState extends State<BlockedDevicesScreen> {
  List<BlockedDevice>? _devices;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  Future<void> _reload() async {
    final devices = await (widget.load ?? ShareChannel.getBlockedDevices)();
    if (mounted) setState(() => _devices = devices);
  }

  Future<void> _unblock(BlockedDevice device) async {
    await (widget.unblock ?? ShareChannel.unblockDevice)(device.ip);
    await _reload();
  }

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final devices = _devices;
    return Scaffold(
      appBar: AppBar(title: Text(l.blockedDevicesTitle)),
      body: switch (devices) {
        null => const Center(child: CircularProgressIndicator()),
        [] => Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Text(
              l.blockedEmpty,
              textAlign: TextAlign.center,
              style: theme.textTheme.bodyMedium?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
        ),
        _ => ListView(
          padding: const EdgeInsets.symmetric(vertical: 8),
          children: [
            for (final device in devices) _BlockedTile(device, _unblock),
          ],
        ),
      },
    );
  }
}

class _BlockedTile extends StatelessWidget {
  const _BlockedTile(this.device, this.onUnblock);

  final BlockedDevice device;
  final Future<void> Function(BlockedDevice) onUnblock;

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final address = [device.ip, ?device.mac].join('  ·  ');
    final blockedAt = device.blockedAt;
    return ListTile(
      leading: CircleAvatar(
        backgroundColor: scheme.errorContainer,
        foregroundColor: scheme.onErrorContainer,
        child: const Icon(Icons.block, size: 20),
      ),
      title: Text(
        device.name ?? l.deviceUnnamed,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      subtitle: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            address,
            textDirection: TextDirection.ltr,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
          if (blockedAt != null)
            Text(
              l.blockedOn(
                DateFormat.yMMMd(
                  Localizations.localeOf(context).toString(),
                ).format(blockedAt),
              ),
            ),
        ],
      ),
      isThreeLine: blockedAt != null,
      trailing: TextButton(
        onPressed: () => onUnblock(device),
        child: Text(l.deviceUnblock),
      ),
    );
  }
}
