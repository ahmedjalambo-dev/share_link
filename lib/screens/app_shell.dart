import 'package:flutter/material.dart';

import '../l10n/app_localizations.dart';
import '../models/share_settings.dart';
import '../services/share_channel.dart';
import 'connect_tab.dart';
import 'home_screen.dart';
import 'settings_screen.dart';

/// Top-level layout: bottom navigation between Home, Connect a device and Settings.
/// Tabs live in an [IndexedStack], so each keeps its state when switching.
class AppShell extends StatefulWidget {
  const AppShell({super.key});

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  static const _homeTab = 0;
  static const _connectTab = 1;
  static const _settingsTab = 2;

  int _index = 0;
  ShareSettingsData? _settings;

  @override
  void initState() {
    super.initState();
    _loadSettings();
  }

  Future<void> _loadSettings() async {
    final settings = await ShareChannel.getSettings();
    if (mounted) setState(() => _settings = settings);
  }

  void _select(int index) {
    // Leaving Settings: pick up any changed name, password or port.
    if (_index == _settingsTab && index != _settingsTab) _loadSettings();
    setState(() => _index = index);
  }

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    final settings = _settings;
    return Scaffold(
      body: settings == null
          ? const Center(child: CircularProgressIndicator())
          : IndexedStack(
              index: _index,
              children: [
                HomeScreen(
                  onShowGuide: () => _select(_connectTab),
                  onOpenSettings: () => _select(_settingsTab),
                  noInternetAlert: settings.noInternetAlert,
                ),
                ConnectTab(
                  settings: settings,
                  onGoHome: () => _select(_homeTab),
                ),
                const SettingsScreen(),
              ],
            ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: _select,
        destinations: [
          NavigationDestination(
            icon: const Icon(Icons.wifi_tethering_outlined),
            selectedIcon: const Icon(Icons.wifi_tethering),
            label: l.navHome,
          ),
          NavigationDestination(
            icon: const Icon(Icons.devices_outlined),
            selectedIcon: const Icon(Icons.devices),
            label: l.navConnect,
          ),
          NavigationDestination(
            icon: const Icon(Icons.settings_outlined),
            selectedIcon: const Icon(Icons.settings),
            label: l.settingsTitle,
          ),
        ],
      ),
    );
  }
}
