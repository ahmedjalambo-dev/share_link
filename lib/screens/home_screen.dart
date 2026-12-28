import 'package:flutter/material.dart';

import '../l10n/app_localizations.dart';
import '../widgets/share_panel.dart';

/// Home tab: sharing this phone's Wi-Fi. Centered, and fits on one screen.
class HomeScreen extends StatelessWidget {
  const HomeScreen({
    super.key,
    required this.onShowGuide,
    required this.onOpenSettings,
    required this.noInternetAlert,
  });

  /// Switches to the Connect a device tab.
  final VoidCallback onShowGuide;

  /// Switches to the Settings tab.
  final VoidCallback onOpenSettings;

  /// The user wants an alert when the Wi-Fi has no internet (a setting).
  final bool noInternetAlert;

  @override
  Widget build(BuildContext context) {
    final l = AppLocalizations.of(context);
    return Scaffold(
      appBar: AppBar(title: Text(l.appTitle)),
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) => SingleChildScrollView(
            padding: const EdgeInsets.all(16),
            child: ConstrainedBox(
              // Center vertically when there's room; scroll on small screens.
              constraints: BoxConstraints(
                minHeight: constraints.maxHeight - 32,
              ),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  SharePanel(
                    onShowGuide: onShowGuide,
                    onOpenSettings: onOpenSettings,
                    noInternetAlert: noInternetAlert,
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
