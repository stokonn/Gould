# Gould 0.18 — Visual QA and reward end-to-end verification

Executed on 2026-12-08 on a **disposable API 36 emulator** (`gould018-verify`,
`ro.kernel.qemu=1`), never on the owner's physical device. Screenshots were captured with
`scripts/emulator_ui.py` and inspected at full resolution; the condensed set is in
`visual-qa-final/` (560 px wide JPEG, source PNGs were 1080×2400).

Environment caveat: the emulator only boots with `-gpu host`. The SwiftShader path
(`-gpu swiftshader_indirect`, also with `-feature -Vulkan`, and `-gpu off`) segfaults during
host color-buffer setup on this kernel (7.3.8) with emulator 37.2.12; that is a host/graphics
limitation, not an application defect.

## Screens inspected

English (light), English (dark), Czech (light): Home, Activity, Library (repertoire and
catalogue), Studio, Profile, Settings, plus the claim dialog, practice review and badge dialogs.

## Defects found and fixed during this pass

| # | Screen | Defect | Fix |
| --- | --- | --- | --- |
| 1 | Home | The locked-upcoming reward and the granted reward disagreed: the preview named "Golden Treble" but the week granted "Rose Lines". `Week.monday` is an **epoch day**, so the ViewModel passed `"20461"` as the week key while grants are keyed by `"2026-12-07"`. | `rewardWeekKey(mondayEpochDay)` converts epoch day → ISO date; `ActivityViewModel.refresh()` uses it. Regression test `WeeklyCosmeticRewardStateTest.rewardWeekKeyMatchesTheMondayGrantsAreKeyedBy`. |
| 2 | Home hero | The same saved composition showed its licensed artwork in Library but a neutral placeholder on Home, because catalogue-added pieces store identity in the durable link registry, not in `pieces.catalogWorkId`. | Hero resolves `catalogueWorkIds(...)` like `RepertoireScreen` does. |
| 3 | Home | "Daily streak · 1 day / **0 weeks**" — an unlabelled number. | New plural `activity_week_streak_in_row` → "0 weeks in a row" / "0 týdnů v řadě". |
| 4 | Studio | Tool labels were inconsistent: "Metronome", "Session notes", **"PIECES IN THIS SESSION"**. | `msg_pieces_in_this_session_6dbf` → "Pieces in this session" / "Skladby v tomto cvičení". |
| 5 | Activity claim dialog | The primary "Close" button was squeezed by "Open cosmetic collection" and wrapped to two lines ("Clo se"). | Buttons stacked: full-width primary Close above the secondary collection link. |

Verified as **not** defects: the "0 weeks" amber/maroon rendering in dark mode (downscaling
artifact — contrast is high at full resolution); the dot at the end of the goal progress track
(Material 3 stop indicator); the Profile badge-showcase description (it is the intended
empty-state hint).

## Reward end-to-end verification (real UI, disposable data)

1. Week at 0/3 sessions, goal met = 3 sessions, no minutes goal: reward shown **locked** and
   named **Rose Lines** (after fix 1; before the fix it wrongly said Golden Treble).
2. Completing sessions raised progress immediately (1/3 → 2/3 → 3/3) with no restart.
3. On the third session the card switched to **"A cosmetic reward is ready"** for the
   still-open week (no Monday wait) and named **Rose Lines** — matching the locked preview.
4. Claim opened the unlock dialog ("Cosmetic unlocked · Rose Lines · Rare"); "Close" now renders
   on one line.
5. After a force-stop and relaunch the card shows **"Reward claimed · Rose Lines"** with the
   success colour, and the Claim button is gone (no second claim).
6. Database after claiming: `activity_reward_grants (2026-12-07, graph_rose, acknowledgedAt>0)`
   and `cosmetic_ownership (graph_rose, 2026-12-07)`.

Minutes-gated goals (sessions satisfied but minutes not, then both satisfied) are covered
deterministically by the domain/repository tests (`ActivityRewardsTest`, `ActivityRepositoryTest`
— 17 on-device tests, all passing) because a new minutes goal only takes effect the following
Monday and cannot be exercised for the current week through the UI.

## Other behaviour checked in this pass

- Home "Continue practicing" → **Practice now** opened Studio with the correct composition
  selected (`Ballade no. 4 in F minor, op. 52`).
- Home empty state renders correctly with no practice history.
- Settings is reachable from the Home gear.
- Weekly summaries are not duplicated: Home shows the goal once; Activity owns the detail.
- Heatmap intensity increased for a day with 20 minutes of activity; no cell day numbers.
- Library shows `Stage 1 of 4 · To learn` and the work's own artwork.
- Composer rows show `Composer · Baroque · 1685–1750`.
- Czech: plurals ("Ještě 2 cvičení tento týden", "0 týdnů v řadě", "1 aktivní den"),
  dates ("Týden od 7. 12. 2026") and the default profile name now localise correctly.
- Dark theme (Nocturne) keeps pink primary actions, green success and amber streak legible.

## Repertoire work entry visual QA — 2026-12-10

Disposable **API 36 emulator** (`gould018-verify`, `ro.kernel.qemu=1`), debug build; this is
emulator evidence, not owner physical-device acceptance. A Goldberg Variations work was added
to the Repertoire and its Aria set to **Learning**, then the Repertoire row and the shared Work
detail were captured in every accent and both system palettes.

| Accent | Light row | Light detail | Dark row | Dark detail |
| --- | --- | --- | --- | --- |
| Gold | `01-gold-light-repertoire.png` | `01-gold-light-work-detail.png` | `05-gold-dark-repertoire.png` | `05-gold-dark-work-detail.png` |
| Olive | `02-olive-light-repertoire.png` | `02-olive-light-work-detail.png` | `06-olive-dark-repertoire.png` | `06-olive-dark-work-detail.png` |
| Rose | `03-rose-light-repertoire.png` | `03-rose-light-work-detail.png` | `07-rose-dark-repertoire.png` | `07-rose-dark-work-detail.png` |
| Slate | `04-slate-light-repertoire.png` | `04-slate-light-work-detail.png` | `08-slate-dark-repertoire.png` | `08-slate-dark-work-detail.png` |

Screenshots: `build/reports/gould-0.18-repertoire-qa/`.

Checked on the rendered screens:

- The row shows the canonical **Goldberg Variations**, **Johann Sebastian Bach**, **BWV 988**,
  the work's own manuscript artwork, and `Stage 2 of 4 · Learning` derived from the Aria.
- The Work detail opened from the row is the composer-profile detail: artwork, composer line,
  original title, **1 / 31 started**, four state counts, and the movement grid with Aria in the
  Learning colour and the remaining movements To learn.
- Text, stage bars and semantic state colours stay legible in all four accents and both
  palettes; no clipping, overlap or missing artwork was observed.
- The disabled **In repertoire** button is intentionally lower contrast in dark mode (disabled
  control); it remains readable and is not an enabled action.

Limitations: emulator only; smaller/larger font scales, RTL, TalkBack and the owner's
Samsung Galaxy A55 were not exercised in this pass.
