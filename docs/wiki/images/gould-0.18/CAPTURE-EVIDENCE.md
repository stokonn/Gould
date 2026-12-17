# Gould 0.18 screenshot capture evidence

Capture date: 2026-12-08
Source: Gould 0.18.0 source, committed as `e95050e` on `main`
Capture source: the 0.18.0 build installed on the disposable emulator
`gould018-verify` (`ro.kernel.qemu=1`), Android API 36, 1080×2400

## Provenance and limits

- These are **emulator captures**, not physical-device evidence. No capture was made
  on, or with access to, the owner's Samsung Galaxy A55.
- The source PNG captures were rendered at 1080×2400 and were inspected at full
  resolution during visual QA. The files published here are the condensed
  **560 px wide JPEG** set produced for documentation; they are derived from the
  same captures, not separate runs.
- The full-resolution PNG evidence set and the defect log are preserved in the repository at
  `docs/planning/gould-0.18/visual-qa-final/` and the dated
  [visual QA report](../../../planning/gould-0.18/VISUAL-QA.md).
- Data is synthetic and fictional: one work (`Ballade no. 4 in F minor, op. 52` by
  Frédéric Chopin), a minimal local practice history, the default local profile name
  ("Pianist" / "Pianisto") and no account, photo, recording, note, token or other
  private information.
- English captures use Ivory (light); the Nocturne (dark) and Czech captures are
  labelled in their file names. Themes, language and font scale are otherwise the
  application defaults.
- The screenshots document the state **after** the five visual-QA defects were fixed
  (reward preview/grant alignment, Home hero artwork, labelled weekly streak,
  Studio label casing and the claim-dialog button wrap).

## Captures

| File | Language | Theme | Screen | SHA-256 |
|---|---|---|---|---|
| `home-en-ivory.jpg` | EN | Ivory | Home with today's practice, streak, weekly goal and quote | `b9e8ae1034f74f07b0b2a3e31c226e0e536fee85f82904f6afab7dccce536dd7` |
| `home-en-nocturne.jpg` | EN | Nocturne | Home | `95ae77af01becfb60158c69751a052957f0b2d4b62feb17202892db19333ae08` |
| `home-cs-ivory.jpg` | CS | Ivory | Home | `07103d8ca14e91bbb786656151926247cca4cdd6bec97f4db1b1277ff25dcc6b` |
| `activity-en-ivory.jpg` | EN | Ivory | Activity with an unlocked weekly reward ready to claim | `7f322dfe86831288f5048b954d7ee5ca1ec51fa0fee28ff57bebc7481b882001` |
| `activity-en-nocturne.jpg` | EN | Nocturne | Activity | `28470890bd1abd849ac792bc4a00709066f977c55183ab9dc706d12279dde250` |
| `activity-cs-ivory.jpg` | CS | Ivory | Activity with a locked reward preview | `cd070333830883c56eb5b3462cde977162c76c677ab6a0fd32a03830d5743e9c` |
| `activity-claim-dialog-en.jpg` | EN | Ivory | Weekly reward claim dialog | `8536dbe2c40ea46226c76c4f03ed621f6b63f17ffe81035448121e63c42a0d6e` |
| `library-en-ivory.jpg` | EN | Ivory | Library / My Repertoire with stage progress | `40faef539026d4592a905c2c3aabf61f72c0abd066370a089fa7b73b7b99cf21` |
| `catalogue-work-en-ivory.jpg` | EN | Ivory | Catalogue work detail with composition artwork | `04b1c37d81651d5f26b8135215f5ed964565840d11ce4cfe246f59996a8a32be` |
| `studio-en-ivory.jpg` | EN | Ivory | Studio with a selected composition | `a9c34d4e3e699690b563e8566da9b45d7f4189611e925005d5042d4c12f5b1cd` |
| `profile-en-ivory.jpg` | EN | Ivory | Profile with badge showcase above the statistics | `32ec7eb79f763993a4cdb131519b504c50844010cfe7ac511e8b31fdc8b1827a` |
| `profile-cs-ivory.jpg` | CS | Ivory | Profile | `4fe1c25a3c8f574a95c73f2ccb81d39cdf650e9b8fbaabf21d7ed8129c27ee0e` |

Images are licensed as documentation of the Gould application; the displayed
composition artwork is public domain (see
`docs/catalogue/COMPOSITION-ARTWORK-PROVENANCE.md`).

created by stokonn with love <3
