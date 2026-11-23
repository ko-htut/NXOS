import 'package:flutter/material.dart';

import 'nx_strings.dart';

import 'launcher_platform.dart';
import 'nx_icons.dart';

class NxFolderTile extends StatelessWidget {
  const NxFolderTile({
    super.key,
    required this.name,
    required this.apps,
    required this.onOpen,
    required this.onActions,
    this.large = false,
    this.labelStyle,
  });

  final String name;
  final List<LauncherApp> apps;
  final VoidCallback onOpen;
  final VoidCallback onActions;
  final bool large;
  final TextStyle? labelStyle;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Semantics(
      button: true,
      label: name,
      hint: apps.length == 1 ? '1 app' : '${apps.length} apps',
      excludeSemantics: true,
      onTap: onOpen,
      onLongPress: onActions,
      child: InkWell(
        onTap: onOpen,
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 2, vertical: 4),
          child: Column(
            children: [
              SizedBox(
                height: large ? 58 : 52,
                child: Center(
                  child: Container(
                    width: large ? 52 : 46,
                    height: large ? 52 : 46,
                    padding: const EdgeInsets.all(5),
                    alignment: Alignment.center,
                    decoration: BoxDecoration(
                      color: colors.primaryContainer,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: apps.isEmpty
                        ? Icon(
                            Icons.folder_rounded,
                            color: colors.primary,
                            size: 23,
                          )
                        : Wrap(
                            spacing: 3,
                            runSpacing: 3,
                            children: [
                              for (final app in apps.take(4))
                                NxAppIcon(app: app, size: large ? 19 : 16),
                            ],
                          ),
                  ),
                ),
              ),
              const SizedBox(height: 6),
              Text(
                name,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: (labelStyle ?? const TextStyle()).copyWith(
                  fontSize: large ? 13 : 12,
                  height: 1.2,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Future<void> showNxFolder(
  BuildContext context, {
  required String name,
  required int columns,
  required List<LauncherApp> apps,
  required void Function(LauncherApp) onLaunch,
  required void Function(LauncherApp) onRemove,
  required VoidCallback onRename,
}) => showModalBottomSheet<void>(
  context: context,
  useSafeArea: true,
  isScrollControlled: true,
  builder: (sheet) {
    void closeAnd(VoidCallback action) {
      Navigator.pop(sheet);
      action();
    }

    return SafeArea(
      top: false,
      child: SizedBox(
        height: MediaQuery.sizeOf(sheet).height * .62,
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 10, 10),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      name,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(sheet).textTheme.titleLarge,
                    ),
                  ),
                  IconButton(
                    onPressed: () => closeAnd(onRename),
                    tooltip: NxStrings.of(context).renameFolder,
                    icon: const Icon(Icons.edit_outlined),
                  ),
                  IconButton(
                    onPressed: () => Navigator.pop(sheet),
                    tooltip: NxStrings.of(context).closeFolder,
                    icon: const Icon(Icons.close_rounded),
                  ),
                ],
              ),
            ),
            Expanded(
              child: apps.isEmpty
                  ? Center(child: Text(NxStrings.of(context).emptyFolder))
                  : GridView.builder(
                      padding: const EdgeInsets.fromLTRB(16, 0, 16, 18),
                      itemCount: apps.length,
                      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                        crossAxisCount: MediaQuery.sizeOf(sheet).width < 330
                            ? 3
                            : columns,
                        mainAxisExtent:
                            57 + MediaQuery.textScalerOf(sheet).scale(12) * 3,
                        crossAxisSpacing: 4,
                      ),
                      itemBuilder: (_, index) {
                        final app = apps[index];
                        return InkWell(
                          borderRadius: BorderRadius.circular(16),
                          onTap: () => closeAnd(() => onLaunch(app)),
                          onLongPress: () async {
                            final remove = await showModalBottomSheet<bool>(
                              context: sheet,
                              builder: (menu) => SafeArea(
                                child: ListTile(
                                  leading: const Icon(
                                    Icons.drive_file_move_outline,
                                  ),
                                  title: Text(
                                    NxStrings.of(menu).moveOutOfFolder,
                                  ),
                                  subtitle: Text(app.label),
                                  onTap: () => Navigator.pop(menu, true),
                                ),
                              ),
                            );
                            if (remove == true && sheet.mounted) {
                              closeAnd(() => onRemove(app));
                            }
                          },
                          child: Padding(
                            padding: const EdgeInsets.all(4),
                            child: Column(
                              children: [
                                NxAppIcon(app: app, size: 40),
                                const SizedBox(height: 6),
                                Text(
                                  app.label,
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                  textAlign: TextAlign.center,
                                  style: const TextStyle(
                                    fontSize: 12,
                                    height: 1.2,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        );
                      },
                    ),
            ),
          ],
        ),
      ),
    );
  },
);
