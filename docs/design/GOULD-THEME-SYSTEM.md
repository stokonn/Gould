# Gould — Complete Theme System

**Status:** implemented on `feature/appearance-layout-system`; uncommitted working-tree change for review.
**Source of truth:** `app/src/main/java/com/opus/piano/ui/ThemeColors.kt`.

## Four themes, permanent stored IDs

The selectable themes replace the old colour names while preserving the permanent
SharedPreferences and backup identifiers. Old identifiers continue to load unchanged;
descriptive aliases are accepted case-insensitively and canonicalised back to the permanent IDs
for writes and backups.

| Display name | Old name replaced | Permanent stored ID | Accepted aliases |
| --- | --- | --- | --- |
| Nocturne Ivory | Gold | `Gold` | `NocturneIvory`, `Nocturne Ivory`, `nocturne_ivory` |
| Forest Practice | Olive | `Olive` | `ForestPractice`, `Forest Practice`, `forest_practice` |
| Midnight Conservatoire | Slate | `Slate` | `MidnightConservatoire`, `Midnight Conservatoire`, `midnight_conservatoire` |
| Burgundy Salon | Rose | `Rose` | `BurgundySalon`, `Burgundy Salon`, `burgundy_salon` |

Unknown identifiers resolve safely to Nocturne Ivory (`Gold`). `AppearanceRules.normalize`
clamps stored aliases, and backup import/export continues to encode the permanent IDs, so no
backup-format or Room schema change is required. The Android domain enum
(`activity-domain/.../Themes.kt`) keeps its IDs and streak unlock thresholds.

## Complete palettes

Each `ThemeDefinition` owns separate light and dark `ThemePalette` values. `fullPalette()`
derives every Material 3 role from that theme's own base surfaces, text, borders and accent
families — no theme shares another theme's neutral ramp. Every theme defines primary, secondary
and tertiary accent families (base + containers + on-colours), background/surface/card ramp,
`surfaceDim`/`surfaceBright`, all five `surfaceContainer*` roles, dialog and navigation surfaces,
text primary/secondary, borders/dividers, controls/tracks, selected and disabled states, inverse
roles, scrims and fixed semantic error roles.

Core base values (full derived roles are in `ThemeColors.kt`):

| Theme | Mode | Background | Surface / card | Surface variant | Primary text | Secondary text | Primary accent | Secondary | Tertiary |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Nocturne Ivory | Light | `#F5F1EA` | `#FFFFFF` | `#ECE5D9` | `#27221E` | `#6D6252` | `#825E2C` | `#6E5127` | `#4E6274` |
| Nocturne Ivory | Dark | `#0B0D0E` | `#151819` | `#242829` | `#F0E8DE` | `#BDBCB7` | `#E9C58A` | `#C9A46A` | `#A6BACC` |
| Forest Practice | Light | `#F1F4EC` | `#FAFCF7` | `#E3E9DA` | `#1C2318` | `#5F6B57` | `#3F5731` | `#556E44` | `#7E5416` |
| Forest Practice | Dark | `#0A100C` | `#111814` | `#1B241D` | `#E8EFE4` | `#AAB9A4` | `#A9C08F` | `#7F9A6C` | `#C9A85F` |
| Midnight Conservatoire | Light | `#F2F5FA` | `#F9FBFE` | `#E2E9F2` | `#131A22` | `#5A6875` | `#2E5479` | `#3F6388` | `#8A5A2A` |
| Midnight Conservatoire | Dark | `#070C14` | `#0F1622` | `#1A2433` | `#E6EEF8` | `#A8B8C9` | `#9EC1E8` | `#6E93BC` | `#C9A05C` |
| Burgundy Salon | Light | `#F8F0F0` | `#FEFAFA` | `#EEDDDF` | `#23161A` | `#6F5A5E` | `#6E2C3A` | `#8A4250` | `#7E5416` |
| Burgundy Salon | Dark | `#120B0D` | `#1A1114` | `#261A1F` | `#F3E7E8` | `#C0A9AD` | `#D9A6AE` | `#B07B85` | `#C9A05C` |

`journalColors()` maps the selected `ThemePalette` onto Material 3's `ColorScheme` (all
containers explicit, so menus/dialogs/sheets/navigation never fall back to baseline violet).
`JournalSemantics` retains fixed success/streak/miss semantics and adds theme-owned surface,
dialog, navigation, divider, control, selected, disabled and scrim roles. Heatmap intensity uses
the theme/cosmetic accent while rest and missed days keep their semantic colours; the activity
graph no longer overrides semantics with a cosmetic accent.

## Accessibility and contrast

The JVM test `ThemePaletteTest` enforces:

- all roles populated and non-transparent in every theme/mode;
- four distinct backgrounds, cards, surface variants, dialogs, navigation surfaces and
  primary/secondary accents per mode;
- WCAG AA — normal text >= 4.5:1 and UI/graphical boundaries, outlines, dividers, disabled
  labels/tracks and learning-state semantics >= 3:1 on their relevant surfaces;
- light/dark roles deliberately differ;
- legacy/alias resolution, unknown fallback and backup round-trips;
- preview and semantic heatmap/graph consistency across all four themes.

`ThemeSurfaceRolesTest`, `ThemeAccentTest` and `ActivityHeatmapTest` cover container hierarchy,
journal semantics and heatmap cell semantics. Startup window/splash backgrounds in
`values/colors.xml`, `values-night/colors.xml` and `styles.xml` are aligned to Nocturne
Ivory's light/dark backgrounds so launch does not flash the old surface.

## Theme gallery

`CustomizePanel` shows all four themes as a gallery. Each card renders a live miniature through a
nested `OpusTheme` using the candidate theme plus the current mode/typography, so previews use the
real `journalColors()` definitions rather than a separate mock palette. Selection is clear via
radio state, primary border, check icon and a "Selected" label; locked themes show their unlock
requirement and a lock icon. Selection writes through the existing `AppearanceStore`; the app-wide
`OpusTheme` observes that state, so switching updates every screen immediately and persists across
restart without a second theme system. Mode selection (`System`/`Light`/`Dark`) remains in the
existing Themes tab.

## Card styles

Card style is independent of the selected theme. The Appearance section formerly titled
`Color & cards` is now **Card style**, with a short explanation and a live preview in the current
theme. The three styles keep their permanent stored ids so preferences, backups and widget
snapshots remain compatible:

| Display name | Czech | Permanent stored id | Accepted aliases | Treatment |
| --- | --- | --- | --- | --- |
| Elevated | Vystouplé | `Soft` (default) | `Elevated`, `Vystouplé` | Card fill (tonal elevated surface in dark), 1 dp divider hairline, 2 dp shadow, 14 dp corners |
| Flat | Ploché | `Open` | `Flat`, `Ploché` | Borderless card fill, no shadow, 14 dp corners, 12 dp inner spacing |
| Outlined | Obrysové | `Outline` | `Outlined`, `Obrysové` | Minimal background fill, 1.5 dp outline frame, no shadow, 14 dp corners |

`CardStyles.kt` resolves these recipes once for `JournalCard`, `JournalHeroCard`, `JournalSubtleCard`
and card-like direct surfaces. Card style never rewrites the global `colorScheme.surface` or
`shapes.medium`, and daily-quote artwork is independent of card style (only system high contrast
may omit it). Unknown identifiers fall back to Elevated; writes, backups and widget snapshots
always output the permanent ids. The 1.5 dp Outlined frame and the Elevated hairline remain at
least 3:1 against their fills in every theme/mode; Flat remains a borderless grouping treatment
because the existing surface-vs-background contrast is intentionally quiet.

No Room migration, backup-format change, database recreation or signing-identity change was made.
