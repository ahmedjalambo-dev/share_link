/// A device blocked for good from the devices list (see BlockList.kt). Devices
/// without the app are known by their IP, plus their MAC when Android reported it.
class BlockedDevice {
  const BlockedDevice({required this.ip, this.mac, this.name, this.blockedAt});

  factory BlockedDevice.fromMap(Map<Object?, Object?> map) {
    final at = map['blockedAt'];
    return BlockedDevice(
      ip: map['ip'] as String? ?? '',
      mac: map['mac'] as String?,
      name: map['name'] as String?,
      blockedAt: at is int && at > 0
          ? DateTime.fromMillisecondsSinceEpoch(at)
          : null,
    );
  }

  final String ip;
  final String? mac;

  /// The name shown when it was blocked (nickname, else the phone's own name).
  final String? name;
  final DateTime? blockedAt;
}
