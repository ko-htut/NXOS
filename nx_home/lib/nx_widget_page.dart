import 'package:flutter/material.dart';

import 'launcher_widgets.dart';
import 'nx_strings.dart';

Future<LauncherWidgetOption?> showNxWidgetPicker(
  BuildContext context,
  List<LauncherWidgetOption> options,
) => showModalBottomSheet<LauncherWidgetOption>(
  context: context,
  useSafeArea: true,
  isScrollControlled: true,
  builder: (sheet) => SizedBox(
    height: MediaQuery.sizeOf(sheet).height * .66,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 10),
          child: Text(
            NxStrings.of(sheet).addWidget,
            style: Theme.of(sheet).textTheme.titleLarge,
          ),
        ),
        Expanded(
          child: options.isEmpty
              ? Padding(
                  padding: const EdgeInsets.all(20),
                  child: Text(NxStrings.of(sheet).noWidgets),
                )
              : ListView.builder(
                  itemCount: options.length,
                  itemBuilder: (_, index) {
                    final option = options[index];
                    return ListTile(
                      leading: const Icon(Icons.widgets_outlined),
                      title: Text(option.label),
                      onTap: () => Navigator.pop(sheet, option),
                    );
                  },
                ),
        ),
      ],
    ),
  ),
);

class NxWidgetCard extends StatelessWidget {
  const NxWidgetCard({
    super.key,
    required this.placed,
    this.onConfigure,
    this.onRemove,
    this.onResize,
  });

  final PlacedLauncherWidget placed;
  final VoidCallback? onConfigure;
  final VoidCallback? onRemove;
  final VoidCallback? onResize;

  @override
  Widget build(BuildContext context) {
    final s = NxStrings.of(context);
    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      clipBehavior: Clip.antiAlias,
      child: Column(
        children: [
          ListTile(
            horizontalTitleGap: 8,
            minLeadingWidth: 20,
            leading: Semantics(
              label: s.holdToMove(placed.label),
              child: Icon(
                Icons.drag_indicator_rounded,
                size: 20,
                color: Theme.of(context).colorScheme.onSurfaceVariant,
              ),
            ),
            title: Text(
              placed.label,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
            ),
            trailing: PopupMenuButton<String>(
              enabled:
                  onRemove != null ||
                  onResize != null ||
                  (placed.canConfigure && onConfigure != null),
              tooltip: s.manageWidget(placed.label),
              itemBuilder: (_) => [
                if (placed.canConfigure)
                  PopupMenuItem(
                    value: 'configure',
                    enabled: onConfigure != null,
                    child: Text(s.configureWidget),
                  ),
                if (placed.available)
                  PopupMenuItem(
                    value: 'resize',
                    enabled: onResize != null,
                    child: Text(s.resizeWidget),
                  ),
                PopupMenuItem(
                  value: 'remove',
                  enabled: onRemove != null,
                  child: Text(s.removeWidget),
                ),
              ],
              onSelected: (action) {
                if (action == 'configure') {
                  onConfigure?.call();
                } else if (action == 'resize') {
                  onResize?.call();
                } else if (action == 'remove') {
                  onRemove?.call();
                }
              },
            ),
          ),
          if (placed.available)
            SizedBox(
              width: double.infinity,
              height: placed.displayHeight,
              child: LauncherWidgetView(
                key: ValueKey(placed.id),
                widgetId: placed.id,
              ),
            )
          else
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 14),
              child: Text(s.widgetUnavailable),
            ),
        ],
      ),
    );
  }
}

/// Lets the user pick a widget height, from the provider's minimum to about
/// twice that, like dragging Launcher3's resize frame in fixed steps.
Future<int?> showNxWidgetResize(
  BuildContext context,
  PlacedLauncherWidget placed,
) {
  final base = placed.minHeight.clamp(48, 280);
  final sizes = <(String, int)>[
    ('Default', 0),
    ('Tall', (base * 1.5).round().clamp(48, 560)),
    ('Taller', (base * 2).round().clamp(48, 560)),
  ];
  final current = placed.height;
  return showModalBottomSheet<int>(
    context: context,
    useSafeArea: true,
    builder: (sheet) => Padding(
      padding: const EdgeInsets.fromLTRB(8, 0, 8, 20),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.all(12),
            child: Text(
              NxStrings.of(sheet).resizeTitle(placed.label),
              style: Theme.of(sheet).textTheme.titleMedium,
            ),
          ),
          for (final (label, height) in sizes)
            ListTile(
              key: ValueKey('widget-size-$label'),
              leading: Icon(
                current == height
                    ? Icons.radio_button_checked_rounded
                    : Icons.radio_button_unchecked_rounded,
              ),
              title: Text(NxStrings.of(sheet).sizeName(label)),
              subtitle: Text(
                NxStrings.of(
                  sheet,
                ).dpTall(height == 0 ? placed.minHeight : height),
              ),
              onTap: () => Navigator.pop(sheet, height),
            ),
        ],
      ),
    ),
  );
}
