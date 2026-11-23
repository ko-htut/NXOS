/// Cell-grid rules for NX Home screens.
///
/// A page is a list of cells in reading order. [emptyCell] marks a free cell.
/// The block of rows is anchored to the bottom of the screen, above the dock,
/// so a page written before free placement existed (no empty cells) looks
/// exactly as it did. Rows above the stored ones are "virtual": they are drawn
/// as empty cells and become real rows when something is dropped into them.
library;

import 'launcher_platform.dart' show emptyCell;

/// Most rows of icons on one home screen.
const maxGridRows = 6;

int gridRows(int cells, int columns) => (cells + columns - 1) ~/ columns;

int gridCapacity(int columns) => columns * maxGridRows;

bool fitsGrid(List<String> page, int columns, [int maxRows = maxGridRows]) =>
    gridRows(page.length, columns) <= maxRows;

/// Drops leading rows that hold nothing; they are drawn as virtual rows anyway.
/// Trailing empty rows stay, so icons a user moved up keep their place.
List<String> normalizePage(List<String> page, int columns) {
  var start = 0;
  while (start + columns <= page.length &&
      page.sublist(start, start + columns).every((id) => id == emptyCell)) {
    start += columns;
  }
  final out = page.sublist(start);
  if (out.every((id) => id == emptyCell)) return [];
  return out;
}

/// Frees [id]'s cell without moving any other icon.
List<String> clearCell(List<String> page, String id, int columns) =>
    normalizePage([
      for (final cell in page) cell == id ? emptyCell : cell,
    ], columns);

/// Puts [id] in the first free cell, or a new row above the others when the
/// page is packed (so existing icons do not move). Null when the page is full.
List<String>? placeInFirstFree(
  List<String> page,
  String id,
  int columns, [
  int maxRows = maxGridRows,
]) {
  if (page.contains(id)) return page;
  final free = page.indexOf(emptyCell);
  if (free >= 0) return [...page]..[free] = id;
  if (page.length % columns != 0) return [...page, id];
  if (gridRows(page.length, columns) >= maxRows) return null;
  return [id, for (var i = 1; i < columns; i++) emptyCell, ...page];
}

/// Places [id] at [cell], counted from the top-left of the drawn block, which
/// has [virtualRows] empty rows above the stored ones. An empty target cell is
/// simply filled; an occupied one is pushed along, consuming the next free
/// cell like Launcher3's reorder. The page must not already contain [id].
/// Returns null when the result would not fit.
List<String>? dropInCell(
  List<String> page,
  String id,
  int cell,
  int virtualRows,
  int columns, [
  int maxRows = maxGridRows,
]) {
  final out = [...page];
  var index = cell - virtualRows * columns;
  if (index < 0) {
    final rows = (-index + columns - 1) ~/ columns;
    out.insertAll(0, List.filled(rows * columns, emptyCell));
    index += rows * columns;
  }
  while (out.length <= index) {
    out.add(emptyCell);
  }
  if (out[index] == emptyCell) {
    out[index] = id;
  } else {
    out.insert(index, id);
    final free = out.indexOf(emptyCell, index + 1);
    if (free >= 0) out.removeAt(free);
  }
  final normalized = normalizePage(out, columns);
  return fitsGrid(normalized, columns, maxRows) ? normalized : null;
}

/// Splits a page that has more rows than fit on screen: the first [maxRows]
/// rows stay, and the icons after them (reading order) are returned to be
/// placed on later screens.
(List<String>, List<String>) splitOverflow(
  List<String> page,
  int columns,
  int maxRows,
) {
  final cells = normalizePage(page, columns);
  final keep = maxRows * columns;
  if (cells.length <= keep) return (cells, const []);
  return (
    normalizePage(cells.sublist(0, keep), columns),
    [
      for (final id in cells.sublist(keep))
        if (id != emptyCell) id,
    ],
  );
}
