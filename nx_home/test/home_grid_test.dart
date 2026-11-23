import 'package:flutter_test/flutter_test.dart';
import 'package:nx_home/home_grid.dart';
import 'package:nx_home/launcher_platform.dart';

const e = emptyCell;

void main() {
  test('leading empty rows collapse; trailing ones keep icons in place', () {
    expect(normalizePage([e, e, e, e, 'a', e, e, e], 4), ['a', e, e, e]);
    expect(normalizePage(['a', e, e, e, e, e, e, e], 4), [
      'a',
      e,
      e,
      e,
      e,
      e,
      e,
      e,
    ]);
    expect(normalizePage([e, e, e], 4), isEmpty);
  });

  test('clearing a cell never shifts the other icons', () {
    expect(clearCell(['a', 'b', 'c'], 'b', 4), ['a', e, 'c']);
  });

  test('new icons take the first free cell, then a new top row', () {
    expect(placeInFirstFree(['a', e, 'c'], 'n', 4), ['a', 'n', 'c']);
    expect(placeInFirstFree(['a', 'b'], 'n', 4), ['a', 'b', 'n']);
    expect(placeInFirstFree(['a', 'b', 'c', 'd'], 'n', 4), [
      'n',
      e,
      e,
      e,
      'a',
      'b',
      'c',
      'd',
    ]);
    final full = List.generate(gridCapacity(4), (i) => 'x$i');
    expect(placeInFirstFree(full, 'n', 4), isNull);
  });

  test('dropping into a virtual row above makes it real', () {
    // Block drawn with 2 virtual rows; cell 4 is column 0 of the 2nd row.
    expect(dropInCell([e, 'b'], 'a', 4, 2, 4), ['a', e, e, e, e, 'b']);
  });

  test('dropping onto an icon pushes it into the next free cell', () {
    expect(dropInCell(['a', 'b', e, 'd'], 'n', 0, 0, 4), ['n', 'a', 'b', 'd']);
    expect(dropInCell(['a', 'b'], 'n', 1, 0, 4), ['a', 'n', 'b']);
  });

  test('a drop that would overflow the grid is refused', () {
    final full = List.generate(gridCapacity(4), (i) => 'x$i');
    expect(dropInCell(full, 'n', 0, 0, 4), isNull);
  });

  test('a screen with fewer rows refuses icons that would not fit', () {
    expect(placeInFirstFree(['a', 'b', 'c', 'd'], 'n', 4, 1), isNull);
    expect(placeInFirstFree(['a', 'b', 'c'], 'n', 4, 1), ['a', 'b', 'c', 'n']);
  });

  test('overflow keeps the rows that fit and hands back the rest', () {
    final (keep, rest) = splitOverflow(['a', 'b', 'c', 'd', 'e', e, 'g'], 4, 1);
    expect(keep, ['a', 'b', 'c', 'd']);
    expect(rest, ['e', 'g']);
    final (fits, none) = splitOverflow(['a', 'b'], 4, 2);
    expect(fits, ['a', 'b']);
    expect(none, isEmpty);
  });
}
