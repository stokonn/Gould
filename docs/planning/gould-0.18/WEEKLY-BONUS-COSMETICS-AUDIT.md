# Gould 0.18 — Weekly Bonus Cosmetics Audit

**Status:** audit and proposal only. No cosmetics, assets, reward rules, backup
formats or database columns were changed by this audit. The companion change in
this work fixes the reward card's missing `LOCKED` state (see
[the fix section](#8-companion-correctness-fix-reward-locked-state)).

## Scope and terminology

The feature described in the request as the **Weekly Bonus** ships in Gould as
the **weekly cosmetic reward** on the Activity screen's *Weekly Session Goal*
card. The shared rules live in
`activity-domain/.../ActivityRewards.kt` and `ActivityCosmetics.kt`; Android
persistence/UI live in `data/ActivityData.kt`, `data/ActivityRepository.kt`,
`ui/ActivityViewModel.kt` and `ui/ActivityScreen.kt`. The iOS parity screen
(`iosApp/.../ActivityStore.swift`, `ActivityView.swift`) uses the same catalog.

Inspected: the 16-item catalog, deterministic selection, ownership/loadout
persistence, claim flow, collection screen, Profile rendering, Android and iOS
reward cards, and the adjacent theme-accent and badge systems.

## 1. Current cosmetics inventory

All 16 items share the same source of truth and the same unlock trigger. IDs are
permanent storage/backup identifiers.

| ID | Name (EN / CS) | Category | Rarity | Color | Where it is actually visible |
| --- | --- | --- | --- | --- | --- |
| `avatar_ivory_note` | Ivory Note / Slonovinová nota | AVATAR | COMMON | `#D7C6A7` | Profile avatar glyph (only when no profile image exists) |
| `avatar_nocturne_bloom` | Nocturne Bloom / Noční květ | AVATAR | RARE | `#778B86` | same |
| `avatar_golden_treble` | Golden Treble / Zlatý houslový klíč | AVATAR | EPIC | `#C5A45F` | same; uses `𝄞` instead of `♫` |
| `frame_quiet_line` | Quiet Line / Jemná linka | FRAME | COMMON | `#8B806F` | 3 dp border around the 104 dp Profile avatar |
| `frame_meadow` | Meadow / Louka | FRAME | RARE | `#66856B` | same |
| `frame_burgundy` | Burgundy / Vínová | FRAME | EPIC | `#9B5963` | same |
| `frame_celestial` | Celestial / Nebeská | FRAME | LEGENDARY | `#7C6BA6` | same |
| `background_linen` | Linen / Len | BACKGROUND | COMMON | `#E7DCCB` | 112 dp circle at 28% alpha behind the avatar |
| `background_midnight` | Midnight / Půlnoc | BACKGROUND | RARE | `#343A42` | same |
| `background_autumn` | Autumn / Podzim | BACKGROUND | EPIC | `#9B684C` | same |
| `heatmap_evergreen` | Evergreen / Stálezelená | HEATMAP | COMMON | `#4F8A62` | 1 dp border on active cells of the year heatmap |
| `heatmap_rosewood` | Rosewood / Růžové dřevo | HEATMAP | RARE | `#9A5D65` | same |
| `heatmap_sapphire` | Sapphire / Safír | HEATMAP | EPIC | `#547EA3` | same |
| `graph_classic` | Classic Lines / Klasické linky | GRAPH | COMMON | `#7C735F` | accent of the two weekly-goal progress bars |
| `graph_rose` | Rose Lines / Růžové linky | GRAPH | RARE | `#A26372` | same |
| `graph_celestial` | Celestial Lines / Nebeské linky | GRAPH | LEGENDARY | `#7665A3` | same |

### Reward economy as implemented

- One independent grant per **eligible perfect week**: the configured session
  goal plus any configured minutes goal, for a closed week. A Beta Week can
  grant immediately and does not advance official Streak/Freeze progress.
- `ActivityRewards.select` is deterministic for a week key and weights rarities
  COMMON 60 / RARE 25 / EPIC 12 / LEGENDARY 3. The ID is reserved across all
  grants and ownership, so duplicates are impossible.
- Claim is one Room transaction: ownership and `acknowledgedAt` either both
  commit or neither does. Pending rewards survive restart and are ordered oldest
  first.
- One item can be equipped per category. The catalog has 16 items, so a player
  who completes every week exhausts the collection in 16 eligible weeks; later
  eligible weeks store `COLLECTION_COMPLETE` rows.

### Rarity coverage is uneven

| Category | Commons | Rares | Epics | Legendaries |
| --- | --- | --- | --- | --- |
| AVATAR | 1 | 1 | 1 | 0 |
| FRAME | 1 | 1 | 1 | 1 |
| BACKGROUND | 1 | 1 | 1 | 0 |
| HEATMAP | 1 | 1 | 1 | 0 |
| GRAPH | 1 | 1 | 0 | 1 |

Only FRAME can roll every rarity. BACKGROUND and HEATMAP can never award the
"best" tier, and GRAPH has no Epic. Because selection weights the rarities that
are still available, the apparent odds of a Legendary also change as the
collection fills.

## 2. Assessment of existing cosmetics

**Strengths**

- The system is data-driven, localized (EN/CS), deterministic, idempotent, and
  backed by permanent IDs. It survives restore and never deletes earned items.
- It requires no third-party art: every preview is a code-drawn color swatch, so
  there is no licensing or download burden.
- Two categories (HEATMAP, GRAPH) color real data surfaces the user returns to,
  which is more meaningful than a static collectible.
- Muted colors fit the Ivory/Nocturne palette and do not fight the typography.

**Weaknesses**

1. **Most items are palette swaps.** Every cosmetic is one color. The only
   non-color differences are the 5 preview glyphs and the `♫`/`𝄞` avatar
   switch. Rarity has no visual treatment beyond a text label, so an Epic and a
   Common differ only in hue and a word.
2. **The AVATAR category is invisible for most users.** `ProfileScreen` renders
   the avatar cosmetic only when no profile image is set. A Google profile photo
   or any custom avatar replaces it completely, so three of the 16 rewards can
   become unreachable in practice.
3. **The visible effects are very subtle.** HEATMAP is a 1 dp border on 30 dp
   cells; BACKGROUND is a 28%-alpha circle only slightly larger than the avatar;
   GRAPH colors progress bars but is named "Lines". The strongest effect is the
   FRAME border.
4. **Names promise more than the art delivers.** "Nocturne Bloom" is a flat
   green-gray circle, and "Celestial" is a color, not a motif.
5. **Repetition.** FRAME and GRAPH both ship a "Celestial" item with
   near-identical purples (`#7C6BA6` / `#7665A3`). "Rose Lines" and "Rosewood"
   are also close. The catalog reads as five color ramps rather than 16 distinct
   rewards.
6. **Locked items are opaque.** The collection lists all 16 in one flat list and
   tells a locked item only "Earned by completing a perfect weekly goal." There
   is no category grouping, no completion counter, no preview of the actual
   effect, and no indication that selection is random and cannot be targeted.
7. **The catalog metadata is stale.** `ActivityCosmetic.requirement` is never
   read by the UI, and its value ("Earned from a weekly minutes goal") is wrong:
   the actual rule is sessions plus any optional minutes for a closed week.
8. **The end state is silent.** `activity_collection_complete` exists in both
   string files but is referenced by no screen, so finishing all 16 cosmetics
   produces no user-facing acknowledgement.
9. **Overlap with the separate theme system.** Accent themes (Gold default,
   Slate at 10 days, Olive at 30, Rose at 50) are another earned, permanent
   color-personalization system. Users see two color-unlock economies with
   different rules (Day streak vs. perfect week) and no explanation of the
   relationship.
10. **No connection to the richer badge system.** Gould already has 23 badges
    with definitions, rarity, unlock dates and a 5-item showcase. Cosmetics do
    not reference badges, composers, repertoire or milestones, so the reward
    layer feels detached from the rest of the app's progression.

## 3. Items worth keeping

- All 16 IDs, categories and backup semantics. They are permanent identifiers;
  renaming display names or restyling art must not change IDs.
- The deterministic, reserved-set reward selection and the atomic claim.
- The pending/claimed persistence model and the oldest-first claim order.
- HEATMAP and GRAPH as categories, because they touch recurring data views.
- FRAME as a category, because the avatar border is the most legible existing
  effect.
- The muted palette and code-drawn approach; it is cheap, theme-safe and
  license-free.
- Bilingual names and the existing rarity vocabulary.

## 4. Items worth redesigning or replacing

| Item / area | Problem | Recommended treatment |
| --- | --- | --- |
| AVATAR glyph-only fallback | Invisible when a profile image exists | Render the cosmetic as a treatment layered over the user's image (initial badge, corner motif, ring), or retire AVATAR and move the slot to a Profile banner |
| FRAME color-only border | Only hue changes | Introduce distinct ring geometry: single hairline, double ring, dotted arc, engraved corner. Keep one color token per item |
| BACKGROUND 28% circle | Too subtle; competes with frame | Make it a Profile header wash or a larger radial field with a defined edge, still theme-token driven |
| HEATMAP 1 dp border | Nearly imperceptible | Apply a pattern or stronger edge/glow on active cells; keep training/Day Off/Miss fills legible and accessible |
| GRAPH "Lines" | Name does not match use (progress bars) | Rename the category/user copy to "Accents", or extend it to actual chart strokes and keep the name |
| `requirement` metadata | Unread and factually wrong | Remove the field or replace it with a real localized per-category unlock sentence; never show the current text |
| "Celestial" duplication | Two items read as one reward | Rename one item and separate the palettes |
| Rarity coverage | Three categories lack a Legendary; GRAPH lacks Epic | Rebalance the catalog or add one item per under-served tier; update weights only with tests |
| Collection complete state | Silently ends | Render `activity_collection_complete` and show a completion counter |
| Flat locked list | No way to browse or preview | Group by category, show owned/locked counts and preview the real surface |

## 5. Missing categories and opportunities specific to Gould

1. **Home-screen widget accent.** Gould already ships Quick Practice and Weekly
   Activity widgets (including their compact/wide layouts). A cosmetic that
   changes a widget accent would be visible every day without opening the app.
   This is the highest-visibility surface not currently covered by cosmetics.
2. **Badge-linked frames or medal treatments.** The badge engine already has
   permanent unlock dates and a showcase. Cosmetics could reference badge IDs
   (for example a frame earned by `century_club`) instead of inventing a second
   progression story.
3. **Catalogue-derived palette families.** The bundled catalogue and verified
   composer portraits already provide era/composer identity. Curated
   "Baroque / Classical / Romantic / Impressionist" color families would fit the
   editorial design language and need no new third-party artwork.
4. **Profile header/banner.** There is currently no banner area. A background
   cosmetic that owns the header rather than a 112 dp circle would give
   BACKGROUND a real job.
5. **Typographic accent.** A restrained display-face or drop-cap treatment for
   the Profile name would be a genuinely different category, but it must respect
   the fixed Cormorant/Inter system and accessibility settings.
6. **Seasonal or limited-time items.** Feasible because weeks already carry
   durable Monday keys and Beta Week metadata, but this is the highest-risk
   category: it needs local date rules, clearly labeled availability, permanent
   IDs that still restore later, and no silent loss of unclaimed rewards.
7. **Reward choice.** Offering a choice between two catalog items instead of one
   deterministic item would add agency. It changes the grant schema (a grant
   would need to carry an offered set or a choice token), backup validation and
   the claim transaction, so it is not a cosmetic-only change.
8. **Collection progress and grouping.** Not a new cosmetic, but the cheapest
   way to make 16 existing rewards feel like a collection.

## 6. Prioritized recommendations

Impact reflects perceived reward value and correctness; effort is relative to
the existing architecture. None of these were implemented in this change.

| # | Recommendation | Impact | Effort | Concrete scope |
| --- | --- | --- | --- | --- |
| 1 | Fix the reward card's `LOCKED` state | High (correctness) | S | Done in this change; state now scoped to the current reward week |
| 2 | Make AVATAR cosmetics visible over profile images | High | M | `ProfileScreen` layering; no ID or schema change |
| 3 | Fix catalog copy and end state | Medium | S | Remove the unused `requirement` field or localize it; rename duplicate "Celestial"; render completion message |
| 4 | Strengthen FRAME/BACKGROUND/HEATMAP rendering | High | M | Compose-only visual work; keep IDs, colors and loadout rules |
| 5 | Collection UI: group, count, preview real surface | Medium | S/M | `CosmeticCollection`; no persistence change |
| 6 | Widget accent cosmetic category | High | M/L | Widget snapshot schema and renderer; requires widget tests and compatibility handling |
| 7 | Badge-linked cosmetics | Medium | M | Reference existing badge IDs in the catalog; ownership stays cosmetic-based |
| 8 | Reward choice (pick one of two) | High | L | Grant schema, claim transaction, backup validation, idempotency tests |
| 9 | Catalogue/composer palette families | Medium | M | Curated color sets; no new third-party assets |
| 10 | Seasonal/limited-time cosmetics | Medium | L | Local date rules, permanent IDs, claim/restore guarantees; only with explicit product scope |

**Recommended order for 0.18.x follow-up:** 1 → 3 → 5 → 2 → 4. Items 6–10 need a
separate approved scope because they touch persistence, widgets or seasonal
availability rather than the existing catalog alone.

## 7. Verification limits

This audit is source inspection. It included no device or emulator visual
review, no color-contrast measurement and no accessibility audit of the rendered
cosmetics. Rendered-effect descriptions above are derived from the Compose and
SwiftUI source, not from screenshots. No cosmetic asset was created, replaced or
packaged by this audit.

## 8. Companion correctness fix (reward `LOCKED` state)

The reward card derives its state in `ActivityUiState.cosmeticRewardState`.
Previously, any claimed reward ever recorded mapped to `Claimed`, because
`claimedReward` is the latest claimed grant with no week boundary. After a
user's first claim, `LOCKED` could therefore never be reached again — including
on a later week with no eligible reward.

The fix keeps the existing precedence for pending rewards and claim
confirmation, but `Claimed` is now shown only while the claim belongs to the
reward slot current for the rendered week: the previous Monday in a regular
week, or the current Monday during an active Beta Week (which can grant
immediately). Older claims fall through to `Locked`. The same rule is mirrored
in the iOS parity card. Regression coverage is in
`app/src/test/java/com/opus/piano/WeeklyCosmeticRewardStateTest.kt`.

created by stokonn with love <3

## 2026-12-31 update — Avatar category retired

The AVATAR category and its three symbols were removed completely in the final Gould 0.20.0 development update.
The historical rows above remain as the audit trail of the 0.18 design. New builds
cannot list, unlock, equip or render those symbols; legacy backups and local data
that reference them are sanitized on restore and startup while unrelated cosmetics
and progress are preserved.
