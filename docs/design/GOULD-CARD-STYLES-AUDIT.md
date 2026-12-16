# Gould — Card Styles & Colors Section Audit

**Type:** read-only design/architecture audit. No implementation was performed.
**Worktree:** `/home/stokonn/Projects/Gould-appearance-layout`
**Branch:** `feature/appearance-layout-system`
**HEAD at audit start:** `f192042c8c50cd59a67ae5585662366c99050fb8` (dirty working tree preserved)
**Date:** 2026-12-16

The only files added by this audit are this document and the genuine emulator screenshots under
`docs/design/card-style-audit/screenshots/`. No Kotlin/XML source, palette, preference, backup,
schema or rendering code was modified.

---

## 1. Current architecture

### 1.1 Where the controls live

`AppearanceScreen` (Appearance) has four tabs: **Themes**, **Layout**, **Typography**, **Cosmetics**.
The **Themes** tab renders, in order:

1. A mode panel with `System` / `Light` / `Dark` radio rows (stored in Room `profile_settings.theme`).
2. `CustomizePanel`, which contains four `JournalCard` panels:
   - **Theme gallery** (`theme_gallery_title`): four `ThemeOptionCard` rows
     (Nocturne Ivory / Forest Practice / Midnight Conservatoire / Burgundy Salon), each with a radio,
     name, description, selected/locked state and a live nested-`OpusTheme` preview. Selection writes
     `accent` to SharedPreferences `goldberg-appearance` via `AppearanceStore`.
   - **`Color & cards`** (`ui010_color_and_surfaces`): a single `Choice` dropdown labelled
     **Card style** (`msg_card_style_f910`) with options `Soft`, `Outline`, `Open`. It writes
     `cards` to the same SharedPreferences file.
   - **`Repertoire display`**: `Density` (`Compact`/`Comfortable`) and `Sort` dropdowns.
   - A `Reset Appearance` button and confirmation dialog.

So the **Colors & Cards** section currently contains **only one control: Card style**. Its title
still says "Color", although colour is owned by the theme gallery above and the mode panel.

### 1.2 What "card style" currently changes

There is no `CardStyle` token model. The stored string is consumed in three places:

| Location | What it does |
| --- | --- |
| `JournalComponents.kt` `JournalCard` | `Soft`: 1 dp border in `semantics.divider`; `Outline`: 1 dp border in `colorScheme.outline`; `Open`: no border. `shadowElevation = if (style == "Subtle") 1.dp else 0.dp` — **dead branch**, `"Subtle"` is not an allowed value. Shape is `MaterialTheme.shapes.medium`. Fill is `MaterialTheme.colorScheme.surface`. |
| `Theme.kt` `OpusTheme` | `shapes.medium` is 14 dp normally and **0 dp when `cards == "Open"`**. |
| `ThemeColors.kt` `journalColors` | `surface` is `palette.cardSurface` normally, but **`palette.background` when `cards == "Open"`**. This rewrites the global Material 3 `surface` role. |
| `NatureQuoteCard.kt` | When `cards == "Open"`, the daily-quote landscape artwork is **not loaded at all** (same branch as system high-contrast). |

`JournalHeroCard` and `JournalSubtleCard` do **not** read `cards` at all. `AppearanceStore` accepts
only `Soft`/`Outline`/`Open`; `PortablePreferences` and `WidgetSnapshot` also hard-code that exact
list. `L.kt` maps the three values to `label_soft` / `label_outline` / `label_open`
(EN `Soft` / `Outline` / `Open`; CS `Jemný` / `Obrysový` / `Vzdušný`).

### 1.3 Card components and call sites

- `JournalCard` (~14 call sites / `Panel` delegates to it): Appearance panels, Profile header,
  statistics, "Most practiced", session history, favourite artist, weekly goal, Settings cards,
  Activity panels, practice screens, widgets panels.
- `JournalSubtleCard` (~5 call sites): Home metric tiles, empty Home/Profile states, Home quote
  wrapper, Appearance layout previews.
- `JournalHeroCard` (Home): continuing-practice hero.
- `NatureQuoteCard` (Home): daily quote; wraps its own `JournalCard` inside a `JournalSubtleCard`.
- Many screens additionally build card-like containers directly with
  `Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, ...)`
  (Catalogue, Discover, badges, composer rows, repertoire rows, session rows, profile stat tiles).
  There are **41 direct `MaterialTheme.colorScheme.surface` usages** outside `JournalCard`.

---

## 2. Current card style comparison (code + actual rendering)

### 2.1 Actual token values

| | Soft (stored `Soft`, default) | Outline (stored `Outline`) | Open (stored `Open`) |
| --- | --- | --- | --- |
| Card fill | `palette.cardSurface` (= `base.surface`) | `palette.cardSurface` | `palette.background` (global `surface` swap) |
| Border | 1 dp, `divider` (`outlineVariant` = outline blended 8 % toward text) | 1 dp, `outline` | none |
| Border contrast on card surface | 4.00 – 5.42 : 1 | 3.45 – 4.91 : 1 | none (card = background, 1.00 : 1) |
| Shadow / elevation | 0 dp (dead `"Subtle"` branch never runs) | 0 dp | 0 dp |
| Corner radius | 14 dp (`shapes.medium`) | 14 dp | **0 dp** (`shapes.medium` globally 0 dp) |
| Internal padding / spacing | 14 dp / 10 dp | 14 dp / 10 dp | 14 dp / 10 dp |
| Hero card | Unchanged: shape 20 dp, accent 35 % border; fill follows global `surface` (becomes background in Open) | Unchanged | Accent 35 % border and 20 dp radius remain; fill becomes background |
| Subtle card | Unchanged: `surfaceContainerLow`, 14 dp, no border | Unchanged | `surfaceContainerLow`, **0 dp** corners, no border |
| Quote artwork | Shown (unless OS high contrast) | Shown | **Hidden** |
| Global side effects | none | none | `colorScheme.surface` becomes background everywhere; `shapes.medium` becomes 0 dp everywhere |

`palette.cardSurface` is simply `base.surface` in every theme/mode. Measured surface-vs-background
luminance contrast is only **1.05 – 1.13 : 1** in all eight theme/mode combinations.

### 2.2 Screenshot comparison

All screenshots were rendered on the disposable API 36 AVD `gould018-verify`
(`ro.kernel.qemu=1`, `-gpu swangle`) from the current debug APK, with the tour dismissed and no
user data seeded, so content and layout are identical between styles. Screenshots are at
`docs/design/card-style-audit/screenshots/`.

Naming: `home-<theme>-<style>-<mode>.png`,
`profile-<theme>-<style>-<mode>.png`,
and for Nocturne Ivory light only:
`library-…`, `catalogue-…`, `activity-…`, `appearance-colors-cards-…` per style.

- Themes: `nocturne-ivory`, `forest-practice`, `midnight-conservatoire`, `burgundy-salon`
- Styles: `soft`, `outline`, `open`
- Modes: `light`, `dark`

**Soft vs Outline:** across all four themes and both modes, Soft and Outline are **not
meaningfully distinguishable** in actual rendering. On Home, Profile, Activity, Library and
Appearance the only difference is a 1 dp line whose colour moves from the theme's blended
`divider` to its `outline`. In the light screenshots the card border is a faint warm/green/blue/
rose hairline in both; in dark screenshots both render as a faint light hairline. Side-by-side
screenshots have near-identical image sizes (e.g. Home Nocturne Ivory light Soft 346,421 B vs
Outline 346,364 B) and no perceptible hierarchy change. A user cannot tell which style is active
from the screen without opening the dropdown.

**Open:** this is visually "cards off", not a third card style. On Home the hero keeps its 20 dp
rounded accent-bordered look while the metric tiles become square tinted blocks, the weekly goal
card loses its border and blends into the background, and the quote card becomes a flat square
with no artwork. On Profile all outer cards disappear entirely (header, "This week", "Most
practiced", session history, favourite artist) while the inner statistic tiles remain rounded and
outlined — producing boxed tiles inside an invisible outer card. On Activity the goal, week and
year blocks float without grouping. On Catalogue the rows stop being cards and read as plain list
items; on Library and Settings the panels vanish while buttons and chips stay rounded. On the
Appearance screen the outer `Color & cards` / `Repertoire display` panels become borderless square
blocks while the dropdown buttons stay rounded, and the theme option cards become square while
their inner preview cards lose their border.

### 2.3 Per-theme / per-mode observations

| Theme / mode | Surface vs background | Soft border on surface | Outline border on surface | Visual result |
| --- | --- | --- | --- | --- |
| Nocturne Ivory light | `#FFFFFF` on `#F5F1EA` (1.13 : 1) | `divider #7B6F5F` (4.89 : 1) | `outline #827665` (4.44 : 1) | Soft ≈ Outline; cards carried by hairline |
| Nocturne Ivory dark | `#151819` on `#0B0D0E` (1.09 : 1) | `#8B8579` (4.85 : 1) | `#827C70` (4.31 : 1) | Soft ≈ Outline |
| Forest Practice light | `#FAFCF7` on `#F1F4EC` (1.08 : 1) | `#6A7959` (4.54 : 1) | `#71805F` (4.10 : 1) | Soft ≈ Outline |
| Forest Practice dark | `#111814` on `#0A100C` (1.07 : 1) | `#788878` (4.80 : 1) | `#6E7F6F` (4.23 : 1) | Soft ≈ Outline |
| Midnight Conservatoire light | `#F9FBFE` on `#F2F5FA` (1.05 : 1) | `#64778B` (4.45 : 1) | `#6B7F94` (3.98 : 1) | Soft ≈ Outline; weakest tonal step |
| Midnight Conservatoire dark | `#0F1622` on `#070C14` (1.08 : 1) | `#6A7B8F` (4.18 : 1) | `#5F7186` (3.62 : 1) | Soft ≈ Outline |
| Burgundy Salon light | `#FEFAFA` on `#F8F0F0` (1.08 : 1) | `#7E6065` (5.42 : 1) | `#86666C` (4.91 : 1) | Soft ≈ Outline |
| Burgundy Salon dark | `#1A1114` on `#120B0D` (1.05 : 1) | `#876E73` (4.00 : 1) | `#7E6469` (3.45 : 1) | Soft ≈ Outline; weakest outline contrast |

Open is uniform across themes/modes: the card/background boundary is 1.00 : 1 because the global
`surface` role is rewritten to the background colour.

---

## 3. Problems discovered

1. **Soft and Outline are the same design with a slightly different hairline colour.**
   Both are 1 dp, 0 dp elevation, 14 dp corners and the same fill. Only `divider` vs `outline`
   changes (a few percent of luminance). This fails the "clear and immediately recognizable visual
   identity" requirement in every theme and both modes.
2. **"Soft" has no softness.** Its only elevation/shadow branch checks `style == "Subtle"`, a value
   that is not accepted by the store, backup parser, widget snapshot or UI. It is unreachable dead
   code; Soft therefore renders exactly as a flat 1 dp outlined card.
3. **Open is "cards off", not a card style.** It swaps the global `colorScheme.surface` to
   `background` and zeroes `shapes.medium`, which affects every `Surface(color = surface)` and every
   `shapes.medium` consumer in the app — not only `JournalCard`. It also hides the Home quote
   artwork. This creates inconsistent mixtures on one screen (rounded hero + square tiles; boxed
   stat tiles inside invisible Profile cards; square theme cards with borderless inner previews).
4. **Card style only reaches a subset of cards.** `JournalHeroCard` and `JournalSubtleCard` ignore
   `cards`; direct `Surface(shape = shapes.medium, color = surface)` cards respond only
   accidentally through the global `surface`/`shapes.medium` swaps. `JournalCard`/`Panel` is the
   only component that reads the preference directly.
5. **Global palette mutation couples presentation style to theming.** `journalColors(dark,
   appearance)` changes the `surface` role based on `cards`, and the existing test
   `ThemeSurfaceRolesTest.openCardsModeLiftsTheBaseSurfaceButNotTheContainers` codifies this
   coupling. This is why Open leaks into dialogs/menus/rows/settings surfaces.
6. **The "Color & cards" section is stale and misleading.** It now contains only Card style;
   colour is configured in the theme gallery and mode panel above. There is no explanatory copy
   telling a user that theme selection changes the full palette while card style changes container
   treatment (and that theme previews already reflect the current card style).
7. **Weak surface separation.** Card fill vs background is 1.05–1.13 : 1 everywhere; cards depend
   almost entirely on the hairline border. Any borderless style (current Open, or a naive Flat)
   therefore loses grouping and boundary definition.
8. **Persistence surface is tightly hard-coded.** Allowed values appear in at least four places
   (`AppearanceStore.normalize`, `PortablePreferences`, `WidgetSnapshot`, `CustomizePanel`) plus
   `L.kt` labels. `WidgetSnapshot` throws (`require`) if an unexpected `cards` value is read, and
   `PortablePreferences` rejects anything outside the three strings.
9. **Theme preview consistency is good, but style previews are absent.** The gallery preview nests
   `OpusTheme` with the candidate theme and current card style, so it genuinely reflects both; the
   card-style dropdown itself gives no visual sample or explanation.

---

## 4. Accessibility findings

- **Text and interactive-state contrast** come from the complete theme palettes and remain governed
  by `ThemePaletteTest` (AA ≥ 4.5 : 1 normal text; ≥ 3 : 1 UI/graphical boundaries). Card style does
  not change text colours, selected states, disabled states or semantic heatmap colours; no
  regression was observed in the screenshots.
- **Border contrast (Soft/Outline):** both are ≥ 3 : 1 against the card surface and background in
  all eight theme/mode combinations (Soft 4.00–5.42 : 1, Outline 3.45–4.91 : 1). They satisfy the
  graphical-boundary threshold, but are not distinguishable from each other and both depend on a
  1 dp line.
- **Open boundary:** 1.00 : 1 (zero boundary). Grouping relies on spacing only; clickable cards
  (profile history, favourite artist, catalogue rows, settings rows) lose the container cue. Inner
  Profile statistic tiles remain bordered (`outlineVariant` 40 % alpha + 12 dp radius) while their
  outer card disappears, which is inconsistent.
- **Surface-vs-background contrast** is only 1.05–1.13 : 1. A flat/fill-only style cannot meet a
  3 : 1 card-boundary threshold on the current palettes. Any recommendation using a borderless fill
  must either (a) provide explicit non-boundary affordances for clickable items (chevron, ripple,
  ≥ 48 dp target, clear heading), (b) strengthen the per-theme card fill token (requires re-running
  palette contrast tests), or (c) accept that the boundary is decorative grouping only.
- **Shadows are not a contrast mechanism in dark mode.** On dark backgrounds (#0B0D0E, #0A100C,
  #070C14, #120B0D) a black elevation shadow is effectively invisible; an "Elevated" style must
  pair elevation with a tonal fill lift and/or a hairline boundary, not rely on shadow alone.
- **Accessibility of the control itself:** the dropdown reports its current value; there is no
  visual preview. New style names must be localized and the helper text must not rely on colour
  alone to explain the difference. Selected theme state already uses radio + border + check + text
  ("Selected"), which is good.
- **Artwork removal:** Open removes the Home quote landscape image. That is a content regression
  unrelated to container style (high-contrast mode is a separate accessibility opt-out).
- **Screenshot scope:** all evidence is from a disposable API 36 emulator with a debug APK; no
  physical-device, font-scaling or TalkBack session was run for this audit.

---

## 5. Alternative concepts

Initial hypotheses were Elevated / Flat / Outlined. Evaluated against the four themes, both modes,
the existing token set and the editorial visual language:

| Concept | Identity | Strengths | Risks |
| --- | --- | --- | --- |
| Keep Soft / Outline / Open | None between Soft and Outline; Open = off | No work | Fails the requirement; Open breaks hierarchy and is internally inconsistent. **Reject.** |
| **Elevated / Flat / Outlined** | Raised depth, tonal panel, explicit border | Clear three-way contrast; maps cleanly to existing palette tokens (`cardSurface`/`elevatedSurface`, `divider`/`outline`, `surface`); works across all four themes; no new dependencies | Flat boundary contrast is low on current palettes; Elevated needs a hairline/tonal lift in dark mode; must avoid global `surface`/`shapes.medium` mutation |
| Elevated / Outlined only (two styles) | Depth vs border | Simpler, both accessible | Drops a genuinely useful dense-list option; user explicitly wants three recognizable styles. **Not recommended.** |
| Editorial / Accent-rule style (accent top bar or left rule) | Brand-specific | Strong Gould character | Competes with semantic accents and Hero card; harder to apply consistently; more visual risk. **Optional future direction, not for the first implementation.** |

The recommended direction is **Elevated / Flat / Outlined**, provided each style has a distinct
token recipe and the global surface/shape side effects are removed.

---

## 6. Final recommendation

### 6.1 Answers to the audit questions

1. **Should Colors & Cards remain?**
   **Not in its current form or name.** Remove the "Color" claim: colour is owned by the four
   complete themes and the System/Light/Dark mode control. Keep a single, clearly labelled
   **Card style** section (same place, or directly under the theme gallery) with one line of helper
   copy: the theme sets the palette; card style changes borders, corners and depth only. If the
   section remains nested with density/sort, name it "Layout & cards" rather than "Color & cards".

2. **Which controls genuinely need to remain independently customizable?**
   - Theme selection (four themes) and mode (System/Light/Dark) — colour palettes.
   - **Card style** — container treatment (fill/border/elevation/corner radius), independent of
     palette; genuinely useful for density/readability preferences.
   - Density and Sort — repertoire presentation, unchanged.
   - Layout sections/metrics — unchanged.
   The theme does **not** need to own card style; card style does **not** need to touch colour
   accents, text colours or semantic colours.

3. **Should the three card styles stay or change?**
   **Change them.** Replace the indistinguishable `Soft`/`Outline` pair and the destructive `Open`
   mode with **Elevated**, **Flat**, **Outlined**. Keep stored IDs `Soft`, `Outline`, `Open` as
   permanent compatibility IDs (mapping `Soft → Elevated`, `Outline → Outlined`, `Open → Flat`) and
   accept the new names as aliases, mirroring the theme alias strategy. Do not add a Room migration
   or change the backup format.

4. **Final names.**
   - English: **Elevated**, **Flat**, **Outlined**.
   - Czech (suggested): **Vystouplé**, **Ploché**, **Obrysové**.
   - Stored canonical IDs: `Soft` (Elevated, default), `Outline` (Outlined), `Open` (Flat).

5. **What each style should look like** (token recipe, applied by one shared resolver to every card
   component, not via global `colorScheme.surface`/`shapes.medium` mutation):

   | | **Elevated** (stored `Soft`, default) | **Flat** (stored `Open`) | **Outlined** (stored `Outline`) |
   | --- | --- | --- | --- |
   | Fill | `palette.cardSurface` (optionally `elevatedSurface` in dark for a stronger lift) | `palette.cardSurface` (or a strengthened per-theme `cardSurface` token) | `palette.surface` / `palette.background` (minimal fill) or transparent over the page |
   | Border | 1 dp `semantics.divider` hairline (keeps ≥ 3 : 1 in all themes) | none | 1.5 dp `colorScheme.outline` |
   | Elevation | `shadowElevation = 2.dp`, `tonalElevation = 0.dp` | none | none |
   | Radius | 14 dp dedicated `cardShape.medium` (not global `shapes.medium`) | 14 dp dedicated `cardShape` (do not zero global shapes) | 14 dp dedicated `cardShape` |
   | Padding / spacing | 14 dp / 10 dp (unchanged) | 14 dp / 12 dp (slightly more breathing room since no border) | 14 dp / 10 dp |
   | Identity | Raised editorial panel: soft shadow + hairline + tonal fill | Calm borderless panel separated by fill and spacing | Explicit framed card with the strongest boundary |
   | Hero card | Keeps its 20 dp/accent/staff identity; gets the same shadow/border policy (accent edge remains semantic) | Keeps 20 dp/accent; fill and border follow Flat | Keeps 20 dp/accent; outer border uses `outline`/accent |
   | Subtle card | `surfaceContainerLow`, 14 dp, tonal; participates in shape/elevation policy | `surfaceContainerLow`, 14 dp, no border/shadow | `surfaceContainerLow`, 14 dp, hairline `outline` if needed for grouping |
   | Quote artwork | Always shown unless OS high contrast | Always shown | Always shown |
   | Side effects | None outside cards | None outside cards | None outside cards |

   **Flat accessibility caveat:** on current palettes `cardSurface` vs `background` is
   1.05–1.13 : 1, so borderless Flat cannot satisfy a 3 : 1 boundary threshold. Either strengthen
   the per-theme `cardSurface` fill token (and re-verify `ThemePaletteTest` contrast/distinctness) or
   define Flat as grouping-only for non-interactive panels and require clickable card-like rows to
   keep an explicit affordance (chevron/ripple/48 dp target). Do **not** solve this by reintroducing
   the global `surface = background` rewrite.

6. **Should theme selection and card style selection remain separate?**
   **Yes.** They are orthogonal: theme = complete colour palette (four themes × light/dark);
   card style = container depth/border/shape across whichever theme is active. Keep them as two
   clearly labelled controls. Make the separation explicit in the UI copy and keep the gallery
   previews reflecting the current card style (as they already do). Do not fold card style into the
   theme presets.

7. **Components and screens needing changes during implementation** (for the later coding stage,
   not this audit):

   - `JournalComponents.kt`: introduce/consume a single card-style token resolver; update
     `JournalCard`, `JournalHeroCard`, `JournalSubtleCard`; remove the dead `"Subtle"` branch.
   - `Theme.kt`: stop zeroing `shapes.medium` for `Open`; expose a dedicated `LocalCardShape` /
     card tokens; keep global shapes stable for buttons, fields, dialogs and sheets.
   - `ThemeColors.kt`: stop rewriting `colorScheme.surface` in `journalColors` based on `cards`;
     keep `cardSurface` in the palette and let the card resolver choose fill. (Only if Flat needs
     stronger separation, adjust the palette token deliberately and re-verify contrast tests.)
   - `NatureQuoteCard.kt`: decouple artwork from card style (only OS high-contrast may skip it).
   - `CustomizePanel.kt`: rename/restructure the section to Card style, add helper copy and style
     names, keep live previews; surface a clear selected state.
   - Direct card-like `Surface(shape = shapes.medium, color = surface)` usages in
     `ComposerCatalogueScreens.kt`, `ComposerFavorites.kt`, `DiscoverScreen.kt`, `BadgesScreens.kt`,
     `CompositionScreen.kt`, `EditorialComponents.kt`, `PracticeHistoryScreen.kt`,
     `RepertoireScreen.kt`, `ProfileScreen.kt`, `OpusApp.kt` (`SessionRow`), `SettingsScreen.kt`
     (`SettingsRow`), `CustomizePanel.kt` (`ThemeOptionCard`) — classify each as a card that follows
     the selected style or as a row/control that must stay stable; migrate card-like ones to the
     shared token. Also decide the inner Profile statistic tiles and theme preview mini-card.
   - `AppearanceStore.kt`: canonical alias mapping (`Soft`/`Elevated` → `Soft`,
     `Outline`/`Outlined` → `Outline`, `Open`/`Flat` → `Open`), safe unknown fallback, default
     `Soft` (now Elevated).
   - `PortablePreferences.kt` and `WidgetSnapshot.kt`: accept aliases/fallback; keep writing and
     validating canonical legacy IDs so old and new backups/widget snapshots remain compatible.
     `WidgetRefresh` already observes `cards`; confirm the widget rendering path stays coherent.
   - `i18n/L.kt`, `values/strings.xml`, `values-cs/strings.xml`: new style labels, renamed section
     title, helper copy; remove/replace old label usage where appropriate.
   - Tests: update `ThemeSurfaceRolesTest` (remove reliance on global surface swap),
     `AppearanceLayoutTest`, `ThemePaletteTest`, `WidgetSnapshot`/widget tests; add tests for the
     three style token recipes per theme/mode (fill/border/shadow/radius), legacy alias mapping,
     backup round-trip, preview consistency, contrast of Elevated/Outlined boundaries and Flat
     fallback behavior; extend `AppearanceLayoutUiTest` / `RedesignPersistenceTest` for selection,
     persistence and gallery preview.
   - `docs/design/GOULD-THEME-SYSTEM.md` and release notes: document the new card styles and the
     compatibility mapping.

### 6.2 Comparison table — current vs recommended

| Dimension | Current Soft | Current Outline | Current Open | **Recommended Elevated** | **Recommended Flat** | **Recommended Outlined** |
| --- | --- | --- | --- | --- | --- | --- |
| Recognizable identity | Low (near Outline) | Low (near Soft) | "No cards" | High: shadow + hairline | Medium: borderless tonal panel | High: visible frame |
| Fill | `cardSurface` | `cardSurface` | global `background` | `cardSurface` (+ tonal lift in dark) | `cardSurface` | `surface`/`background` |
| Border | 1 dp divider | 1 dp outline | none | 1 dp divider hairline | none | 1.5 dp outline |
| Shadow | 0 dp (dead branch) | 0 dp | 0 dp | 2 dp | 0 dp | 0 dp |
| Radius | 14 dp | 14 dp | 0 dp global | 14 dp dedicated | 14 dp dedicated | 14 dp dedicated |
| Cross-theme fit | Good | Good | Breaks hierarchy | Good | Good if fill tuned | Good |
| Light/dark fit | Hairline only | Hairline only | Boundary disappears | Shadow subtle in dark → hairline carries it | Weakest in minimal light/dark; depends on fill | Strong in both |
| Graphical boundary ≥ 3 : 1 | Yes (4.00–5.42) | Yes (3.45–4.91) | No (1.00) | Yes (hairline) | No on current palettes (1.05–1.13) — needs caveat/fill tune | Yes (3.63–4.70 vs background) |
| Affects only cards | Yes (JournalCard) | Yes (JournalCard) | **No** (global surface + shapes + quote artwork) | Yes | Yes | Yes |
| Recommendation | Replace | Replace | Replace | **Keep as default** | **Adopt with accessibility guard** | **Adopt** |

---

## 7. Suggested implementation stages (not started)

1. **Stage A — Tokens & compatibility.** Define the card-style token model
   (fill, border width/colour, dedicated shape, shadow, padding), canonical alias mapping in
   `AppearanceStore`, alias-aware parsing in `PortablePreferences` and `WidgetSnapshot`, EN/CS
   strings and `L.kt`. Keep stored IDs `Soft`/`Outline`/`Open`; output canonical legacy IDs.
2. **Stage B — Card rendering.** Refactor `JournalCard`/`JournalHeroCard`/`JournalSubtleCard` to the
   shared resolver; remove `cards == "Open"` from `journalColors`, `OpusTheme` shapes and
   `NatureQuoteCard`; migrate direct card-like surfaces; leave controls, dialogs, rows, sheets and
   global shapes stable; decide Flat fill handling and document the boundary caveat.
3. **Stage C — Appearance UI.** Rename `Color & cards` to Card style (or Layout & cards), update the
   dropdown names/helper text, add clear style preview/selection, keep gallery previews in sync and
   localize.
4. **Stage D — Tests & visual verification.** Unit tests for tokens/aliases/backups/previews/
   contrast; update existing theme tests; run `scripts/verify-fast.sh`,
   `scripts/verify-integration.sh`; capture fresh emulator screenshots for all four themes × two
   modes × three styles and visually check them; no physical-device claims.
5. **Stage E — Documentation & release notes.** Update `GOULD-THEME-SYSTEM.md`; note the visual
   change for existing `Soft`/`Outline`/`Open` selections and the compatibility mapping; release
   gate/tag/approval policy unchanged.

---

## 8. Risks and compatibility considerations

- **Stored preferences:** existing values `Soft`, `Outline`, `Open` exist in
  `goldberg-appearance.xml` and backup fixtures (`stage3b/*-v5.json` use `"Outline"`). Keeping these
  as canonical IDs avoids Room migrations and backup-format changes; alias acceptance is additive.
- **Backups:** `PortablePreferences` currently rejects anything outside the three strings. If new
  names are accepted on import, keep exporting canonical legacy IDs so older Gould builds can still
  read new backups. A round-trip test is required.
- **Widget snapshot:** `WidgetSnapshot.from` uses `require(cards in ...)` and would throw on a new
  value; update validation to canonicalize/fallback before any UI value changes ship.
- **Visual change for existing users:** mapping `Soft → Elevated` (adds shadow/hairline) and
  `Open → Flat` (restores card fill and artwork, removes square/zero-radius behavior) changes what
  current selections look like. That is the intended repair, but it must be documented in release
  notes; users who chose Open expecting "no cards" should understand it becomes a calm filled panel.
- **Palette risk:** strengthening `cardSurface` for Flat would touch the four-theme palette table
  and could fail existing contrast/distinctness assertions (`ThemePaletteTest`, `ThemeSurfaceRolesTest`).
  Prefer no palette change unless explicitly approved; if changed, re-run all palette tests and
  re-capture the theme gallery.
- **Global surface coupling:** removing the `journalColors` `surface` swap affects all 41 direct
  `colorScheme.surface` usages; each must be reviewed so dialogs, menus, sheets, chips, rows and
  bottom navigation keep their intended containers.
- **Dark-mode shadows / performance:** `shadowElevation` is nearly invisible on dark backgrounds and
  adds a draw cost; pair with the hairline/tonal lift and keep elevation small (≤ 2 dp). No motion
  or animation is needed (reduced-motion safe).
- **No changes authorized here:** this audit does not authorize implementation, commits, pushes,
  merges, tags, releases, palette edits, preference/backup changes or Room migrations. No physical
  phone was accessed; all screenshots are disposable-emulator evidence only.

---

## 9. Screenshot evidence index

Directory: `docs/design/card-style-audit/screenshots/` (60 PNGs, all genuinely rendered).

- `home-{nocturne-ivory,forest-practice,midnight-conservatoire,burgundy-salon}-{soft,outline,open}-{light,dark}.png` — 24 files, Home with affected `JournalCard`, `JournalSubtleCard`, `JournalHeroCard` and nested quote card.
- `profile-{…same 24 combinations…}.png` — 24 files, Profile with multiple `JournalCard` panels and inner statistic tiles.
- `library-nocturne-ivory-{soft,outline,open}-light.png`
- `catalogue-nocturne-ivory-{soft,outline,open}-light.png`
- `activity-nocturne-ivory-{soft,outline,open}-light.png`
- `appearance-colors-cards-nocturne-ivory-{soft,outline,open}-light.png` —12 files showing the `Color & cards` section and theme gallery.

Emulator session log (ignored build directory): `app/build/card-style-session.log`.
