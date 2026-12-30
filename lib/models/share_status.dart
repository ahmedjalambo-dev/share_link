enum ShareStatusKind { stopped, starting, running, error }

/// Snapshot of the native sharing state, as sent over the status EventChannel.
class ShareStatus {
  const ShareStatus({
    required this.kind,
    this.ssid,
    this.passphrase,
    this.ownerIp,
    this.port,
    this.errorCode,
    this.errorDetail,
    this.activeConnections = 0,
    this.bytesUp = 0,
    this.bytesDown = 0,
    this.speedUp = 0,
    this.speedDown = 0,
    this.startedAt,
    this.upstreamAvailable = true,
    this.upstreamInternet = true,
    this.vpnBlocking = false,
    this.whatsAppProxy = false,
    this.recovering = false,
    this.band,
    this.bandNotHonored = false,
    this.channelMismatch = false,
    this.devices = const [],
  });

  static const stopped = ShareStatus(kind: ShareStatusKind.stopped);

  factory ShareStatus.fromMap(Map<Object?, Object?> map) {
    return ShareStatus(
      kind:
          ShareStatusKind.values.asNameMap()[map['status']] ??
          ShareStatusKind.stopped,
      ssid: map['ssid'] as String?,
      passphrase: map['passphrase'] as String?,
      ownerIp: map['ownerIp'] as String?,
      port: map['port'] as int?,
      errorCode: map['errorCode'] as String?,
      errorDetail: map['errorDetail'] as String?,
      activeConnections: map['activeConnections'] as int? ?? 0,
      bytesUp: map['bytesUp'] as int? ?? 0,
      bytesDown: map['bytesDown'] as int? ?? 0,
      speedUp: map['speedUp'] as int? ?? 0,
      speedDown: map['speedDown'] as int? ?? 0,
      startedAt: _time(map['startedAt']),
      upstreamAvailable: map['upstreamAvailable'] as bool? ?? true,
      upstreamInternet: map['upstreamInternet'] as bool? ?? true,
      vpnBlocking: map['vpnBlocking'] == true,
      whatsAppProxy: map['whatsAppProxy'] == true,
      recovering: map['recovering'] == true,
      band: map['band'] as String?,
      bandNotHonored: map['bandNotHonored'] == true,
      channelMismatch: map['channelMismatch'] == true,
      devices: [
        for (final device in map['devices'] as List<Object?>? ?? const [])
          if (device is Map) ConnectedDevice.fromMap(device),
      ],
    );
  }

  final ShareStatusKind kind;
  final String? ssid;
  final String? passphrase;
  final String? ownerIp;
  final int? port;
  final String? errorCode;
  final String? errorDetail;
  final int activeConnections;
  final int bytesUp;
  final int bytesDown;

  /// Bytes per second over the last native stats tick.
  final int speedUp;
  final int speedDown;

  /// When this session started; null until running.
  final DateTime? startedAt;

  /// False while Phone A's Wi-Fi is down (the proxy keeps running).
  final bool upstreamAvailable;

  /// The Wi-Fi passed Android's internet check; false while the provider is
  /// down or the network wants a login page.
  final bool upstreamInternet;

  /// A VPN on this phone keeps the app off the Wi-Fi, so no device gets internet
  /// until it's turned off or leaves this app out.
  final bool vpnBlocking;

  /// The experimental WhatsApp proxy ports are open on Phone A.
  final bool whatsAppProxy;

  /// Android dropped the Wi-Fi Direct network (often when this phone's own
  /// Wi-Fi blinked) and it's being recreated with the same name and password.
  final bool recovering;

  /// The network's actual band (`2.4`, `5` or `6`); null when Android doesn't say.
  final String? band;

  /// A band was chosen in Settings but the network isn't on it (the phone's
  /// Wi-Fi chip usually has to follow the Wi-Fi it's sharing).
  final bool bandNotHonored;

  /// The network and this phone's Wi-Fi are on different channels, so the one
  /// Wi-Fi radio keeps switching between them and this phone's internet slows down.
  final bool channelMismatch;

  /// Every device that used the internet this session, active ones first.
  final List<ConnectedDevice> devices;

  /// True while the service is starting or running (the button acts as "Stop").
  bool get isActive =>
      kind == ShareStatusKind.starting || kind == ShareStatusKind.running;
}

/// One phone using the shared internet, told apart by its address.
class ConnectedDevice {
  const ConnectedDevice({
    required this.address,
    this.name,
    this.nickname,
    this.bytesUp = 0,
    this.bytesDown = 0,
    this.speedUp = 0,
    this.speedDown = 0,
    this.connections = 0,
    this.blocked = false,
    this.mac,
  });

  factory ConnectedDevice.fromMap(Map<Object?, Object?> map) {
    return ConnectedDevice(
      address: map['address'] as String? ?? '',
      name: map['name'] as String?,
      nickname: map['nickname'] as String?,
      bytesUp: map['bytesUp'] as int? ?? 0,
      bytesDown: map['bytesDown'] as int? ?? 0,
      speedUp: map['speedUp'] as int? ?? 0,
      speedDown: map['speedDown'] as int? ?? 0,
      connections: map['connections'] as int? ?? 0,
      blocked: map['blocked'] == true,
      mac: map['mac'] as String?,
    );
  }

  final String address;

  /// The phone's own name or model, when it could be found.
  final String? name;

  /// The name the user gave it on this phone.
  final String? nickname;
  final int bytesUp;
  final int bytesDown;
  final int speedUp;
  final int speedDown;

  /// Open connections right now.
  final int connections;

  /// Blocked by the user: no internet, in this or later sessions, until unblocked.
  final bool blocked;

  /// Its Wi-Fi MAC, when Android reported it (Android 15+).
  final String? mac;

  /// The nickname, else the phone's own name; null when neither is known.
  String? get displayName => nickname ?? name;

  bool get active => connections > 0 && !blocked;
}

DateTime? _time(Object? epochMs) =>
    epochMs is int ? DateTime.fromMillisecondsSinceEpoch(epochMs) : null;
