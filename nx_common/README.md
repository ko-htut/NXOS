# NX kit (`nx_common`)

Shared Kotlin source compiled into every NX core app (Phone, Messages, Contacts, Calendar, Clock, Calculator, Files)
instead of a library module, so each app stays a single self-contained Gradle project.

## What it gives every app

- The NX **Monet palette**, the same as NX Settings and NX Themes: light / dark, following the active theme pack.
- Sizes for the NX1's 320 × 584 dp screen: cards, buttons, headers, list rows.
- System-bar handling (edge-to-edge, insets, no contrast scrim band under the nav bar).
- One font for text fields and dialogs.

## Layout

| Path | What |
|---|---|
| `src/dev/nx1/common/NxKit.kt` | `NxColors` (palette from the active theme) and `NxKit` (sizes, widgets, system bars) |
| `src/frro_lab/`, `src/e2_lab/` | Empty placeholders left from the theme-pack experiments |

## How apps use it

Each app's `app/build.gradle.kts` adds it with `sourceSets["main"].java.srcDir("../../nx_common/src")`. Change the kit, then rebuild
and re-sign every app that uses it. Plan: `work/nx-core-apps/PLAN.md`.
