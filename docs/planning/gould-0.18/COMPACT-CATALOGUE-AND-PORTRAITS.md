# Gould 0.18 — compact catalogue, portraits and release size

Status: implementation, host verification and the mandatory RELEASE gate are
complete on branch `gould-0.18/compact-catalogue-search-portraits`, committed
for the owner-authorized merge into `main`. No tag or GitHub Release was
created. Personal `opus.db`, its backups and signing material were not
modified.

## 1. Author portraits

- 100/100 bundled composers have a verified Wikimedia Commons portrait.
- Images are 128×128 WebP avatars stored at
  `app/src/main/assets/catalogue/portraits/<mbid>.webp`, entirely separate from
  the catalogue database.
- `app/src/main/assets/catalogue/portraits/manifest.json` records for each image:
  `asset`, `sha256`, `bytes`, `width`, `height`, `author`, `credit`, `license`,
  `licenseUrl`, `usageTerms`, `sourceUrl`, `imageUrl`.
- Total image storage: **302,130 bytes** (plus a 78,523-byte manifest) — about
  0.38 MB uncompressed inside the APK.
- Licenses: 89 Public domain, 3 PD-US, 2 CC0, 2 CC BY-SA 3.0, 3 CC BY-SA 4.0,
  1 “No restrictions”. No fair-use or all-rights-reserved image is bundled.
- UI: `BundledComposerAvatar` loads the avatar off the main thread through
  `BundledPortraits` (SHA-256 checked before decode, `LruCache`, asset lookup) and
  renders a circular portrait in discover search result rows for `artist`
  entities. Missing/corrupt assets fall back to a neutral person icon, so the
  row still works offline.

## 2. Release size

| Artifact | Size |
| --- | --- |
| Bundled catalogue asset before (schema 1) | 93,715,886 bytes |
| Bundled catalogue asset after (schema 2) | 29,300,714 bytes |
| Passport/gz reduction | 64,415,172 bytes (−68.7 %) |
| Unsigned release APK | 38,541,598 bytes (36.76 MiB) |

The release APK is `app/build/outputs/apk/release/app-release-unsigned.apk`
(R8 + resource shrinking are already enabled). It is **unsigned** because no
signing configuration or secret was provided at that time; no signing material
was read or changed. The 50 MB target is met. The catalogue asset is 76 % of the
APK; the remaining large contributors are `classes.dex` (≈4.75 MB), one 1.97 MB
PNG and the two bundled fonts.

### Signed release (Gould 0.18.0, versionCode 18)

A signed release APK was subsequently produced using the documented trusted
signing identity (`~/.android/debug.keystore`, cert SHA-256
`53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`) via
`docs/releases/goldberg-0.11-stable-signing.init.gradle`. No new key was
generated; no signing configuration was modified.

- Path: `app/build/outputs/apk/release/app-release.apk`
- Size: 38,553,878 bytes (36.77 MB) — under 50 MB target ✓
- SHA-256: `9118625520d6a66ba300b16b24bf284fd4788cb6e5b2cfcb9175fe9f4071375e`
- applicationId: `com.opus.piano`; versionName `0.18.0`; versionCode 18
- Signature: apksigner v2 PASS; cert SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`

## 3. Data integrity

Source snapshot (schema 1): **105,132 entities = 105,032 works + 100 artists**.

Compact snapshot (schema 2): **96,524 entities = 96,424 works + 100 artists**.

The difference of 8,608 is works only:

| Reason | Works |
| --- | --- |
| Duplicate work rows (same normalised title + same credited composer, one kept) | 8,388 |
| No Latin-script name anywhere (title and every alias non-Latin) | 220 |
| **Total removed** | **8,608** |

Artists: 100 retained, 0 removed. Every retained composer has credited works
(minimum 129, maximum 6,319; all 100 composers have ≥1 credit).

Before → after support tables:

| Table | Before | After |
| --- | --- | --- |
| entities | 105,132 | 96,524 |
| works | 105,032 | 96,424 |
| artists | 100 | 100 |
| relationships | 105,421 | 96,781 |
| aliases | 149,881 | 43,755 |
| search documents | — | 96,524 |
| distinct tokens | — | 49,143 |

Integrity checks executed against the decompressed shipped asset:

- `PRAGMA integrity_check` → `ok`
- `PRAGMA foreign_key_check` → 0 rows
- `PRAGMA user_version` → 2 (required by `LocalCatalogueStore`)
- installer provenance/policy queries → all 0 (bad entity, source, rights,
  orphan work/artist/search, non-MusicBrainz identity, documents, media, bad kind)
- FTS object present; the four `room_fts_content_sync_search_*` triggers present
- search index rows = entity rows = 96,524; aliases reference valid entities
- sample searches return Composer/works: Mozart, Bach, Beethoven, Chopin,
  Dvořák, “moonlight sonata”, “goldberg variations”

Why 105,032 works becomes 96,524 *total* entities: the two numbers count
different things. 105,032 was the old work count; the new 96,524 is works +
artists. Comparing like with like, works fell from 105,032 to 96,424 (−8,608)
while all 100 artists were preserved.

## 4. Installation and user data

Executed at JVM level (`:app:testDebugUnitTest`):

- manifest decodes; `schemaVersion = 2`, `state = READY`, `type = COLLECTION`
- file path/mime/CC0 rights/attribution are valid
- `expectedBytes == file.bytes == actual decompressed bytes`
- decompressed SHA-256 equals the manifest SHA-256
- the asset passes the installer’s integrity, foreign-key, provenance and policy
  queries, and search runs after the equivalent install

Upgrade/replacement: the previously installed pin was `43f7248c…` (schema 1);
the new pin is `b9fc482c…` (schema 2). `isBundledRevisionInstalled` therefore
reports “not installed” and the bundled generation is reinstalled. Retired
`goldberg-catalogue.db*` files are deleted once the new generation opens; the
`CatalogueGenerations` prune rules are covered by the unit suite.

Interrupted-install recovery: `LocalCatalogueStore.installGeneratedDatabase`
copies to `gould-catalogue.db.<uuid>`, validates it, then swaps the AtomicFile
pointer; on any failure it closes and deletes the candidate and leaves the
previous pointer untouched. This is **code-reviewed, not executed** here.

Backup/restore: Android auto-backup excludes the whole `database` domain, and the
application backup (`BackupRepository`) serialises only personal tables
(pieces, practice, repertoire, personal catalogue identity/anchors, etc.). The
catalogue is disposable and is reinstalled from the bundled asset after restore.
No personal-data file, `opus.db` schema or backup format was modified.

**Not executed:** fresh/upgrade/interrupted install on an Android device or
emulator, and on-device backup/restore. No emulator was configured and the
owner’s phone was not accessed.

## 5. Verification actually run

- `./gradlew :app:compileDebugKotlin --offline` — success
- `./gradlew :app:testDebugUnitTest --offline` — **377 tests, 0 failures,
  0 errors, 0 skipped** (54 classes)
- `./gradlew :app:assembleDebugAndroidTest --offline` — success (compiled only;
  instrumentation was not executed)
- `./gradlew :app:assembleRelease --offline` — success
- `scripts/verify-release.sh` — **PASS** (clean policy gate + all 7 mandatory
  checks); the first run exposed the stale schema-1 curated-catalogue guard,
  which was adapted to schema v2 and the reviewed bundle re-pinned — see
  `STAGE-CHECKLIST.md` and `verification-audit.jsonl`
- release APK 38,541,598 bytes; embedded asset decompresses to the manifest
  SHA-256; 100 portrait WebP assets present (each re-verified against its
  recorded SHA-256/bytes/dimensions)
- signed release APK build `./gradlew -I docs/releases/goldberg-0.11-stable-signing.init.gradle -PgoldbergStable=true assembleRelease` — success
- signed APK 38,553,878 bytes; apksigner v2 verify PASS; cert `53ef...d59e`
- catalogue/portrait checks reported in sections 2–4

## 6. Remaining / not done

- Execute instrumentation (fresh install, upgrade, interrupted recovery,
  backup/restore) on a device or emulator; currently compiled only.
- Visual review of the circular portraits in both themes/font scales was not
  performed by the agent (no device/emulator); only asset integrity and code
  wiring were verified. The owner separately confirmed that Gould 0.18.0 works
  on the Samsung Galaxy A55 (owner report, 2026-12-01).
- Optional further APK reduction (dex/resources) if a smaller budget is required.
