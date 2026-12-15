# Gould — Visual, Theme & Cosmetics Audit

**Scope:** complete Android application, its theme architecture, its existing cosmetic and
achievement systems, and a modernization strategy with prioritised recommendations.
**Type of work:** investigation and design only. No source, schema, version, signing, asset or
achievement change was made.

| Fact | Value |
| --- | --- |
| Repository | `~/Projects/Gould`, branch `main` |
| Baseline commit | `e4b3e64` (`docs(verification): record the post-commit FAST tier audit`) + uncommitted working-tree edits listed in §11.4 |
| Build config baseline | `versionCode = 19`, `versionName` resolves to `0.19.0-dev` (or `0.19.0` when `-PgoldbergStable=true`), `applicationId`/namespace `com.opus.piano`, `minSdk 30`, `compileSdk`/`targetSdk 37`, Room schema **16** |
| Latest published app | **Gould 0.18.0**, GitHub *pre-release*, `versionCode 18` (`CHANGELOG.md`, `docs/ai/GOULD-CURRENT-STATUS.md`) |
| UI source today | 48 files, 8 006 lines under `app/src/main/java/com/opus/piano/ui/`; 21 920 lines in `app/src/main/java` |
| Evidence used | source inspection, resource inspection, build configuration, packaged debug APK, computed WCAG contrast ratios, and the owner-captured device screenshots in `docs/app screens for fix/` (dated 2026‑11‑27) |

**Honesty note on visual evidence.** I did not render the application; no emulator or device was
started, and no screenshot in this report was produced by me. Every visual statement below is
either (a) a source-level structural fact, (b) a measured value (contrast, byte size, entry
sizes), or (c) explicitly labelled as an observation from the **owner's 0.15-era device
screenshots**, several of whose localization defects have already been fixed in the current
source (see §10.4). Statements about how the current build *looks* on a device remain unverified
until someone renders it; §10.9 lists exactly what must be checked that way.

---

## 1. Executive summary

Gould already has more visual system than most applications of its size: one typography scale,
two bundled typefaces, a semantic colour layer (`JournalSemantics`), an accent-family abstraction
that fixed the historical "everything turns pink" defect, shared card/button/navigation
components, code-drawn medals, a weekly cosmetic reward loop and a 33-entry achievement registry.
The foundation is genuinely good. The problem is not that Gould lacks a design system — it is that
**the design system is incomplete at exactly the places where identity lives**, and several
surfaces have drifted away from it.

Nine findings drive the whole strategy:

1. **Themes change the accent and nothing else.** All four accents (Gold, Olive, Rose, Slate) share
   one ivory/nocturne neutral ramp. Olive therefore reads as "Gold with green buttons", which is
   precisely the "Olive theme consistency" complaint recorded in project history. A theme must own
   a *surface family*, not only a primary colour.
2. **Theme selection is not previewable.** A locked theme is a text line ("Unlocks at a 30-day
   streak"); there are no swatches, no mock card, no in-place preview. `AppearancePreview` exists
   but has no call site that passes a *candidate* theme, so it can only ever preview what is
   already applied.
3. **Personalisation is split across two persistence systems.** Light/dark and typography live in
   Room `profile_settings`; accent, card style, density, sort and theme ownership live in the
   `goldberg-appearance` SharedPreferences file. Two writers, two backup encodings, one visual
   concept.
4. **A whole preference surface is dead.** `homeSections`, `hiddenHome`, `metrics`,
   `profileSections` and `hiddenProfile` are persisted, normalised, backed up, localised — and read
   by no screen. Users cannot reorder Home or Profile sections, and the stored ordering is
   silently meaningless. This is the largest "technically present but unusable" feature in the app.
5. **Cosmetics are already real, but shallow and oddly scoped.** Sixteen items across five
   categories, weekly-goal unlock, rarity-weighted deterministic selection, Room ownership and
   loadout tables, backup support — an architecture most apps never reach. Yet the collection is a
   flat card list with no grouping, the "preview" is a glyph in a tinted tile, and two of the five
   categories (`HEATMAP`, `GRAPH`) recolour *data visualisation*, where colour already carries
   meaning.
6. **Achievements and cosmetics do not know about each other.** 33 badges, 16 cosmetics, zero
   connections. Every cosmetic comes from the same weekly loop, so rarity is decorative rather
   than earned — `LEGENDARY` means "the seed picked it", not "you did something remarkable".
7. **The identity is under-used.** Gould has licensed catalogue artwork (76 works), 98 composer
   portraits, engraved canvas medals, Cormorant Garamond + Inter, a staff-lines motif and a
   nature-quote artwork. These are the raw material of a recognisable look, and today they are each
   used locally rather than composed into a system.
8. **Several shipped surfaces are unreachable or duplicated** (`WRAPPED`, a second non-embedded
   Catalogue layout, `BachWorkScreen`, an unreachable `"Subtle"` card branch, an unused
   `requirement` field on every cosmetic). Small individually; together they make the UI code
   harder to reason about than the product requires.
9. **Two measurable visual/quality defects exist regardless of taste:** the cold-start window
   background does not match the app background in either mode, and card separation is 1.09:1
   (dark) / 1.13:1 (light) in luminance contrast, so "cards" are carried almost entirely by a
   hairline border.

**Recommendation in one line:** keep the component vocabulary and the accent-family mechanism,
generalise it into a *theme definition that owns surfaces and neutrals as well as accents*, add a
real preview + collection surface, connect achievements to cosmetically meaningful rewards, and
delete the dead preference surface rather than building UI for it first.

---

## 2. Complete screen and surface inventory

### 2.1 Navigation shell

`AppNavigation.kt` defines the route set; `OpusApp.kt` hosts one `NavHost` inside a `Scaffold` with
`JournalNavigationBar` (5 tabs) and a global `SnackbarHost`. Window is capped at `maxWidth = 840.dp`.

| Tab | Route constant | Screen composable |
| --- | --- | --- |
| Home | `OVERVIEW` | `BalancedHome` |
| Library | `REPERTOIRE` | `RepertoireScreen` (2 tabs: *My Repertoire* / *Catalogue*) |
| Activity | `ACTIVITY` | `ActivityScreen` |
| Studio | `PRACTICE` | `PracticeScreen` → `PracticeReviewScreen` |
| Profile | `PROFILE` (`"HOME"`) | `ProfileScreen` |

Secondary destinations: `SETTINGS`, `COSMETICS`, `BADGES`, `BADGE/{id}`, `DISCOVER_ENTITY/{id}`,
`BACH_WORK/{id}`, `BACH_COLLECTION/{id}`, `PIECE/{id}`, `RECORDINGS/{key}`, `HISTORY`,
`HISTORY_PIECE/{id}`, `HISTORY_CATALOG/{id}`, `PREVIOUS`, `WRAPPED`.
Plus four home-screen widgets (RemoteViews) and one onboarding overlay (`GuidedTourHost`).

### 2.2 Screen-by-screen audit

Legend for "Scope": **R** = needs redesign, **C** = targeted correction, **K** = keep as is.

| # | Surface | Current visual design | Main components | Theme dependencies | Inconsistencies / problems | Improvement | Scope |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | **Home** (`BalancedHome.kt`, 236 L) | Time-of-day greeting, `headlineLarge` name in Cormorant, hero "Continue" card with artwork + full-width primary button, two stat cards, weekly-goal card with two progress bars, nature-quote card | `JournalViewport`, `JournalHeroCard` (+`StaffLines`), `JournalSubtleCard`, `JournalNumberText`, `LinearProgressIndicator`, `NatureQuoteCard` | `colorScheme`, `LocalJournalSemantics.action/success/streak`, `LocalAppearance.cards` | Layout is fixed; `homeSections`/`hiddenHome`/`metrics` are ignored; hero card and quote card are both visually "loud"; the weekly goal card duplicates Activity's goal block in a second visual language (different padding, different progress colours); no artwork identity for free practice | Introduce one "editorial lead" slot and one consistent metric tile; unify progress component with Activity; either implement section prefs or delete them | **R** |
| 2 | **Library — My Repertoire** (`RepertoireScreen.kt`, 257 L) | `LibraryHeader` + `PrimaryTabRow`; rows with 44×54 artwork, title/composer/metadata, overflow menu, four-segment stage bar and minutes | `Surface` rows, `CompositionArtwork`, `PieceRowContent`, `LearningStatus` bars, `LibraryFilterSort` menu | `shapes.small`, `primary.copy(alpha=.15f)` for empty bar segments | Repertoire row spends three lines on metadata but only two on identity; stage bar is unlabelled colour blocks for screen-reader users except via a duplicated `contentDescription`; sort order lives in `CustomizePanel` (Settings) *and* in the header menu (two entry points, one value) | Make the stage bar labelled and theme-aware; consolidate sort into the header only | **C** |
| 3 | **Library — Catalogue** (embedded `DiscoverScreen.kt`, 933 L) | Search field, filter chip row, result cards, suggestion overlay, "recently viewed" strip | `EditorialSearchField`, `CatalogueRow`, `AvailabilityPill`, `FilterCategory`, `CatalogueFilterButton` | `shapes.medium`, `primary`, `surface`, `outlineVariant` | By far the densest screen; `embedded=false` layout branch (its own header/padding set) is **unreachable** — only `RepertoireScreen` calls it, always with `embedded=true`; result rows mix three type styles for equal-weight data | Delete the dead layout branch; give the catalogue one result card with a fixed information hierarchy | **C** |
| 4 | **Composer profile** (`DiscoverDetailScreen` artist branch) | Full-bleed `ComposerProfileHero` portrait with gradient scrim and white type, favourite toggle, curated work list or MusicBrainz work list | `ComposerProfileHero`, `ComposerFavoriteButton`, `CatalogueRow`, `EditorialMetadata` | Hardcoded white/black scrims (`Color.White`, `Color(0x…000000)`) — intentionally contrast-safe over photography, but theme-blind | White labels over a scrim ignore the active light/dark mode entirely; entity pages still expose catalogue plumbing (`fieldLabel` set includes low-value fields) | Add a scrim token pair (light/dark) and a "detail vs. plumbing" disclosure | **C** |
| 5 | **Work detail** (`CatalogueWorkScreen`, 805 L file) | Hero artwork, work metadata, movement grid with per-movement state, `ModalBottomSheet` movement popup | `WorkCard`, `MovementTile`, `StateBadge`, `StateCount`, `MovementPopup` | `movementStateColor()` uses literal hexes selected by background luminance | Learning-state colours are a **second palette** that duplicates Gold (`#E9C58A` equals the Gold dark primary) without belonging to the accent system | Fold learning states into `JournalSemantics` | **C** |
| 6 | **Collection detail** (`CatalogueCollectionScreen`) | Collection artwork grid → work cards | `CollectionCard`, `WorkCard` | `shapes.medium` | Visually the strongest browsing surface in the app; the treatment is not reused anywhere else | Promote this card language to the catalogue default | **K**→C |
| 7 | **Composition detail** (`CompositionScreen.kt`, 135 L) | Artwork hero, title/composer, practice action, session history link | `CompositionArtwork`, standard buttons | `primary` | The only surface where the work's own artwork gets real space; elsewhere artwork is thumbnail-sized | Use this hero as the template for Work and Composer pages | **C** |
| 8 | **Studio** (`PracticeScreen.kt`, 271 L) | Large central timer, status dot + label, session-piece selector, notes/metronome disclosures, sticky bottom action stack (Start/Pause, Record, Finish) | `JournalPrimaryButton`, `JournalSecondaryButton`, `ActivityIndicator` | `JournalSemantics.success/streak` for detection states | Bottom stack grows to three stacked full-width buttons plus disclosures — the tallest control area in the app; status vocabulary is a string enum mapped through `L.fixed` | Introduce a single primary action + overflow; make the timer the only "hero" | **R** |
| 9 | **Practice review** (`PracticeReviewScreen.kt`, 142 L) | Post-session review with editable notes/reflection, per-part rows | `SessionRow`, dialogs | `surface` | Shares almost no visual language with Studio (different spacing, different header) | Reuse the Studio header and action bar | **C** |
| 10 | **Activity** (`ActivityScreen.kt`, 764 L) | Goal card with reward state, week overview, annual heatmap (48 dp cells, horizontal scroll), freezes, statistics, manual-entry list, claim dialog | `Panel`, `YearHeatmap`, `ActivityLegend`, `IntensityLegend`, `RewardClaimDialog`, `GoalEditor`, `ManualActivityDialog` | `LocalJournalSemantics` (success/streak/miss), `activityContainer()`, plus `graphAccent` from the equipped GRAPH cosmetic | 764 lines in one file with 8 dialogs; the week/heatmap/legend block is a bespoke data-visualisation that no other screen follows; cosmetic accent can override goal progress colour | Split into `ActivityScreen` + `HeatmapSection`; make the heatmap a first-class shared component | **R/C** |
| 11 | **Unified history** (`UnifiedActivityHistoryScreen`) | Session + manual entries in one list | `SessionRow` variants | `surface` | Presented via Profile; visually identical to the Profile list sections, so it reads as a sub-page of Profile rather than a journal | Give history its own header treatment and date grouping | **C** |
| 12 | **Piece history** (`PracticeHistoryScreen.kt`) | Per-piece/per-work session list with edit/delete icons | rows + `IconButton`s | `surface` | Fine; two affordances compete with row tap | Keep | **K** |
| 13 | **Previous takes** (`PreviousScreen.kt`, 248 L) | Recording list with play/export/delete | rows + `IconButton`s | `surface` | Dense icon row; no waveform or take identity beyond a name | Add take numbering and duration identity | **C** |
| 14 | **Recordings / reference shelf** (`RecordingsScreen.kt`) | Per-piece interpretation list, preferred star | rows | `primary` | Star semantics ("preferred") are not explained in place | Keep | **K** |
| 15 | **Badges** (`BadgesScreens.kt`, 154 L) | `LazyVerticalGrid` of `MedalArtwork` cards with measured shared text slots, filter chips, sort, "recently unlocked" rail | `MedalArtwork`, `Panel`, `FilterChip`, `Choice` | Medals are **fixed metal colours**, independent of theme | Medal metal is theme-independent by design; on Rose/Slate the gold/steel coins are the only warm objects on screen, which either reads as intentional trophy metal or as a foreign element — needs an explicit decision, not an accident | Decide: medals are "physical objects" (keep fixed) or "themed artefacts" (tint the rim) | **C** |
| 16 | **Badge detail** (`BadgeDetailScreen`) | 224 dp medal, rarity eyebrow, requirement panel, progress | `Heading`, `Panel`, `LinearProgressIndicator` | `primary` | Excellent information design; the one place rarity is fully explained | Reuse its panel pattern elsewhere | **K** |
| 17 | **Profile** (`ProfileScreen.kt`, 218 L) | Header with 3 icon actions, avatar (cosmetic background + frame), name, bio, Google sign-in, badge showcase strip, 2×2 statistics, "this week", favourite artist card | `JournalCard`, `MedalArtwork`, metric tiles, `ArtistPortrait` | `equipped["FRAME"/"BACKGROUND"/"AVATAR"]` colours applied directly as `Color(cosmetic.color.toInt())` | `profileSections`/`hiddenProfile` ignored; only 2 of 5 configured statistics are shown (`take(2)`); "This week" is English-formatted numbers inside a localised line (**fixed in current source**, see §10.4); three icon buttons in a row with one of them (collection) not obviously distinct from badges | Rebuild as a composed "identity" head + section stack with working ordering; give cosmetics a real preview here | **R** |
| 18 | **Profile editor** (`ProfileEditor.kt`, 142 L) | Full-height `AlertDialog` with avatar picker, name, bio, favourite artist/piece/era fields | `AlertDialog`, `EraAutocomplete`, `ArtistAutocomplete` | `surface`, `outline` | **The most fragile surface in the app**: a dialog that itself opens two more alert dialogs (unsaved-changes confirm, draft recovery). The owner screenshot in `docs/app screens for fix/` shows a confirm dialog stacked over the editor with content visible and clipped behind it | Convert to a dedicated destination or a full-screen sheet with in-page state, not nested modals | **R** |
| 19 | **Settings — root** (`SettingsScreen.kt`, 263 L) | Five grouped `JournalCard` sections with chevron rows | `CompactSection`, `JournalCard`, `SettingsRow` | `surface`, `outlineVariant.copy(.5f)` | Visually consistent and calm; group names are passed as raw English keys into `L.fixed` (`"Appearance & Customize"`, `"Data & Storage"`) | Keep layout; type the keys | **K**→C |
| 20 | **Settings — Appearance & Customize** (`CustomizePanel.kt`, 76 L) | Theme radio group (System/Light/Dark), typography radio group, accent `Choice` dropdown, locked-theme text list, a `Surface(primary)` chip containing "Start Practice", card style, density, sort, two previews, reset | `Choice`, `AppearancePreview`, `JournalCard` | The whole theme system, concentrated in one card | No swatches; locked themes are one grey line each; the accent chip is a stray CTA-shaped element inside a preference card; the preview only shows the *applied* theme; "Home layout"/"Profile layout"/statistic pickers referenced by `L.fixed` exist nowhere | Rebuild as a real Appearance page with theme gallery, live preview and section ordering | **R** |
| 21 | **Settings — Language / Smart Practice / Reminders / Data & Storage / Privacy / About** | Standard panels; sliders, switches, grouped rows | `Panel`, `SettingsRow`, `Slider`, `Switch` | `primary`, `surface` | `Slider` renders with default Material 3 colours against a warm surface (owner screenshot shows an under-specified slider track); About has three buttons laid out by hand-computed widths (`maxWidth/3-6.dp`) | Theme the slider; use `FlowRow` for About actions | **C** |
| 22 | **Cosmetics collection** (`CosmeticCollectionScreen` in `ActivityScreen.kt`) | Flat `verticalScroll` list of 16 cards: 52 dp glyph tile, name, rarity, owned/locked, "Selected"/"Equipped", Apply button | `CosmeticPreview`, `JournalPrimaryButton` | `primaryContainer.copy(.3f)` for selection, `primary` border | No grouping by category, no owned/locked filter, no collection count, no preview of the actual effect, no explanation of what each category does; reachable from **two** different places (Profile icon and Activity reward flow) | One real Collection screen, grouped, previewed, count-headed | **R** |
| 23 | **Onboarding tour** (`GuidedTour.kt`, 133 L) | 46 %-black scrim, 3 dp accent border on the anchor rect, bottom sheet card with topic/body/step counter | `TourAnchor`, `Surface`, live region | `primary` border, `Surface` sheet | Structurally strong (BackHandler, persisted progress, live region); scrim is mode-blind but always over content so acceptable | Keep; add an explicit "step 2 of 6" progress bar | **K** |
| 24 | **Easter eggs** (`HarpsichordScreen`, `TuxScreen`) | Full-screen novelty surfaces | — | Own palettes (`MusicalColors.terminal`, terminal font) | Intentional one-offs; `TuxScreen` loads a bundled monospace font | Keep, contained | **K** |
| 25 | **Wrapped** (`WRAPPED` → `ComingSoon`) | Static "coming in a future movement" panel + 7-day bar chart | `Heading`, `Panel`, `WeeklyActivity` | `primary` | **Unreachable** — nothing navigates to `Routes.WRAPPED`; ships 6 localized strings and a whole screen for a destination no user can open | Remove the route and the dead screen, keep the 7-day chart helper if Hunter wants it elsewhere | **Remove** |
| 26 | **Widgets** (4 RemoteViews) | Quick Practice, Weekly Activity, Monday–Sunday, annual adaptive | `WidgetRenderer` + 3 layouts | `journalColors(dark, appearance)` — shares the real scheme | Well done: widgets read the *same* colour function as the app, including accent and unlocks. Only weakness: layouts are fixed `sp` text sizes that do not scale with the user's font preference | Keep; note font-scale limitation | **K** |

### 2.3 Dialog and overlay inventory (49 `AlertDialog`/`Dialog` call sites)

Quote detail · badge unlock popup (global, deferred during capture) · showcase editor · piece
editor · delete piece · reset appearance · goal editor · manual activity add · manual activity
edit/delete · reward claim · day detail · statistic detail · restore-preview · draft-recovery ·
unsaved-profile confirm · discard-session · convert-session · recording consent · smart-practice
privacy consent · permission-denied notice · recovery-fresh confirm · delete recording · export
recording · interpretation editor · add movement session · movement popup (`ModalBottomSheet`) ·
profile editor (itself a dialog).

**Structural observation:** there is exactly **one** bottom sheet in the app
(`MovementPopup`), and it is the only place where the modern M3 surface hierarchy is used
deliberately. Everything else is a centre-screen `AlertDialog`. On a 5-tab phone app with this much
secondary content, that ratio is backwards: sheets are cheaper to dismiss and read better at large
font scales.

### 2.4 State coverage

| State | Present? | Where |
| --- | --- | --- |
| Loading | Yes — `EditorialSkeleton` (180 ms delay, no animation), `LinearProgressIndicator` | Library, Badges, Discover detail |
| Empty (repertoire) | Yes, with a "browse catalogue" action | `RepertoireScreen` |
| Empty (filtered) | Yes, distinct copy from true-empty | `RepertoireScreen` |
| Empty (badges filtered) | Yes | `BadgesScreen` |
| Empty (cosmetics locked) | **No** — locked items are shown as ordinary cards | `CosmeticCollectionScreen` |
| Error (catalogue) | Yes — `CatalogFeedback` + retry | Discover, Badges |
| Error (practice recovery) | Yes — dedicated dialogs and export path | `PracticeScreen` |
| Onboarding | Yes — 6-step guided tour with persisted progress | `GuidedTourHost` |
| Offline / metered | Yes — `AvailabilityPill`, media consent gate | Discover, Settings |
| Theme-unlock celebration | **No** — a theme silently becomes selectable | `AppearanceStore.recordStreakUnlocks` |
| Cosmetic-unlock celebration | Yes — reward card + claim dialog | `ActivityScreen` |

The two missing states are telling: cosmetics celebrate, themes do not, even though a theme is the
more visible reward.

---

## 3. Existing theme architecture

### 3.1 Layers

```
ProfileSettings (Room, profile_settings)
   theme      = "System" | "Light" | "Dark"
   typography = "Editorial" | "System"
   statistics = "time,pieces,sessions,streak"
        │
        ▼
MainActivity → OpusTheme(settings.theme, settings.typography, appearance)
        │                                   ▲
        │                          Appearance (SharedPreferences "goldberg-appearance")
        │                             accent, cards, density, sort, sections/metrics, unlockedThemes
        ▼
MaterialTheme(colorScheme = journalColors(dark, appearance), typography, shapes)
   + CompositionLocal: LocalAppearance, LocalJournalSemantics
        │
        ▼
MaterialTheme.colorScheme.*           — surfaces, text, dividers
LocalJournalSemantics.current.*      — success / streak / miss / action (+containers)
LocalAppearance.current.*            — card style, density, sort, accent ownership
```

### 3.2 Colour model

* **Neutral base** (`ThemeColors.kt`): two complete `ColorScheme`s, `JournalDarkPalette`
  (background `#0B0D0E`, surface `#151819`, variant `#242829`) and `JournalLightPalette`
  (background `#F5F1EA`, surface `#FFFFFF`, variant `#ECE5D9`). All M3 `surfaceContainer*` roles are
  derived explicitly — a documented fix for dialogs/sheets falling back to baseline violet.
* **Accent family**: `AccentPalette(primary, onPrimary, container, onContainer)` per accent per
  mode, in `DarkAccents`/`LightAccents`. `journalColors()` copies the accent family onto
  `primary`, `secondary`, `tertiary`, `inversePrimary` **and all their containers**, which is the
  precise fix for the historical global-pink defect: unset `tertiary` roles previously leaked
  Material's `#EFB8C8`. This mechanism is sound and should be preserved.
* **Semantics** (`JournalSemantics`): `success`, `successContainer`, `onSuccess`, `streak`,
  `streakContainer`, `miss`, `action`, `onAction`, `actionContainer`, `onActionContainer`.
  Success/streak/miss are intentionally fixed; `action` follows the accent.
* **Decorative**: `MusicalColors` (harpsichord keys), `ActivityColors` (training/day-off/miss),
  `MedalArtwork`'s 15 literals, `ComposerFavorites`' 5 white/scrim literals,
  `ComposerCatalogueScreens`' 3 learning-state literals. 23 literal ARGB values live outside the
  two theme files.

### 3.3 Typography and shape

* Bundled variable fonts: Cormorant Garamond (`cormorant_garamond.ttf`, 1.20 MB) for headings,
  Inter (`inter.ttf`, 877 KB) for text, both registered per weight with
  `FontVariation.Settings`, `includeFontPadding = false`, `fontFeatureSettings = "tnum"` globally.
* One explicit scale in `journalTypography()`: display 44/38/32, headline 34/28/24, title 22/16/15,
  body 15/14/12, label 14/12/11. `"System"` typography swaps both families for `FontFamily.Default`.
* `Shapes`: small 12 dp, medium 14 dp (0 dp when `cards == "Open"`), large 20 dp.
  Screens additionally use **25 inline `RoundedCornerShape(...)` literals** (buttons 14, chips 14,
  art 12, keycaps 3–8, tour 20–24, sheet 24), so radius is not fully tokenised.
* Spacing: `JournalSpace` (tiny 4, small 8, medium 16, page 20, large 28, touch 48). Used broadly
  but not universally — several screens hardcode 12/14/18/20 dp.

### 3.4 Persistence, ownership and backup

| Concern | Store | Backed up? |
| --- | --- | --- |
| Light/dark, typography, visible statistics, badge showcase | Room `profile_settings` | Yes (table export) |
| Accent, card style, density, sort, section order, unlock set | SharedPreferences `goldberg-appearance` | Yes (`PortablePreferences`, `unlockedThemes` only in modern formats) |
| Cosmetic ownership, loadout, reward grants | Room `cosmetic_ownership`, `cosmetic_loadout`, `activity_reward_grants` | Yes (raw table export, validated on restore) |

Restore behaviour is deliberately conservative and correct: `AppearanceStore.restore()` **unions**
the import's `unlockedThemes` into the current set, so an older backup can never take an earned
theme away; pre-unlock installs with a stored accent and no ownership record are grandfathered
(`storedUnlocked ?: (setOf("Gold") + storedAccent)`); unknown accents fall back to Gold rather than
inventing a colour. This is the strongest part of the current architecture and any redesign must
keep exactly these three rules.

### 3.5 Theme unlocks

`ActivityTheme` (in the shared KMP module) is the single owner of thresholds:

| Accent | Required day-streak days |
| --- | --- |
| `Gold` | 0 (always present) |
| `Slate` | 10 |
| `Olive` | 30 |
| `Rose` | 50 |

`newlyUnlockedThemes(persisted, streakDays)` is called from the one activity projection and its
result is persisted by `AppearanceStore.recordStreakUnlocks`. Ownership is a durable fact, never
derived from the live streak, so breaking a streak never re-locks. Correct and worth preserving.

### 3.6 Adding a theme today — the real cost

A new accent requires **seven** edits in **four** files, two of which are name lists that must stay
in lockstep:

1. `ThemeColors.DarkAccents`
2. `ThemeColors.LightAccents`
3. `AppearanceRules.accents`
4. `ActivityTheme` enum (`accent`, `requiredDays`)
5. `L.fixed()` map in `i18n/L.kt`
6. `values/strings.xml` `label_<theme>`
7. `values-cs/strings.xml` `label_<theme>`

Miss #3 or #4 and the theme silently cannot be owned; miss #5 and the UI shows the raw English key.
There is no compile-time guarantee. This is the key scalability defect to fix.

### 3.7 Verification of the current palette (measured)

WCAG 2.x contrast, computed from the source hex values:

| Pair | Dark (Nocturne) | Light (Ivory) |
| --- | --- | --- |
| `onBackground` / `background` | **16.05** | **13.98** |
| `onSurfaceVariant` / `background` | **10.24** | **4.99** |
| `primary` / `background` | **11.89** | **5.20** |
| `onPrimary` / `primary` | **10.32** | **5.86** |
| `surface` / `background` | 1.09 | 1.13 |
| `outline` / `background` | 4.70 | 3.94 |

Everything passes AA for text. Two consequences worth stating plainly:
the light `onSurfaceVariant` (4.99) has almost no headroom, so any future "softening" of secondary
text will fail AA; and **card separation is only 1.05–1.13:1**, which is why every card in the app
depends on a 1 dp `outlineVariant` border to be visible at all. A card system that can survive
without that border needs a wider surface ramp.

---

## 4. Problems and obsolete features

Severity: **P0** broken/unusable/seriously inconsistent · **P1** important modernization ·
**P2** worthwhile · **P3** optional.

| ID | Problem | Why it matters | Sev |
| --- | --- | --- | --- |
| T1 | **Accents do not own surfaces.** All four themes share one neutral ramp, so Olive/Rose/Slate are recoloured buttons on an unchanged Ivory/Nocturne page. | This is the root of the "Olive consistency" complaint: the theme does not read as a different room, only a different pen. It also makes four themes feel like one theme plus tints, which weakens the reward. | **P0** |
| T2 | **No theme preview or gallery.** `CustomizePanel` renders `Choice(accent…)` — a dropdown of names — and locked themes as `bodySmall` text lines. `AppearancePreview(theme, typography)` exists but is never called with a candidate theme. | A visual reward the user cannot see is not a reward. This is the single highest-leverage UI gap for the theme system. | **P0** |
| T3 | **Preferences split across two stores.** `theme`/`typography` in Room, `accent`/`cards`/`density` in SharedPreferences, both rendered on the same page. | Two writers for one concept: reset paths, backup paths and normalisation rules differ; a future "theme" that needs both an accent and typography has no transaction. | **P1** |
| T4 | **Dead preference surface.** `homeSections`, `hiddenHome`, `metrics`, `profileSections`, `hiddenProfile` are read, normalised and backed up but consumed by no screen; no UI writes them. `L.fixed` even carries labels for them ("Home layout", "Profile layout", "First statistic", "Second statistic"). Profile additionally ignores `metrics` and shows `settings.statistics.take(2)`. | The app pretends to offer layout customisation it does not have, and its backup format carries values that mean nothing. Either implement or remove. | **P0** |
| T5 | **Cosmetic categories recolour data.** `HEATMAP` supplies the year-heatmap accent; `GRAPH` replaces the goal-progress bar colour. | Colour on those surfaces already encodes meaning (training/intensity/success), and `JournalSemantics` exists precisely to keep meaning fixed. A cosmetic must not be able to make "completed" look like a different state. | **P1** |
| T6 | **Achievements and cosmetics are disconnected.** 33 badges; 16 cosmetics all granted by the same weekly loop. Rarity is a random-draw weight, not earned significance. | The two progression systems are the app's long-term reward layer; leaving them parallel wastes both. Also, one weekly rule for all 16 items makes items feel interchangeable. | **P1** |
| T7 | **Collection screen is a flat 16-row list**, no category grouping, no owned/locked filter, no collection count, no real preview, no explanation of what a category does. | It is the inventory for the entire cosmetics system and the only place a user can equip anything. It is also reachable from two unrelated entry points. | **P1** |
| T8 | **Cold-start backgrounds mismatch the app.** `Theme.Opus` sets `windowBackground #121410`; `Theme.Goldberg` overrides it with `goldberg_ivory` = `#F5F0E6` (light) / `#171918` (night); the Compose background is `#F5F1EA` / `#0B0D0E`. Splash background is `#FDFCF8` with no night variant. | Every cold start shows a different colour than the first frame in three of four combinations. Cheap to fix, immediately visible. | **P1** |
| T9 | **Nested modal dialogs.** `ProfileEditor` is an `AlertDialog` that opens further `AlertDialog`s (unsaved confirm, draft recovery). Owner screenshots show the confirm stacked over a still-visible editor with clipped content. | Fragile back-stack behaviour, broken large-font layout, and the only place in the app where two modal layers can be visible at once. | **P1** |
| T10 | **Unreachable code shipped as UI.** `Routes.WRAPPED` + `ComingSoon` (nothing navigates to it); `DiscoverScreen(embedded = false)` layout branch (only caller passes `true`); `BachWorkScreen` (one-line alias, unused); `JournalCard`'s `style == "Subtle"` shadow branch (only Soft/Outline/Open are storable); `ActivityCosmetic.requirement` (never rendered, and already inaccurate: it says "weekly minutes goal" while rewards need sessions **and** minutes). | Dead branches in a UI this dense are a correctness hazard: a future edit can "fix" the wrong one. | **P2** |
| T11 | **Hardcoded palettes outside the theme.** 23 literal ARGB values: 15 in `MedalArtwork`, 5 in `ComposerFavorites` (white type + black scrims), 3 in `ComposerCatalogueScreens` (learning states — one of which is byte-identical to the Gold accent). | Third and fourth colour authorities erode the semantic layer, and the learning-state set will drift from any new accent. | **P1** |
| T12 | **Card separation is 1.05–1.13:1.** | Cards are invisible without their hairline border; `cards == "Open"` removes the border *and* the tonal step, so "Open" is effectively "no cards". | **P2** |
| T13 | **Typography has exactly two options** (Editorial / System) and no size scale independent of system font scaling. | For a practice app used at arm's length on a music stand, a reading-focused scale is a legitimate cosmetic/preference axis. | **P2** |
| T14 | **Radius and spacing are partly inline** (25 inline `RoundedCornerShape`, several literal dp paddings per screen). | Not user-visible today; it is why a "make all cards squarer" theme cannot be a data change. Prerequisite for theme-level shape expression. | **P2** |
| T15 | **Decoration is local, not systemic.** Staff lines appear in `JournalHeroCard` and `CompositionArtwork` placeholder only; the nature artwork is one 2.2 MB PNG used behind one card and skipped in high-contrast/open modes. | Gould's recognisable motifs exist but are not a vocabulary the user can vary or collect. | **P2** |
| T16 | **Theme unlocks are silent.** A theme becomes selectable with no notice, unlike cosmetic rewards which get a card + claim dialog. | Inconsistent reward grammar inside one app. | **P2** |
| T17 | **Settings group keys are raw English strings** (`"Appearance & Customize"`, `"Data & Storage"`) mapped through `L.fixed`. | Works today; any new key silently renders English in Czech. | **P3** |
| T18 | **Debug APK is 122 MB** (unminified multi-dex 42 MB `classes.dex`, 29 MB stored `catalogue.dbz`) and 39 MB of the repo is bundled assets. | Not a visual defect, but it is the single largest quality number in the app and it constrains asset-led visual work (backgrounds, textures, more artwork). | **P2** |

---

## 5. Ten visual directions with measured palettes

Each direction is a **complete theme definition**: neutral surface ramp + accent family + secondary
+ accent-of-meaning, in light and dark. That is what makes them distinct identities rather than
tints; §9 explains how they become data.

All ratios below were computed from the hex values. Target: text ≥ 4.5:1, UI/large ≥ 3:1.
Every direction passes AA for body text and for accent-as-text; `onPrimary` pairs are ≥ 3:1 (most
≥ 7:1) so filled buttons stay legible at large font scales.

### 5.1 Nocturne Ivory — *the refined current identity*

The default, corrected: keep the brass accent, widen the surface ramp so cards no longer need a
border, and add a cool accent for secondary emphasis so the palette is not monochrome-sepia.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#0B0D0E` | `#F5F1EA` |
| surface | `#151819` | `#FFFFFF` |
| surfaceVariant | `#242829` | `#ECE5D9` |
| outline | `#827C70` | `#827665` |
| primary | `#E9C58A` | `#825E2C` |
| onPrimary | `#211C15` | `#FFFFFF` |
| secondary | `#C9A46A` | `#6E5127` |
| accent (cool) | `#A6BACC` | `#4E6274` |
| text | `#F0E8DE` | `#27221E` |
| muted text | `#BDBCB7` | `#716656` |

Measured — dark: text 16.05, muted 10.24, primary 11.89, onPrimary/primary 10.32, accent 9.75.
Light: text 13.98, muted 4.99, primary 5.20, onPrimary/primary 5.86, accent 5.61.
**Character:** warm editorial. **Screens that benefit:** Home, Profile, Badges.

### 5.2 Paper and Ink — *warm ivory and paper*

A true paper theme: sepia neutrals, ink-brown primary, oxblood accent. The closest sibling to the
current identity but visibly a different material.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#14120F` | `#F7F2E7` |
| surface | `#1D1A16` | `#FFFDF7` |
| surfaceVariant | `#2A2621` | `#EDE4D3` |
| outline | `#8B8172` | `#8C7F69` |
| primary | `#D9C3A0` | `#6B5236` |
| onPrimary | `#1B1712` | `#FFFDF7` |
| secondary | `#B39A72` | `#8A6E4B` |
| accent | `#C79A6E` | `#9A4A34` |
| text | `#EFE7D9` | `#201B14` |
| muted | `#B6AC9C` | `#6E6355` |

Measured — dark: 15.23 / 8.34 / 10.92 / 10.41 / 7.37. Light: 15.31 / 5.26 / 6.52 / 7.16 / 5.53.
**Character:** manuscript paper, low chroma, high calm. **Benefits:** Home, Library rows, Settings.

### 5.3 Midnight Conservatoire — *midnight and deep blue*

A night-concert identity: near-black navy, silver-blue accent, warm brass as the single warm note.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#070C14` | `#F2F5FA` |
| surface | `#0F1622` | `#FFFFFF` |
| surfaceVariant | `#1A2433` | `#E2E9F2` |
| outline | `#5F7186` | `#6B7F94` |
| primary | `#9EC1E8` | `#2E5479` |
| onPrimary | `#071019` | `#FFFFFF` |
| secondary | `#6E93BC` | `#3F6388` |
| accent | `#C9A05C` | `#8A5A2A` |
| text | `#E6EEF8` | `#131A22` |
| muted | `#A8B8C9` | `#5A6875` |

Measured — dark: 16.75 / 9.67 / 10.49 / 10.25 / 8.09. Light: 16.03 / 5.23 / 7.22 / 7.89 / 5.37.
**Character:** deliberate, quiet, formal. **Benefits:** Studio, Activity heatmap, Wrapped.

### 5.4 Forest Practice — *forest and muted green (Olive done properly)*

The fix for Olive: green surfaces and green-grey neutrals, so the theme is a *room*, not a button.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#0A100C` | `#F1F4EC` |
| surface | `#111814` | `#FFFFFF` |
| surfaceVariant | `#1B241D` | `#E3E9DA` |
| outline | `#6E7F6F` | `#71805F` |
| primary | `#A9C08F` | `#3F5731` |
| onPrimary | `#0E160F` | `#FFFFFF` |
| secondary | `#7F9A6C` | `#556E44` |
| accent | `#C9A85F` | `#7E5416` |
| text | `#E8EFE4` | `#1C2318` |
| muted | `#AAB9A4` | `#5F6B57` |

Measured — dark: 16.39 / 9.32 / 9.73 / 9.32 / 8.47. Light: 14.50 / 5.07 / 7.21 / 8.02 / 5.97.
**Character:** botanical, unhurried. **Benefits:** Library, Activity, Home in evening.

### 5.5 Burgundy Salon — *burgundy and dark wine*

A recital-salon identity: wine surfaces, dusty rose primary, brass accent as a controlled warm note.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#120B0D` | `#F8F0F0` |
| surface | `#1A1114` | `#FFFFFF` |
| surfaceVariant | `#261A1F` | `#EEDDDF` |
| outline | `#7E6469` | `#86666C` |
| primary | `#D9A6AE` | `#6E2C3A` |
| onPrimary | `#1D0E12` | `#FFFFFF` |
| secondary | `#B07B85` | `#8A4250` |
| accent | `#C9A05C` | `#7E5416` |
| text | `#F3E7E8` | `#23161A` |
| muted | `#C0A9AD` | `#6F5A5E` |

Measured — dark: 16.13 / 8.82 / 9.28 / 8.91 / 8.03. Light: 15.58 / 5.67 / 8.98 / 10.07 / 5.91.
**Character:** velvet and candlelight. **Benefits:** Badges, Profile, Practice review.

### 5.6 Graphite Studio — *contemporary graphite*

The non-warm direction: true neutral greys, monochrome primary, one cool accent. Contemporary and
instrument-like; closest to a "modern DAW".

| Role | Dark | Light |
| --- | --- | --- |
| background | `#0C0C0D` | `#F4F4F5` |
| surface | `#151516` | `#FFFFFF` |
| surfaceVariant | `#222224` | `#E7E7EA` |
| outline | `#6F7175` | `#7A7C81` |
| primary | `#E6E7EA` | `#2B2D31` |
| onPrimary | `#101011` | `#FFFFFF` |
| secondary | `#A9ACB2` | `#4A4D52` |
| accent | `#9BB0C4` | `#3D5A73` |
| text | `#F2F3F5` | `#16171A` |
| muted | `#A5A7AC` | `#5F6266` |

Measured — dark: 17.61 / 8.12 / 15.81 / 15.38 / 8.75. Light: 16.31 / 5.58 / 12.55 / 13.79 / 6.57.
**Character:** precision, no nostalgia. **Benefits:** Studio, Library, Settings — the "work" surfaces.

### 5.7 Manuscript — *vintage sheet music*

Aged cream paper, iron-gall ink, faded red rubrication. The most historic direction and the best
counterpart to the licensed manuscript artwork already bundled for Bach.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#14100A` | `#F6EEDA` |
| surface | `#1C170F` | `#FCF7EC` |
| surfaceVariant | `#2A2318` | `#EBDFC4` |
| outline | `#8A7B5F` | `#8E7C5A` |
| primary | `#E3CBA3` | `#6B4A22` |
| onPrimary | `#1B1409` | `#FCF7EC` |
| secondary | `#C0A176` | `#7E5A2C` |
| accent | `#C97C60` | `#96412C` |
| text | `#F1E7D4` | `#241B0F` |
| muted | `#BBAE93` | `#6B5B45` |

Measured — dark: 15.45 / 8.65 / 12.03 / 11.59 / 5.90. Light: 14.66 / 5.66 / 6.91 / 7.48 / 5.88.
**Character:** archival, scholarly, warm. **Benefits:** Work/Collection detail, Badge detail.

### 5.8 Porcelain — *refined monochrome*

Cool white/graphite monochrome: no warm tint, near-black primary in light, near-white in dark, and
a pale blue-grey accent. The most restrained direction.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#0E1012` | `#F7F8F8` |
| surface | `#161A1D` | `#FFFFFF` |
| surfaceVariant | `#23282C` | `#E9EBEC` |
| outline | `#6E767C` | `#7C8286` |
| primary | `#DCE3E8` | `#2A3237` |
| onPrimary | `#10151A` | `#FFFFFF` |
| secondary | `#A6B2BA` | `#4C5A62` |
| accent | `#B7C4CE` | `#5B6E7A` |
| text | `#F1F4F6` | `#14181B` |
| muted | `#A3ADB4` | `#5D656A` |

Measured — dark: 17.26 / 8.35 / 14.70 / 14.15 / 10.71. Light: 16.78 / 5.58 / 12.26 / 13.04 / 4.99.
**Character:** gallery wall, cool restraint. **Benefits:** Library, Catalogue, Settings.

### 5.9 Brass and Velvet — *deep warm dark with aubergine*

A "concert hall after hours" theme: aubergine surfaces, brass primary, mauve accent. Strongly
opinionated; the natural **LEGENDARY** theme.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#100C10` | `#F6F1F4` |
| surface | `#191219` | `#FFFFFF` |
| surfaceVariant | `#251A23` | `#EBDFE6` |
| outline | `#7C6474` | `#836879` |
| primary | `#D6B072` | `#5E3B52` |
| onPrimary | `#1A1208` | `#FFFFFF` |
| secondary | `#B08A5A` | `#7A4E68` |
| accent | `#A67C9C` | `#7E5416` |
| text | `#F0E6EC` | `#211824` |
| muted | `#B9A7B0` | `#6B5A64` |

Measured — dark: 15.93 / 8.52 / 9.53 / 9.09 / 5.53. Light: 15.41 / 5.75 / 8.46 / 9.45 / 5.94.
**Character:** nocturnal glamour. **Benefits:** Badges, Profile, reward surfaces.

### 5.10 Winter Morning — *cool, light-first*

The only direction designed **light-first**: pale blue-grey paper, slate-blue primary, sand accent,
with a dark variant that keeps the cool cast.

| Role | Dark | Light |
| --- | --- | --- |
| background | `#0A0F13` | `#F2F7FA` |
| surface | `#121A20` | `#FFFFFF` |
| surfaceVariant | `#1D262D` | `#E1EBF1` |
| outline | `#6A7A86` | `#6E808C` |
| primary | `#A8C8DD` | `#35566B` |
| onPrimary | `#0A1218` | `#FFFFFF` |
| secondary | `#7FA3BB` | `#4A6E85` |
| accent | `#C6B08A` | `#8A6A3A` |
| text | `#E7F0F5` | `#111A20` |
| muted | `#A7B6C0` | `#586871` |

Measured — dark: 16.67 / 9.26 / 10.98 / 10.76 / 9.15. Light: 16.32 / 5.36 / 7.22 / 7.79 / 4.63.
**Character:** morning practice, cool daylight. **Benefits:** Home, Activity, Library.

### 5.11 Which existing themes to retain, redesign or retire

| Current | Verdict | Reason |
| --- | --- | --- |
| **Gold** | **Retain as default, redesign its surfaces** | It *is* Gould's identity (brass + ivory). Keep the accent values; give it the widened surface ramp (§5.1). |
| **Olive** | **Redesign as Forest Practice** | Green button on warm ivory is the recorded consistency defect. Move it to green neutrals (§5.4). Ownership and 30-day threshold unchanged. |
| **Rose** | **Redesign as Burgundy Salon** | Rose is the least differentiated from Gold (both warm, both mid-chroma). Wine surfaces give it a distinct identity (§5.5). Ownership and 50-day threshold unchanged. |
| **Slate** | **Retain, promote to Midnight Conservatoire** | Slate is already the most distinct theme; deepen it to navy and it becomes the strongest second identity (§5.3). |
| **Paper and Ink / Graphite / Manuscript / Porcelain / Brass and Velvet / Winter Morning** | **New content**, added in that order | Ordered by distance from the existing identity vs. cost of shipping. |

Nothing needs to be *retired*: all four accents have value once surfaces are theme-owned. What
should be retired is the concept of a theme as "one accent colour".

---

## 6. Cosmetics system evaluation

### 6.1 What exists (verified)

* `ActivityCosmetics.all` — **16 items**, permanent string IDs (`avatar_ivory_note`, `frame_celestial`,
  `background_midnight`, `heatmap_sapphire`, `graph_celestial`, …), each with EN+CS name, category,
  rarity, a (dead) `requirement` string and one packed `color: Long`.
* Categories: `AVATAR`, `FRAME`, `BACKGROUND`, `HEATMAP`, `GRAPH`.
* Rarities: `COMMON(60)`, `RARE(25)`, `EPIC(12)`, `LEGENDARY(3)` — weights for deterministic
  weighted selection, seeded by week key, so every platform picks the same item for the same week.
* Unlock: **one rule for all 16** — the week's configured goal is met (`ActivityRewards.goalReached`
  → sessions **and** enabled minutes). Claim → `cosmetic_ownership` row; when all 16 are owned the
  grant records `COLLECTION_COMPLETE`.
* Equip: one item per category, `cosmetic_loadout` keyed by category name, validated on restore
  (category must match the cosmetic's own category).
* Rendering: Profile applies AVATAR (glyph only), FRAME (border colour), BACKGROUND (translucent
  circle behind the avatar). Activity applies HEATMAP (year-heatmap accent) and GRAPH (goal progress
  bar colour).

### 6.2 Category-by-category judgement

| Category | Does it fit Gould? | Verdict | Reasoning |
| --- | --- | --- | --- |
| **Profile background** | Yes | **Keep, deepen** | A practice app's profile is a recital card. A background field is the cheapest identity win and does not touch practice. Today it is a 28 %-alpha circle behind a 104 dp avatar — barely visible; it should be a real field behind the identity block. |
| **Avatar style** | Yes | **Keep, but re-scope** | Currently reduces to a single ♫ glyph in one of two characters (`𝄞` for the "golden" id). That is a placeholder, not art. Either ship drawn avatar marks (medal-style vector art already exists as precedent) or fold this category into "nameplate". |
| **Profile frame** | Yes | **Keep** | Works mechanically (border stroke) and reads as a frame. Needs thickness/inset tokens so legendary frames can differ in form, not only hue. |
| **Nameplate** | **Missing** | **Introduce** | The profile has a name, a bio and three icon actions but no typographic treatment point. A nameplate (rule + small ornament + optional serif/sans variant) is the most "piano-recital" cosmetic available and costs no new category plumbing (it is a `FRAME`-like slot). |
| **Achievement presentation** | Partly | **Introduce (bounded)** | Badges exist and medals are already parameterised by rarity. Allowing *medal treatment* (rim finish, engraving style) as a cosmetic is natural, but must never change a badge's rarity, artwork meaning or unlock. Recommend one narrow slot: **medal rim** (3 options), applied only to owned badges. |
| **Collection showcase** | Yes | **Retain/strengthen** | Showcase already exists (5 badges, reorderable). A "showcase style" cosmetic (framed rail vs. shelf) is low-risk. Do **not** add per-badge visual effects. |
| **Heatmap cosmetic** | **No** | **Retire the slot** | This recolours a data visualisation whose colour already encodes intensity, and it competes with `JournalSemantics.success/streak/miss`. Cosmetics must not encode data. Convert existing heatmap items into *palette accent* items used only where no data meaning exists (or keep them equipped but as "heat intensity ramp tint" with the semantic miss/day-off colours pinned — see §9.4). |
| **Graph cosmetic** | **No** | **Retire the slot** | Same problem: `ActivityScreen` replaces goal-progress colour with `graphAccent`, so a cosmetic can make an unmet goal look differently-coloured from every other progress bar. Fold into the theme, not a cosmetic. |
| **Home decoration** | Conditionally | **Introduce (1 slot, low amplitude)** | One optional ornament slot on the Home lead card (staff motif style, corner flourish, none). Bounded, offline, no animation. |
| **Animated effects / particles** | **No** | **Reject** | Violates reduced-motion policy, costs battery in a practice app, and adds nothing to a practice loop. |
| **Functional cosmetics** | **No** | **Reject** | Explicitly excluded by the product brief and by data-integrity policy. |
| **Consumables / currency / loot boxes** | **No** | **Reject** | Gould has no backend and no monetisation; a currency would need balancing rules and would cheapen a practice tool. |

### 6.3 Rarity today, and what it should mean

Today `LEGENDARY` = "3 % of the draw". There is no player-facing *reason* a Celestial frame is
legendary. Recommended semantics, without touching any existing ID or unlock:

| Rarity | Should mean | Example sources |
| --- | --- | --- |
| `COMMON` | First weeks; early practice | weekly goal, first session, 3 sessions |
| `RARE` | A specific habit formed | 7-day streak, 10 pieces, 10 recordings, 3 composers |
| `EPIC` | Sustained effort | 30-day streak, 100 hours, 100 sessions, work complete |
| `LEGENDARY` | A named milestone in the app's history | Founding Pianist, Chopin Master, The Maestro, collection completion |

Because rarity is only a draw weight today, this change is **additive**: existing items keep their
rarity and their weekly source; new items get a `source` field (§9.4).

### 6.4 Non-negotiable constraints for any cosmetics change

1. **No functional advantage, ever.** No faster practice, no extra statistics, no unlock shortcuts.
2. **No change to existing unlock behaviour or achievement IDs.** The 16 existing cosmetics keep
   their weekly-goal source and their IDs; `cosmetic_ownership`/`cosmetic_loadout` rows and the
   backup export must round-trip unchanged.
3. **Cosmetics never override meaning.** Success/streak/miss and learning-state colours stay
   semantic.
4. **Reduced motion is absolute.** Cosmetic previews may not autoplay animation loops.
5. **Localisation is required.** EN + CS at introduction, not later.

---

## 7. Recommended cosmetics information architecture

### 7.1 The problem with today's navigation

The Collection is reachable from **two** places (`ProfileScreen` header icon `CollectionsBookmark`,
and `ActivityScreen` → `customize`), it appears as a peer of Settings and Badges in the Profile
header, and it mixes *inventory*, *equipping* and *explanation* in one scroll. Theme selection is
somewhere else entirely (Settings → Appearance & Customize).

### 7.2 Recommendation

```
Profile
├── [avatar/name block]  ← cosmetics render here; tapping the frame opens Appearance → Cosmetics
├── Badge showcase       (existing, 5 slots)
├── Statistics           (respect the two chosen metrics)
└── Appearance ▸         ← single entry point for everything visual-identity
     ├── Theme            (gallery: 10 cards, locked ones show progress + preview)
     ├── Typography       (Editorial / System; later: reading scale)
     ├── Layout           (card style, density, section order) ← only if T4 is implemented
     └── Cosmetics ▸      (the Collection)
          ├── Profile    (background, avatar, frame, nameplate)
          ├── Achievements (medal rim, showcase style)
          └── Interface  (Home ornament)
```

Rules behind this structure:

* **One entrance.** All visual identity lives under one row on Profile. The Activity reward card
  keeps its `Claim` button (a reward must be claimable where it is announced) but the "open
  collection" action moves to, at most, a link after claiming — not a second `CollectionsBookmark`
  icon in the Activity header.
* **Settings keeps behaviour, Profile keeps identity.** Theme/typography/density currently live in
  Settings → Appearance; that is behaviourally fine, and moving them is a P2 decision. What must not
  continue is *two* copies of the same entry point. Recommended: Settings → "Appearance" is a
  **shortcut page** that links to the same Appearance destination (one implementation, one route),
  rather than a second implementation inside Settings.
* **No new bottom tab.** Five tabs is correct; a sixth would dilute Home/Studio, which are the
  reason the app exists.
* **Badges stay their own destination.** Achievements are a record, cosmetics are a wardrobe;
  merging them into one "Rewards" screen would make both harder to scan. The *link* between them is
  the medal-rim slot, surfaced on the badge detail page as "applies to all owned medals".
* **Theme lives inside Appearance, not Cosmetics.** A theme is what the whole app looks like; a
  cosmetic is what the user looks like. Mixing them makes the collection feel like a settings
  screen.

### 7.3 What each surface owns

| Surface | Owns | Must not contain |
| --- | --- | --- |
| Appearance | theme gallery, light/dark, typography, layout | unlocked item lists |
| Cosmetics | inventory, equipping, previewing, collection progress | theme ownership, app-wide colours |
| Badges | achievement records, requirements, progress | equipping anything except medal rim |
| Activity | weekly goal, reward announcement, claim | inventory browsing |
| Profile | how the user presents themselves | settings toggles |

---

## 8. Achievement and cosmetic integration

### 8.1 Principles

* **Additive only.** No `AchievementDefinition` ID, target, metric or requirement changes. No
  existing cosmetic's source changes. `AchievementEvent`/`BadgeUnlock` history is untouched.
* **One reward per achievement, granted once.** Eligibility is evaluated by the existing achievement
  engine; the reward row uses the same idempotent "grant once" shape that already exists in
  `activity_reward_grants`.
* **No grind.** No reward requires more than an achievement already requires, and no cosmetic
  requires repeating an achievement.
* **Never a functional reward.** Cosmetics only.
* **Collection completion is itself honoured** — `COLLECTION_COMPLETE` already exists as a grant
  result and should remain the terminal state.

### 8.2 Proposed mapping (new cosmetic IDs only)

Existing 16 keep their weekly source. Suggested new items, named to Gould's vocabulary:

| Achievement ID | Badge | New cosmetic id | Category | Rarity |
| --- | --- | --- | --- | --- |
| `first_notes` | First Notes | `nameplate_first_page` | NAMEPLATE | COMMON |
| `dedicated_musician` | Dedicated Musician (10 sessions) | `frame_quiet_line_ii` | FRAME | COMMON |
| `week_streak` | Week Streak (7 days) | `background_linen_ii` | BACKGROUND | RARE |
| `month_streak` | Month Streak (30 days) | `background_nocturne_field` | BACKGROUND | EPIC |
| `century_club` | Century Club (100 h) | `avatar_hundred_hours` | AVATAR | EPIC |
| `hundred_sessions` | One Hundred Sessions | `nameplate_hundred` | NAMEPLATE | EPIC |
| `first_piece` / `growing_collection` | 1 / 10 pieces | `frame_first_shelf`, `frame_archive` | FRAME | COMMON / RARE |
| `dedicated_collector` / `grand_repertoire` | 25 / 50 pieces | `background_library`, `background_grand_shelf` | BACKGROUND | RARE / EPIC |
| `the_maestro` | 100 Performance ready | `rim_laurel` (medal rim) | MEDAL_RIM | LEGENDARY |
| `repertoire_trio` | 3 composers | `nameplate_trio` | NAMEPLATE | COMMON |
| `repertoire_gardener` | 5 revisited works | `home_ornament_vine` | HOME_ORNAMENT | RARE |
| `rest_well` | 3 Day Off days | `home_ornament_rest` | HOME_ORNAMENT | RARE |
| `gentle_return` | Return after a break | `nameplate_return` | NAMEPLATE | RARE |
| `bach_path` / `chopin_path` | 5 practised works each | `frame_bach_manuscript`, `frame_chopin_manuscript` | FRAME | RARE |
| `bach_explorer` / `chopin_enthusiast` | 5 in repertoire | `background_manuscript` | BACKGROUND | RARE |
| `work_complete` / `work_cycle` | curated work complete/cycled | `rim_engraved` | MEDAL_RIM | RARE |
| `versatile_pianist`, `musical_journal`, `critical_listener`, `first_take`, `recording_artist` | craft behaviours | `avatar_pen`, `avatar_ear`, `avatar_microphone`, `avatar_take` | AVATAR | COMMON/RARE |
| `founding_pianist` | Founding Pianist | `frame_founding` | FRAME | LEGENDARY |
| `curious_pianist` | The Curious Pianist | `home_ornament_harpsichord` | HOME_ORNAMENT | RARE |

That maps 30 of the 33 achievements to a reward while leaving three (`piano_virtuoso`,
`chopin_master`, `baroque_lover`, plus the streak/theme overlaps) free for later additions. The
whole mapping is data; no achievement logic changes.

### 8.3 Reward grammar (consistency requirement)

Today cosmetics get a card + claim dialog and themes get nothing. One grammar for every reward:

1. **Announce** in the surface where the work happened (Activity for weeks, Badges for
   achievements, Profile/Home for themes).
2. **Preview** what was earned, at real size, in the item's category context.
3. **Claim** (single tap, idempotent, survives process death — the existing grant/acknowledge pattern
   already does this).
4. **Equip** or *defer*, never auto-equip. Auto-equipping would silently change the user's appearance.
5. **Announce unlocks only when idle** — never during practice or capture (the badge popup already
   defers on `captureActive`; extend that rule to cosmetic/theme toasts).

---

## 9. Proposed target architecture

### 9.1 Theme definitions as data (fixes T1, T6, and the 7-edit problem)

Replace string-keyed accent maps with one typed registry:

```
ThemeDefinition(
  id: String,                       // permanent storage id: "gold", "forest", ...
  accentFamily: AccentPalette,      // primary/onPrimary/container/onContainer
  surfaces: SurfaceRamp,            // background, surface, surfaceVariant, outline, ramp levels
  typographyCharacter: TypeCharacter,// Editorial | System | (later) Reading
  shapeProfile: ShapeProfile,       // radius, border width, elevation policy
  unlock: UnlockRule                // Always | DayStreak(n) | Achievement(id) | Free
)
```

* `SurfaceRamp` is the missing half: the theme must be able to say "my background is green-black"
  without editing a screen. `journalColors()` keeps its current job — copy the family onto
  `primary`/`secondary`/`tertiary` and containers — and *additionally* copies the ramp onto
  `background`, `surface`, `surfaceVariant`, `surfaceContainer*`, `outline(Variant)`.
* `UnlockRule` replaces `ActivityTheme`'s parallel enum. `ActivityTheme` must stay in the KMP module
  for iOS, so the recommendation is: keep `ActivityTheme` as the **one shared rule source** and have
  the Android registry *derive* its unlock rules from it, instead of duplicating thresholds. That
  removes edits #4 and #3 by construction.
* Names come from `R.string.theme_name_<id>` resolved through a generated list; `L.fixed` is not the
  right home for dynamic theme names (it is a fixed-label escape hatch, already ~200 entries).
* **Guardrail:** every `ThemeDefinition` id in the registry must be reachable from
  `AppearanceRules.accents`; add a JVM test that fails when the two sets differ (there are already
  `ThemeUnlockPersistenceTest`/`ThemeUnlockBackupTest` patterns to extend).

### 9.2 Close the surface/meaning gap (fixes T5, T11)

Promote the missing semantic roles into `JournalSemantics` so no screen picks colours by hand:

```
JournalSemantics += (
  learningPlanned, learningLearning, learningPolishing, learningReady,  // replaces 3 literals
  medalRim,                                                             // lets medals stay "physical" or be themed
  scrimStrong, scrimSoft, onScrim,                                      // replaces ComposerFavorites literals
  accentCool                                                            // second accent for contrast pairs
)
```

Then:
* `ComposerCatalogueScreens.movementStateColor` → `LocalJournalSemantics.current.learning*`.
* `ComposerFavorites` white/black → `onScrim`/`scrimStrong`.
* `MedalArtwork` keeps its metal literals **deliberately** (see below) but reads one
  `medalRim` pair so a "framed medal" cosmetic can exist without a fourth palette.

**Decision required (owner):** are medals *physical objects* (fixed metals, theme-independent — a
trophy is a trophy) or *themed artefacts* (rim tints with the accent)? Both are defensible. Fixed is
more honest and cheaper; themed looks more coherent on Rose/Slate. The report recommends **fixed
metals with a themed rim only**, which gives cosmetics a legitimate slot without losing the
"engraved object" identity.

### 9.3 Semantic names, not raw indices

Keep the current role names (`success`, `streak`, `miss`, `action`). Add exactly two:
`accentCool` (secondary emphasis, currently missing — every theme is forced into a monochrome accent
for both emphasis levels) and `learning*`. Do **not** introduce a large token DSL; the existing
`data class` + `CompositionLocal` pattern is sufficient and testable on the JVM.

### 9.4 Cosmetic definitions, sources and slots

```
enum class CosmeticSlot { AVATAR, FRAME, BACKGROUND, NAMEPLATE, MEDAL_RIM, HOME_ORNAMENT, HEAT_RAMP, GRAPH_RAMP }
enum class CosmeticSource { WEEKLY_GOAL, ACHIEVEMENT, STREAK, DEFAULT }

CosmeticDefinition(
  id: String, nameEn/nameCs, slot, rarity, source: CosmeticSource, sourceRef: String?,
  palette: CosmeticPalette,      // replaces the single packed Long
  rendering: CosmeticRendering   // glyph | rule | field | rim | ornament
)
```

Migration path that never rewrites data:

1. **Keep** `AVATAR`, `FRAME`, `BACKGROUND` ids and their weekly source exactly as-is.
2. **Add** slots and sources. `cosmetic_ownership` gains **only** an additive column
   `source TEXT NOT NULL DEFAULT 'WEEKLY_GOAL'` (migration 16→17, additive `ALTER TABLE`), so old
   rows are unambiguously weekly-earned and never re-evaluated.
3. **`HEATMAP`/`GRAPH`** become `HEAT_RAMP`/`GRAPH_RAMP` in the *new* registry while their persisted
   ids and category strings stay valid for restore validation. Their effect is restricted to
   non-semantic ramps (intensity fills only), with `miss`/day-off/success pinned to semantics. The
   existing restore validation (`category in {...}`) must be widened in one place — this is the only
   place a compat test is mandatory.
4. `CosmeticLoadout` is already one-row-per-category; new slots reuse it unchanged.

### 9.5 Rendering from slots, not ids

Screens must stop asking "which cosmetic id is equipped in FRAME". Introduce one provider:

```
@Composable fun rememberCosmeticAppearance(): CosmeticAppearance
// fields: avatarMark, frameStroke, backgroundField, nameplate, medalRim, heatRamp, homeOrnament
```

Profile/Heatmap/Home read `CosmeticAppearance`, never `ActivityCosmetics.byId[...]`. This is what
makes a new cosmetic category a *data* change instead of edits in four screens.

### 9.6 Persistence and backup compatibility (highest-risk area)

| Requirement | Approach |
| --- | --- |
| Never lose appearance on restore | Keep the existing union rule for `unlockedThemes`; extend the same union semantics to cosmetic ownership (already enforced by the restore validator). |
| No destructive migration | Only additive `ALTER TABLE ... DEFAULT`; no table recreation, no column drops, no REINDEX of user tables. |
| Backup format stays readable | Keep existing keys; add optional keys that older readers ignore. `PortablePreferences` already tolerates unknown keys (`BackupJson.keys`). |
| Room catalogue vs. personal DB separation | All new state goes to `opus.db` tables; bundled catalogue assets remain read-only. No new database, no new backend. |
| Theme/appearance store split (T3) | Recommended end state: one `Appearance` object owns accent/theme/typography/cards/density/order, written to both stores during a transition (Room column for backup, prefs for fast reads), then simplified in a later version. **Do not** perform this migration as part of a visual redesign. |

### 9.7 Localisation

* Every new theme, cosmetic and slot needs EN **and** CS at introduction (both files currently have
  parity: 1 234 EN strings / 1 233 CS with only `google_web_client_id` intentionally EN-only, and
  13/13 plurals — a good baseline to protect).
* Cosmetic names live in `ActivityCosmetics` as `nameEn`/`nameCs` today; keep that shape (testable,
  no resource plumbing) but move it into the definition registry.
* Never machine-translate user text or catalogue work titles (existing policy, unchanged).

### 9.8 Future additions without touching every screen

The test for the architecture is concrete: *adding theme #11 or cosmetic #40 should require zero
edits to any screen file.* With §9.1 + §9.4 + §9.5 that is true, because:

1. Screens read `MaterialTheme.colorScheme`, `JournalSemantics`, `LocalAppearance` and
   `CosmeticAppearance`.
2. Themes and cosmetics are registry entries.
3. Ownership/equip state is resolved once, in a provider.

The one unavoidable screen change is anywhere that hardcodes a colour or a radius — which is exactly
what §9.2/T14 remove.

---

## 10. Full application audit findings

### 10.1 UI consistency

* **Positive:** one button triple (`JournalPrimaryButton`/`Secondary`/`Text`), one card family
  (`JournalHeroCard`/`JournalCard`/`JournalSubtleCard`), one navigation bar, one header
  (`EditorialHeader`), one back button, one typography scale. This is rare discipline.
* **Inconsistent:** 25 inline corner radii; several screens use literal paddings (12/14/18/20 dp)
  where `JournalSpace` exists; three different "panel" names for the same visual object
  (`Panel` → `JournalCard`, `CatalogFeedback`, `EditorialMetadata`); Activity's progress bars are
  `LinearProgressIndicator` with per-call colours while Home's use a different track colour rule.
* **Worst offender:** `ActivityScreen.kt` — 764 lines, 8 dialogs, a bespoke heatmap, a bespoke
  legend, and two cosmetic colour overrides in one file.

### 10.2 Navigation and usability

* Five tabs, one level of secondary routes, no deep-link handlers beyond widget `practice` extras.
* Duplicate entry points: cosmetics (Profile icon + Activity), sort (Library header + Settings),
  Settings ("Appearance & Customize" page vs. the Appearance preference concept).
* `selectedTab()` still maps retired route ids (`"DISCOVER"`, `"catalog…"`) for persisted back
  stacks — correct defensive behaviour, but it documents that routes have churned.
* One unreachable destination (`WRAPPED`) and one unreachable layout mode (`DiscoverScreen(embedded=false)`).
* Back behaviour is explicitly tested (`BackHandler` in Settings page stack, guided tour, dialogs);
  `ProfileEditor`'s nested dialogs are the weakest link (T9).

### 10.3 Accessibility

* **Strong:** content descriptions on canvases/medals, `Role.Tab` + `selectableGroup` navigation,
  live region on the tour, `clearAndSetSemantics` on shell labels, 48 dp minimums in the shared
  buttons, font-scale-aware stacking (`BoxWithConstraints` + `fontScale > 1.15…1.8` in several
  places), badge grid measures real text height instead of truncating, `LocalDensity.fontScale`
  honoured in Home's quote.
* **Weak:**
  * Coverage: 43 `contentDescription` occurrences across 48 files for a UI with far more
    interactive elements; several `IconButton`s rely on the icon's `contentDescription` argument
    (fine) but a few decorative `Text("♫")`/`Text("♫")` glyphs are semantic content.
  * Cosmetics collection: locked cards are `Modifier` (not clickable) but carry no explanation of
    how to unlock *that specific item* (all 16 say the same sentence).
  * `MedalArtwork` uses `Typeface.create("serif")` and `drawText` in a `Canvas` for inscriptions —
    not scalable with the user's font scale and not selectable, though the composable's
    `contentDescription` compensates.
  * Colour-only encoding in the stage bar (four segments) and the heatmap legend; both have
    descriptions, but only at the container level.
  * Status/navigation bar appearance is set from background luminance — correct — but the
    `styles.xml` values (`windowLightStatusBar=false`, `colorAccent #D8BC83`) contradict the Compose
    layer until the `SideEffect` runs.

### 10.4 Localisation

Current source state (measured): EN 1 234 strings + 13 plurals; CS 1 233 + 13; the only missing key
is `google_web_client_id` (intentionally EN-only). 20 non-trivial values are identical in both
languages — all legitimate (proper names, pure format strings like `%1$s · %2$s`, `Studio`, `min`).
CS plurals are complete with correct `few`/`many` forms.

**Owner screenshot evidence (2026‑11‑27, pre‑0.18) showed gaps that the current source has already
closed** — I verified each one, and none should be reported as a current defect:
`activity_current_streak` now has `Týdenní série`; `profile_week_line`/`profile_last_week_line` are
localised; `profile_active_days` and `sessions_count` have full CS plural sets.

Remaining real localisation issues:

| ID | Issue | Sev |
| --- | --- | --- |
| L1 | `settings` group keys are raw English (`"Data & Storage"`) passed through `L.fixed` — a new key silently renders English in Czech | P3 |
| L2 | `profile_active_days` "many" form is `%1$d aktivního dne`; Czech "many" applies to fractional numbers, where `aktivních dnů` is expected. Low impact (integers never select "many"), but it is a wrong string | P3 |
| L3 | `SourceState`/provider/licence labels use `L.s` correctly, but `providerLabel`/`licenseLabel` mix localised and raw values (`"Open Opus"`, unknown licences) | P3 |

### 10.5 Performance and recomposition

* **Good:** image decoding off the main thread with bounded `LruCache` (24 artwork, 48 portraits) and
  `inSampleSize`; `produceState` per image slot; heatmap and badge-grid measurements hoisted with
  `remember`; `collectAsStateWithLifecycle` throughout; weekly/daily snapshot re-validation on resume
  and date change instead of polling-heavy work; `derivedStateOf` for the Home hero.
* **Concerns:**
  * `BalancedHome` runs `produceState { while(true) { value = LocalDate.now(); delay(30_000) } }`
    inside `repeatOnLifecycle(STARTED)` — fine in state, but it recomposes the Home column every
    30 s even when the date did not change (the value is a `LocalDate`, so equality stops further
    work; acceptable but worth noting).
  * `BundledCompositionArtwork.bitmap()` computes SHA-256 over the whole file on every cache miss
    (76 files × ~100 KB) — acceptable, but it means the first scroll of a new list pays hashing cost
    per row.
  * Several screens collect multiple flows that emit together (`library`, `catalogData`, `badges`,
    `local`, `pendingNotices`) at the `OpusApp` level, so any one emission recomposes the whole shell.
    This is the main "why does scrolling sometimes stutter" candidate and needs a device profile,
    not source reading.
  * `LinearProgressIndicator(progress = { … })` is used correctly (lambda overload).

### 10.6 Animations

Fifteen animation call sites in total. `NavHost` fade (220 ms in / 150 ms out) is disabled when the
system animator scale is 0 (`motionScale` from `Settings.Global.ANIMATOR_DURATION_SCALE`, observed
via `ContentObserver`) — this is a genuinely careful implementation of reduced motion, and the
policy should be stated once and reused by any new cosmetic. No infinite animations, no particles.

### 10.7 Resources and assets (measured)

| Item | Size | Note |
| --- | --- | --- |
| `assets/catalogue/musicbrainz-core-20261205/catalogue.dbz` | **29.4 MB** | stored uncompressed (`noCompress += "dbz"`), so it is 29 MB in the APK |
| `assets/catalogue/portraits/` | 6.1 MB | 98 WebP portraits, 100–343 KB each |
| `assets/catalogue/artwork/` | 3.9 MB | 76 WebP works, 572×658 typical |
| `assets/bach`, `assets/chopin` | 460 KB | curated JSON + artwork |
| `res/font/cormorant_garamond.ttf` | 1.20 MB | variable font |
| `res/font/inter.ttf` | 877 KB | variable font |
| `res/drawable-nodpi/quote_nature.png` | **2.19 MB** | 1672×940 RGB PNG, decoded at `inSampleSize=2`; a **decorative** card background |
| Launcher | 4 PNG densities + adaptive XML | fine |
| Debug APK | **121 895 275 bytes**, 736 entries | `classes.dex` alone 42.2 MB (unminified), `classes13.dex` 16 MB, 14 dex files |
| Release policy | R8 + resource shrinking | 0.18 release APK was 54 023 327 bytes |

**Findings:** the quote PNG is the single worst asset-to-value ratio in the app (2.19 MB for a
background that is hidden in "Open" card mode and in high-contrast mode, and drawn at half size).
Converting it to WebP at 2× the required display size should cost roughly 150–300 KB. The `dbz`
asset and the unminified debug APK explain the 122 MB debug number; neither is a visual defect, but
both limit how much new artwork a visual programme can afford to add.

### 10.8 Dead, duplicated and deprecated code (verified in source)

| Item | Evidence |
| --- | --- |
| `Routes.WRAPPED` + `ComingSoon` screen | No navigation call reaches `Routes.WRAPPED`; `Destination.WRAPPED` is not in the bottom-bar list |
| `DiscoverScreen(embedded = false)` layout | Only caller passes `embedded = true` |
| `BachWorkScreen` | One-line alias of `CatalogueWorkScreen`, no call site |
| `JournalCard` `style == "Subtle"` shadow branch | Only `Soft`/`Outline`/`Open` can be stored or normalised |
| `ActivityCosmetic.requirement` | Never rendered; text ("weekly minutes goal") does not match the real rule (sessions **and** minutes) |
| `AppearancePreview(theme, typography)` parameters | Never called with a candidate theme; only as `AppearancePreview()` |
| `homeSections`, `hiddenHome`, `metrics`, `profileSections`, `hiddenProfile` | Read/normalised/backed up; consumed by no screen |
| `L.fixed` entries for "Home layout", "Profile layout", "First statistic", "Second statistic" | No call site |
| `settings.statistics` beyond two entries | `ProfileScreen` uses `.take(2)`; the other three configured metrics are unreachable |
| `drawable-night-nodpi/ic_goldberg_classic_foreground.png` | Byte-identical duplicate of the day variant (verified same size 7 582 B) |
| `app/schemas/…OpusDatabase/` | Exports exist only for versions **7, 8, 9** while the DB is at **16** |

### 10.9 Visual problems that require device rendering (not claimed as verified)

These cannot be established from source and are listed so nobody mistakes this report for a visual
sign-off:

1. Whether the four current accents read as four distinct themes on a real display.
2. Optical centring of glyphs inside medals at 84–224 dp and at 1.3–2.0 font scale.
3. Whether `JournalHeroCard`'s 35 %-alpha accent border is visible on OLED at low brightness.
4. Cold-start/splash transition flash (predicted from the mismatched window backgrounds in T8).
5. Haze/contrast of white type over portrait scrims in light mode.
6. Slider and switch legibility on warm surfaces (screenshot suggests the slider track is
   under-specified; needs confirmation on the current build).
7. Heatmap cell 48 dp legibility and scroll affordance at 320 dp width.
8. The three-button Studio control stack at large font scale.
9. RTL behaviour (`supportsRtl = true` but no RTL-specific testing evidence found).
10. Widget rendering across launchers and at large system font.

---

## 11. Risks and compatibility considerations

### 11.1 Data and schema

* Room is at **version 16** with additive-only migrations documented 10→11 … 15→16. Any cosmetics
  change must be additive (`ALTER TABLE … DEFAULT`), never a table rebuild of `sessions`,
  `pieces`, `cosmetic_ownership` or `cosmetic_loadout`.
* `OpusDatabase` export schemas are stale (only 7–9 are exported) — a schema change without
  regenerating the export means migration tests cannot be written against the current version.
  Recommend fixing this *before* the first new migration.
* Restore validation is strict and good: it rejects unknown cosmetic ids, unknown achievement ids
  and mismatched category/loadout pairs. Widening the category set for new slots therefore requires
  editing that one validator and adding a restore test — and an old app reading a new backup would
  reject it. **Compatibility rule:** new slots must be ignored by old builds, which means new item
  ids must never appear in a *loadout* row whose category string the old build does not know.

### 11.2 Appearance persistence

* `unlockedThemes` union-on-restore must never be removed. A redesign that replaces the accent set
  must map old ids to new definitions (Gold→Nocturne Ivory, Olive→Forest, Rose→Burgundy,
  Slate→Midnight), keeping the *stored ids* `Gold`/`Olive`/`Rose`/`Slate` valid forever, or theme
  ownership breaks silently.
* The pre-unlock grandfathering rule (`(setOf("Gold") + storedAccent)`) is load-bearing for old
  installs. Any new normalisation must preserve it.

### 11.3 Version, signing and release

* No `versionName`/`versionCode`, namespace/applicationId, signing config, keystore, backend or
  permission change is implied by this audit. Any release work stays behind the existing owner gates
  (explicit approval for `main` and for publication; trusted certificate
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`).
* Baseline note: the working tree is `versionCode 19` / `0.19.0-dev` while the latest **published**
  artefact is 0.18.0. `CHANGELOG.md`, `docs/releases/` and `docs/ai/GOULD-CURRENT-STATUS.md` have no
  0.19 entry yet. Any future release notes must decide the version story; this audit makes no claim
  about it.

### 11.4 Untouched working tree

The repository had uncommitted changes before this audit (achievement-expansion work):
`AppContainer.kt`, `Achievements.kt`, `AchievementStore.kt`, `ActivityData/History/Repository.kt`,
`BadgeLocalization.kt`, `Movements.kt`, `PracticeInsights.kt`, `ProfileStatistics.kt`, `StudioData.kt`,
`ProfileViewModel.kt`, `activity-domain/ActivityDomain.kt`, both `strings.xml`, three modified tests,
`docs/ai/GOULD-CURRENT-STATUS.md`, `docs/planning/gould-0.18/verification-audit.jsonl`, plus untracked
`AchievementStreakPersistenceTest.kt`, `AchievementExpansionTest.kt`,
`AchievementStreakRegressionTest.kt`, `docs/maintenance/ACHIEVEMENT-AUDIT.md`. **None of it was
touched.** This audit added exactly one file: `docs/design/GOULD-VISUAL-COSMETICS-AUDIT.md`.

### 11.5 Design risks

| Risk | Mitigation |
| --- | --- |
| Ten themes that all look like "warm dark" | §5 was designed for *material* difference (paper, navy, forest, wine, graphite, cream, porcelain, aubergine, cool daylight). Ship 4–6 before adding more; measure distinctness by rendering. |
| Theme churn breaks recognition | Keep Gold as default and unchanged in accent; themes should be additive, not a rebrand of the default. |
| Cosmetics becoming a grind | Every reward maps to an existing achievement; no new thresholds. |
| Surface tinting hurting contrast | Every palette above was measured; any new palette must ship with computed ratios, not eyeballed ones. |
| Unexpected appearance changes on restore | Union semantics + grandfathering preserved; new fields additive. |

---

## 12. Prioritised implementation roadmap

Work is ordered so each phase is independently shippable and independently reversible. No phase
requires a schema change except 4.

### P0 — repair what is broken or unusable

| # | Item | Why now | Effort |
| --- | --- | --- | --- |
| P0.1 | **Decide and execute the dead preference surface (T4):** either implement Home/Profile section ordering with real controls, or delete the five fields from `Appearance`, its normalisation and the backup writer (keeping the reader tolerant of old files). | The app currently promises customisation it does not have, and its backup carries meaningless values. | S |
| P0.2 | **Theme gallery with live preview (T2).** Cards for each theme showing real mini-surfaces (background, card, accent button, muted text) rendered from the theme definition; locked cards show required days and a progress line. | Without this, the theme system is invisible — the highest-value single UI change in the audit. | M |
| P0.3 | **Surface-owning themes (T1).** Extend `journalColors()` so a theme supplies its surface ramp, then ship the four relaunched themes (Nocturne Ivory, Forest Practice, Burgundy Salon, Midnight Conservatoire) with the *existing* ids and thresholds. | Fixes the Olive consistency complaint and makes four themes genuinely different. | M |
| P0.4 | **Fix start-up surfaces (T8).** One window/splash background per mode derived from the same background value; night variant for the splash. | Visible on every launch; three of four combinations are currently wrong. | XS |
| P0.5 | **Un-nest `ProfileEditor` (T9).** Full-screen destination or sheet; unsaved-changes and recovery become in-page states. | The only place two modals can stack; screenshots show clipping. | S |

### P1 — important modernization

| # | Item | Why | Effort |
| --- | --- | --- | --- |
| P1.1 | **One Appearance destination** reachable from Profile and (as a shortcut) Settings; move accent/cards/density/sort controls there; leave Settings for behaviour. | Removes duplicate paths and the confusing split (T3, §7.2). | M |
| P1.2 | **Rebuild the Collection screen (T7):** slot grouping, owned/locked filter, collection count, real-size preview, one equip action, single entry point. | The inventory of the whole cosmetics system. | M |
| P1.3 | **Cosmetic slots + sources (T5, T6, §9.4).** Introduce `NAMEPLATE`, `MEDAL_RIM`, `HOME_ORNAMENT`; convert `HEATMAP`/`GRAPH` to non-semantic ramps; add additive `source` column. | Unblocks achievement-linked rewards without touching achievement logic. | M |
| P1.4 | **Achievement → cosmetic grants (§8.2)** with the existing idempotent grant/claim pattern, plus the unified reward grammar (§8.3). | Connects the two progression systems; makes rarity mean something. | M |
| P1.5 | **Semantic completion (T11, §9.2):** learning states, scrims, `medalRim`, `accentCool` into `JournalSemantics`; delete the three literal palettes. | Prerequisite for any theme to look coherent on Work/Movement/Composer pages. | S |
| P1.6 | **Activity decomposition:** split `ActivityScreen.kt` into goal/week/heatmap/history sections; shared progress component with Home. | Largest maintainability and consistency risk in the UI. | M |
| P1.7 | **Theme unlock announcement** using the existing notice pattern. | One reward grammar (§8.3). | XS |

### P2 — worthwhile improvements

| # | Item | Why | Effort |
| --- | --- | --- | --- |
| P2.1 | Delete the unreachable surfaces (T10) and the stale `requirement`/`AppearancePreview` parameters. | Reduces the UI surface to what exists. | S |
| P2.2 | Widen the surface ramp so cards separate without a border; make `cards == "Open"` mean "flat surfaces", not "no cards" (T12). | Cards currently depend on a 1 dp line. | S |
| P2.3 | Tokenise radius/spacing (T14) so shape becomes a theme property. | Required for future theme variety. | M |
| P2.4 | Add 2–4 more themes (Paper and Ink, Graphite Studio, Manuscript, Porcelain). | Depth of collection. | M |
| P2.5 | Convert `quote_nature.png` to WebP and add a night-cropped variant. | 2.19 MB → ~0.2–0.3 MB for a background. | S |
| P2.6 | Typography character option (reading scale) alongside Editorial/System (T13). | Practice-friendly legibility. | S |
| P2.7 | Regenerate Room export schemas for all versions (10.8). | Migration tests currently cannot target the current schema. | S |

### P3 — optional polish

| # | Item | Effort |
| --- | --- | --- |
| P3.1 | Replace the remaining `AlertDialog`s with sheets where content is long (piece editor, movement session, add session). | M |
| P3.2 | Typed Settings section keys instead of English `L.fixed` strings (L1). | S |
| P3.3 | Fix the Czech "many" plural for `profile_active_days` (L2). | XS |
| P3.4 | One shared "staff motif" vocabulary (hero, placeholder, widget) with 2–3 variants. | S |
| P3.5 | Medal inscription rendered as Compose text so it scales with font size. | S |
| P3.6 | Collect the identity head (avatar + name + frame + nameplate) as one reusable `IdentityCard`. | S |

---

## 13. Remove / retain / redesign / introduce

### Remove

* `Routes.WRAPPED`, `Destination.WRAPPED` and the whole `ComingSoon` screen (unreachable; 6 strings).
* `DiscoverScreen`'s `embedded = false` layout branch and its duplicated header/padding logic.
* `BachWorkScreen` alias.
* `JournalCard`'s `style == "Subtle"` branch.
* `ActivityCosmetic.requirement` (dead and already inaccurate).
* `AppearancePreview(theme, typography)` parameters.
* The five unused `Appearance` fields — **only after an explicit decision** to drop layout
  customisation; alternatively implement them (P0.1). Do not leave them as they are.
* `settings.statistics` entries beyond the two that can be displayed — or display all of them.
* The `drawable-night-nodpi` duplicate icon.
* The "home layout"/"profile layout"/"first statistic"/"second statistic" dead label entries.
* The second cosmetics entry point (Activity's `CollectionsBookmark` path).

### Retain (unchanged)

* `JournalSemantics` role names and the fixed success/streak/miss semantics.
* The accent-family copy mechanism (including `tertiary`, which fixed the pink regression).
* `unlockedThemes` union-on-restore and pre-unlock grandfathering.
* All 33 achievement IDs, metrics, targets, requirements and history.
* All 16 cosmetic IDs, their weekly-goal source, `cosmetic_ownership`, `cosmetic_loadout`,
  `activity_reward_grants` and their backup round-trip.
* Theme thresholds: Gold 0, Slate 10, Olive 30, Rose 50.
* Five-tab navigation; the guided tour; widgets reading `journalColors`.
* `MedalArtwork` as engraved, non-emoji, vector-drawn art.
* Both bundled typefaces and the `includeFontPadding = false` typographic decision.
* The practice-data, catalogue-vs-personal-database and local-first boundaries.

### Redesign

| Surface | Change |
| --- | --- |
| Theme system | Accent map → typed `ThemeDefinition` registry with surfaces, typography character, shape profile, unlock rule. |
| Appearance UI | Dropdown + text list → theme gallery with live previews and progress. |
| Olive | Green button on ivory → Forest Practice green surfaces (same id, same threshold). |
| Rose | → Burgundy Salon wine surfaces (same id, same threshold). |
| Slate | → Midnight Conservatoire navy (same id, same threshold). |
| Gold | Keeps its accent; gains the widened surface ramp; becomes Nocturne Ivory. |
| Collection screen | Flat list → grouped slots, filters, real previews, count, one entry point. |
| Profile | Fixed stack → identity head + working section order + visible cosmetics. |
| Profile editor | Nested dialogs → dedicated destination / sheet with in-page states. |
| Activity | Monolith → sectioned screen sharing components with Home. |
| Home | Fixed layout → lead slot + metric tiles honouring (or honestly not offering) ordering. |

### Introduce

* **Ten-theme programme** (§5), shipped 4 first, then 2–4 more.
* **Cosmetic slots:** `NAMEPLATE`, `MEDAL_RIM`, `HOME_ORNAMENT`; and non-semantic `HEAT_RAMP`/`GRAPH_RAMP`.
* **Cosmetic sources:** `WEEKLY_GOAL` (existing), `ACHIEVEMENT` (new), `STREAK`, `DEFAULT`.
* **Achievement → cosmetic reward map** (§8.2) and the unified reward grammar (§8.3).
* **`CosmeticAppearance` provider** so screens read slots, not ids.
* **`accentCool` and `learning*` semantic roles**, plus `scrim` and `medalRim` tokens.
* **Theme unlock announcement**, matching the cosmetics reward pattern.
* **Contrast-checked palette CI:** a JVM test asserting every `ThemeDefinition` pair meets AA, so
  palette #11 cannot ship failing.

---

## 14. Recommendation summary (for the owner)

1. **Do not rebrand.** Gould's problem is not its taste; it is that its taste is applied to four
   surfaces and abandoned on the rest. Keep Cormorant/Inter, brass, staff lines, engraved medals,
   licensed artwork.
2. **Make the theme a room, not a pen** (P0.3). This single change answers the Olive consistency
   complaint, gives Rose/Slate distinct identities, and makes the remaining themes worth earning.
3. **Make the reward visible** (P0.2, P1.2, P1.7). A theme you cannot preview and an item you cannot
   inspect are not rewards.
4. **Connect the two progression systems** (P1.3, P1.4) — cosmetically only, additively only.
5. **Delete before building** (P0.1, P2.1). Five stored preferences, a Wrapped screen and a second
   catalogue layout currently cost attention and buy nothing.
6. **Then, and only then, add themes and cosmetics.** Six strong directions shipped and rendered on
   a device beat ten shipped blind.
