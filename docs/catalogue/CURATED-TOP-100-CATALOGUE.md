# Gould 0.18 — curated top-100 composer catalogue

> **Historical provenance record (2026-12-24):** this page documents the 0.18
> and 0.18.0 MusicBrainz schema-2 bundle. Gould 0.19.0 ships the generated
> Gould Catalogue 2.0 v3 package at
> `app/src/main/assets/catalogue/gould-catalogue-v3/` (100 composers, 324 works,
> 602 movements, 6 collections, 2,024 aliases; SHA-256
> `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`). See
> [the Catalogue 2.0 implementation report](../architecture/catalogue-2.0-phase-2-implementation-report.md)
> and `scripts/check_gould_catalogue_v3.py`. The 0.18 hashes below remain
> historical evidence for that release, not the current package.

Status: implemented, verified on host and integrated into `main` through PR #60
(merge commit `3132496`, regular merge, no squash) on 2026-12-05. No tag, GitHub release
or publication was performed. Version numbers, signing configuration, personal `opus.db`
and backups were not touched.

## 1. What changed

The bundled default composer catalogue is **replaced**, not extended: exactly the 100
owner-specified composers now ship, each resolved to one verified MusicBrainz artist, with
their MusicBrainz-credited works, their aliases, a search index and 97 verified portraits.
The previous 100-composer snapshot (`musicbrainz-core-20261114`) and its 53 portraits for
composers who are no longer on the list were removed.

| Item | Before | After |
| --- | --- | --- |
| Bundled composers | 100 (previous reviewer list, incl. Salieri, Bruckner, Verdi, Wagner) | **100 (this canonical list)** |
| Bundled works | 96,424 | 82,896 |
| Composer credits | 96,781 | 82,949 (53 works are co-credited) |
| Composer portraits | 100/100 | **97/100** (3 documented gaps) |
| Portrait WebP files | 100 | 97 (no orphaned files) |
| Catalogue database | 69,763,072 B | 82,952,192 B (< 100 MB target) |
| Bundled asset (`catalogue.dbz`) | 29,300,714 B | 29,767,842 B |
| Signed release APK | 38,906,990 B (37.1 MiB) | 39,345,960 B (37.5 MiB, < 50 MB target) |

## 2. Data source and licensing

- Composer identities and works come from the **MusicBrainz web service** (`/ws/2`), retrieved
  2026-12-05, with the required `User-Agent` and one request per second. Responses are cached in
  `build/curated-catalogue/cache`, so a rebuild does not re-query the service.
- MusicBrainz data is **CC0-1.0**; the bundle's `sources`/`rights` rows and manifest record the
  provider, retrieval date, dataset SHA-256 and licence.
- Works are those where MusicBrainz records a **`composer` artist-work relationship** for the
  resolved artist. Recordings, releases and tracks were never used as works. Work titles, types,
  disambiguations and aliases are imported verbatim; no date, catalogue number, key or
  instrumentation was invented.
- The full-export dump pinned by the previous pipeline (`20261114-002230`) is no longer
  published by MetaBrainz, so this rebuild uses the web service and records that provenance
  instead of reusing a stale archive hash.

## 3. Identity resolution

Each canonical name was matched through MusicBrainz search, then **verified** against the
artist record: individual (`Person`), every canonical name token present in the artist's name,
sort name or aliases, plus lifespan and area. Ambiguous exact names were resolved to the
composer, never to a performer (e.g. John Williams the score composer, not the guitarist;
James Scott the ragtime composer, not the singer). The reviewed MBIDs are committed in
`scripts/curated-composer-mbids.json`; alternate spellings are kept searchable through aliases
(e.g. `Dussek` → `Jan Ladislav Dusík`, `Chopin` → `Fryderyk Chopin`, `Mosart` → Mozart).

The catalogue keeps the **canonical display names from the owner's list** even where
MusicBrainz spells the artist differently (Chopin, Bartók, Kapustin, Hisaishi, Sakamoto,
Mompou, and the Russian-transliterated composers).

## 4. Works, duplicates and search

- 91,222 raw composer credits collapsed to **82,896 work entities** and 82,949 credits:
  7,763 duplicate work records (same composer and normalised title, including arrangements
  that duplicated an original) were dropped, keeping the original composition; 510 works whose
  title and every alias are non-Latin were dropped as unsearchable.
- A work credited to several of the 100 composers (co-composition/arrangement) stays a single
  entity with several credits — 53 such credits exist.
- Every work has exactly one composer credit to a catalogued composer, no work is orphaned, no
  artist outside the list is credited, and no `(composer, normalised title)` duplicate remains.
- FTS4 search text covers canonical name, MusicBrainz name, sort name, all MusicBrainz artist
  aliases, work titles, work aliases and, for composers, birth/death years. Verified queries:
  `mosart`, `w a mozart`, `chopin`, `moonlight sonata`, `goldberg variations`, `joplin`,
  `yiruma`, `einaudi` all return matches offline.

## 5. Portraits

97 composers have a verified portrait bundled as a 128×128 WebP avatar in
`app/src/main/assets/catalogue/portraits/<mbid>.webp`, with `author`, `credit`, `license`,
`usageTerms`, `sourceUrl`, `imageUrl`, `sha256`, `bytes` and dimensions in `manifest.json`.
Images come from the artist's Wikidata item (`P18`) or, where P18 has nothing usable, a reviewed
Commons file verified to depict that composer; the licence must be public domain, CC0, CC BY or
CC BY-SA. Two composers (Mompou, Frahm) use a reviewed crop of a Commons photograph. public-domain uploads legitimately have no licence URL, so
the Commons description page is the licence statement.

Missing portraits (neutral placeholder retained, never a fabricated or unverified image):

| Composer | Reason |
| --- | --- |
| Antonio Soler | Wikidata item has no P18 image |
| Fabrizio Paterlini | Wikidata item has no P18 image |
| Nikolai Kapustin | Wikidata item has no P18 image |

## 6. Validation performed

- `python3 scripts/check_curated_catalogue.py --write-pin` — bundle, schema objects, Room
  identity hash, provenance, search and pin contract: **PASS** (pin re-reviewed and rewritten
  because the reviewed bundle legitimately changed).
- `python3 scripts/check_curated_composers.py` — canonical list/MBID/credit/duplicate/portrait/
  checksum/orphan checks: **PASS** (0 problems). Report: `curated-composer-report.json`.
- `./gradlew :app:testDebugUnitTest` — **405 tests, 0 failures, 0 errors, 0 skipped**, including
  the bundled-catalogue suite (artist set == curated list with MBIDs, aliases, work search,
  period filter, installer contract) and the artwork mapping tests.
- Signed release APK build (`-PgoldbergStable=true`, trusted init script): **SUCCESS**;
  `versionCode 18`, `versionName 0.18.0`, V2 cert
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.
- `python3 scripts/check_curated_apk.py app-release.apk` — exactly one catalogue entry, payload
  and seed digests match the pin: **PASS**.
- `PRAGMA integrity_check` → `ok`; `PRAGMA foreign_key_check` → 0 rows; `user_version` → 2.

**Not executed:** on-device/emulator install, upgrade, recovery, backup/restore and visual
review of portraits/search on a physical device. Instrumentation was not run (no disposable
Android target on this host); the owner's phone was not accessed.

## 7. Offline behaviour

The catalogue is a bundled SQLite asset installed by the existing offline installer; no
MusicBrainz, Wikimedia or Wikidata call is made at runtime. Search, suggestions, composer pages,
work pages and portraits all read bundled data. Installation and offline loading are exercised
at JVM level against the exact shipped asset; device-level install remains owner acceptance.

## 8. Limitations

- MusicBrainz coverage is uneven: Federico Albanese has a single credited work, and a few
  contemporary composers have few works (see table). No compositions were invented to fill gaps;
  a supplementary source would need its own attribution.
- Three composers have no legally reusable, verifiable portrait (above).
- Work dates, catalogue-number assertions, keys and instrumentation are absent because the
  web service data used here does not provide them reliably; MusicBrainz keeps most of that on
  recordings/releases, which are not compositions and were deliberately not imported.
- The catalogue asset grew by 0.47 MB compressed and the APK by 0.43 MB, still inside the size
  targets; the database itself is 82.95 MB, inside the 100 MB target.

## 9. Reproduction

```
python3 scripts/fetch_curated_catalogue.py      # cached MusicBrainz acquisition
python3 scripts/fetch_composer_portraits.py     # Wikidata/Commons portraits
python3 scripts/build_curated_bundle.py --snapshot <id> --retrieved-at <iso8601>
python3 scripts/check_curated_catalogue.py --write-pin
python3 scripts/check_curated_composers.py --report <path>
```

## 10. Composer table

| # | Composer | Period | MBID | MusicBrainz name | Born | Died | Area | Works | Portrait |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | Aaron Copland | Modernism and 20th Century | `aad3af83-5b59-4b86-a569-1a8409149b09` | Aaron Copland | 1900-11-14 | 1990-12-02 | United States | 401 | yes |
| 2 | Alfred Schnittke | Modernism and 20th Century | `2382cbc9-dd4e-4fc8-a92e-5391f70bd3b2` | Альфред Гарриевич Шнитке | 1934-11-24 | 1998-08-03 | Soviet Union | 509 | yes |
| 3 | Amy Beach | Modernism and 20th Century | `2b7d0667-95d0-4004-930a-dcac2338a631` | Amy Beach | 1867-09-05 | 1944-12-27 | United States | 231 | yes |
| 4 | Aram Khachaturian | Modernism and 20th Century | `fa25cd1f-beeb-4718-b4bb-d3da4f53539f` | Արամ Խաչատրյան | 1903-06-06 | 1978-05-01 | Soviet Union | 444 | yes |
| 5 | Béla Bartók | Modernism and 20th Century | `fd14da1b-3c2d-4cc8-9ca6-fc8c62ce6988` | Bartók Béla | 1881-03-25 | 1945-09-26 | Hungary | 1113 | yes |
| 6 | Charles Ives | Modernism and 20th Century | `eb87b85e-857d-4c11-8aa9-4c55f3b54880` | Charles Ives | 1874-10-20 | 1954-05-19 | United States | 431 | yes |
| 7 | Dmitri Kabalevsky | Modernism and 20th Century | `96c39679-7de4-48d1-a9ea-d8840296bb73` | Дмитрий Борисович Кабалевский | 1904-12-30 | 1987-02-14 | Soviet Union | 273 | yes |
| 8 | Dmitri Shostakovich | Modernism and 20th Century | `519dd32e-8f30-4380-8826-7aa99169e1bb` | Дмитрий Дмитриевич Шостакович | 1906-09-25 | 1975-08-09 | Russia | 1352 | yes |
| 9 | Federico Mompou | Modernism and 20th Century | `dfdae2ad-92b8-4409-9b62-3f7aca5b0606` | Frederic Mompou | 1893-04-16 | 1987-06-30 | Spain | 193 | no |
| 10 | Florence Price | Modernism and 20th Century | `b8f27069-283c-4a2d-979a-7ee9e0b49c75` | Florence Price | 1887-04-09 | 1953-06-03 | United States | 220 | yes |
| 11 | Francis Poulenc | Modernism and 20th Century | `5e1ef22b-310a-46ad-885b-4897b8c9c85a` | Francis Poulenc | 1899-01-07 | 1963-01-30 | France | 767 | yes |
| 12 | György Ligeti | Modernism and 20th Century | `da5e774b-026a-4117-82a4-11d246c05a8b` | György Ligeti | 1923-05-28 | 2006-06-12 | Hungary | 364 | yes |
| 13 | Heitor Villa-Lobos | Modernism and 20th Century | `a8dbf22f-9788-4cf6-a0df-c9244384f295` | Heitor Villa‐Lobos | 1887-03-05 | 1959-11-17 | Brazil | 899 | yes |
| 14 | Igor Stravinsky | Modernism and 20th Century | `c278de2c-9696-4fdf-a919-0781cd945e2c` | Игорь Фёдорович Стравинский | 1882-06-17 | 1971-04-06 | Russia | 992 | yes |
| 15 | Lili Boulanger | Modernism and 20th Century | `ef8694eb-09d9-4695-8eee-1c2717564a37` | Lili Boulanger | 1893-08-21 | 1918-03-15 | France | 50 | yes |
| 16 | Nikolai Kapustin | Modernism and 20th Century | `642d73bc-cb3f-496e-94c0-70ae5a90cfb6` | Николaй Кaпустин | 1937-11-22 | 2020-07-02 | Ukraine | 301 | no |
| 17 | Olivier Messiaen | Modernism and 20th Century | `c6e5c5f4-984e-432a-87b8-b6afa288bca1` | Olivier Messiaen | 1908-12-10 | 1992-04-27 | France | 358 | yes |
| 18 | Samuel Barber | Modernism and 20th Century | `74ed34ce-ee95-44e9-a87d-4d2d5056c24a` | Samuel Barber | 1910-03-09 | 1981-01-23 | United States | 228 | yes |
| 19 | Sergei Prokofiev | Modernism and 20th Century | `0e43fe9d-c472-4b62-be9e-55f971a023e1` | Сергей Сергеевич Прокофьев | 1891-04-27 | 1953-03-05 | Russia | 1247 | yes |
| 20 | Witold Lutosławski | Modernism and 20th Century | `af4c43d3-c0e0-421e-ac64-000329af0435` | Witold Lutosławski | 1913-01-25 | 1994-02-07 | Poland | 239 | yes |
| 21 | Alexander Glazunov | Impressionism and Turn of the Century | `5a0988a4-695c-4bff-bc68-4f312427495e` | Александр Константинович Глазунов | 1865-08-10 | 1936-03-21 | Russia | 469 | yes |
| 22 | Charles-Valentin Alkan | Impressionism and Turn of the Century | `62000bf9-9919-4dfb-9929-15f013fca57b` | Charles‐Valentin Alkan | 1813-11-30 | 1888-03-29 | France | 363 | yes |
| 23 | Claude Debussy | Impressionism and Turn of the Century | `be50643c-0377-4968-b48c-47e06b2e2a3b` | Claude Debussy | 1862-08-22 | 1918-03-25 | France | 765 | yes |
| 24 | Enrique Granados | Impressionism and Turn of the Century | `e378c6b3-7d74-48b5-ab04-9aac0df7562c` | Enrique Granados | 1867-07-27 | 1916-03-24 | Spain | 341 | yes |
| 25 | Erik Satie | Impressionism and Turn of the Century | `e1d521ea-5b97-4981-987c-ba988b2a87d7` | Erik Satie | 1866-05-17 | 1925-07-01 | France | 575 | yes |
| 26 | Ferruccio Busoni | Impressionism and Turn of the Century | `cab67e98-340d-424e-baf1-b127902c200b` | Ferruccio Busoni | 1866-04-01 | 1924-07-27 | Italy | 502 | yes |
| 27 | Isaac Albéniz | Impressionism and Turn of the Century | `0a46cf2a-61bd-447d-b8fd-a2b32eb20282` | Isaac Albéniz | 1860-05-29 | 1909-05-18 | Spain | 285 | yes |
| 28 | Leopold Godowsky | Impressionism and Turn of the Century | `f5b8d14c-3adb-4cd3-aa97-140a557c7302` | Leopold Godowsky | 1870-02-13 | 1938-11-21 | Poland | 235 | yes |
| 29 | Manuel de Falla | Impressionism and Turn of the Century | `17268036-f51c-427c-a8a2-241fac69d39f` | Manuel de Falla | 1876-11-23 | 1946-11-14 | Spain | 238 | yes |
| 30 | Maurice Ravel | Impressionism and Turn of the Century | `6fdd3b3e-1ea6-4da9-8d6f-8f8de01c133a` | Maurice Ravel | 1875-03-07 | 1937-12-28 | France | 409 | yes |
| 31 | Alexander Scriabin | Romantic | `a4eba7b5-aceb-4acf-b297-3c0a3cd42757` | Александр Николаевич Скрябин | 1872-01-06 | 1915-04-27 | Russia | 398 | yes |
| 32 | Antonín Dvořák | Romantic | `819eaeb2-8dd8-48a5-ad07-0bcd137985ef` | Antonín Dvořák | 1841-09-08 | 1904-05-01 | Czechia | 991 | yes |
| 33 | Bedřich Smetana | Romantic | `6eb5695e-cf7b-4b94-b441-a09901127ef9` | Bedřich Smetana | 1824-03-02 | 1884-05-12 | Czechia | 259 | yes |
| 34 | Camille Saint-Saëns | Romantic | `4137c070-15b2-4d00-a9f0-3517d02a9ba8` | Camille Saint‐Saëns | 1835-10-09 | 1921-12-16 | France | 942 | yes |
| 35 | Clara Schumann | Romantic | `36df8e64-6ec6-4342-9045-e962ab9effb3` | Clara Schumann | 1819-09-13 | 1896-05-20 | Germany | 153 | yes |
| 36 | César Franck | Romantic | `69802473-e361-4e15-bbd8-53fe83cd1587` | César Franck | 1822-12-10 | 1890-11-08 | France | 515 | yes |
| 37 | Edvard Grieg | Romantic | `013c8e5b-d72a-4cd3-8dee-6c64d6125823` | Edvard Grieg | 1843-06-15 | 1907-09-04 | Norway | 1027 | yes |
| 38 | Fanny Mendelssohn | Romantic | `cfb00fff-8895-484a-b459-f050d70abe2c` | Fanny Mendelssohn | 1805-11-14 | 1847-05-14 | Germany | 204 | yes |
| 39 | Felix Mendelssohn | Romantic | `0e85eb79-1c05-44ba-827c-7b259a3d941a` | Felix Mendelssohn | 1809-02-03 | 1847-11-04 | Germany | 1289 | yes |
| 40 | Franz Liszt | Romantic | `2cd475bb-1abd-40c4-9904-6d4b691c752c` | Franz Liszt | 1811-10-22 | 1886-07-31 | Hungary | 1677 | yes |
| 41 | Frédéric Chopin | Romantic | `09ff1fe8-d61c-4b98-bb82-18487c74d7b7` | Fryderyk Chopin | 1810-02-22 | 1849-10-17 | Poland | 564 | yes |
| 42 | Gabriel Fauré | Romantic | `fa19a8b6-e7f4-40d4-af15-7a7c41ac7d8f` | Gabriel Fauré | 1845-05-12 | 1924-11-04 | France | 437 | yes |
| 43 | Johannes Brahms | Romantic | `c70d12a2-24fe-4f83-a6e6-57d84f8efb51` | Johannes Brahms | 1833-05-07 | 1897-04-03 | Germany | 1645 | yes |
| 44 | Mily Balakirev | Romantic | `482dc0a4-0c39-40dc-9d6d-ca250a5ef833` | Милий Алексеевич Балакирев | 1837-01-02 | 1910-05-29 | Russia | 137 | yes |
| 45 | Modest Mussorgsky | Romantic | `c1380b12-3909-47d8-a5fd-d20e76123310` | Модест Петрович Мусоргский | 1839-03-21 | 1881-03-28 | Russia | 431 | yes |
| 46 | Nikolai Medtner | Romantic | `8c806f4e-850e-4bdc-bc80-82d86dd3227d` | Николай Карлович Метнер | 1880-01-05 | 1951-11-13 | Russia | 364 | yes |
| 47 | Pyotr Ilyich Tchaikovsky | Romantic | `9ddd7abc-9e1b-471d-8031-583bc6bc8be9` | Пётр Ильич Чайковский | 1840-05-07 | 1893-11-06 | Russia | 1497 | yes |
| 48 | Robert Schumann | Romantic | `3cd3882c-00f8-4362-a0c2-ad89ed248533` | Robert Schumann | 1810-06-08 | 1856-07-29 | Germany | 1497 | yes |
| 49 | Sergei Bortkiewicz | Romantic | `436bc3c4-c66b-4bf2-bed0-8d826e86baed` | Сергей Борткевич | 1877-02-28 | 1952-10-25 | Ukraine | 280 | yes |
| 50 | Sergei Rachmaninoff | Romantic | `44b16e44-da77-4580-b851-0d765904573e` | Сергей Васильевич Рахманинов | 1873-04-01 | 1943-03-28 | Russia | 597 | yes |
| 51 | Alexandre Desplat | Contemporary and Neoclassical | `391846f7-f09f-470c-b188-c16b3a2022e4` | Alexandre Desplat | 1961-08-23 | — | France | 1464 | yes |
| 52 | Dustin O'Halloran | Contemporary and Neoclassical | `40c9866d-ae1b-4445-9542-bcc4d5ab9d9e` | Dustin O’Halloran | 1971-09-08 | — | United States | 22 | yes |
| 53 | Fabrizio Paterlini | Contemporary and Neoclassical | `066160ce-d1fe-4e93-a446-2f72f15a580b` | Fabrizio Paterlini | 1973-02-22 | — | Italy | 15 | no |
| 54 | Federico Albanese | Contemporary and Neoclassical | `ec046e44-a52d-41bc-b83a-9ec4ade74e06` | Federico Albanese | 1982 | — | Germany | 1 | yes |
| 55 | George Winston | Contemporary and Neoclassical | `a6b93c3c-88bc-431c-a46c-155dee9371aa` | George Winston | 1949-12-26 | 2023-06-04 | United States | 36 | yes |
| 56 | Hania Rani | Contemporary and Neoclassical | `59be490d-21e4-44d4-8cf2-939c8fbca25f` | Hania Rani | 1990-09-05 | — | Poland | 41 | yes |
| 57 | Hans Zimmer | Contemporary and Neoclassical | `e6de1f3b-6484-491c-88dd-6d619f142abc` | Hans Zimmer | 1957-09-12 | — | United States | 2246 | yes |
| 58 | Joe Hisaishi | Contemporary and Neoclassical | `44c64a30-1d58-49c5-b314-6e02fba49526` | 久石譲 | 1950-12-06 | — | Japan | 510 | yes |
| 59 | Joep Beving | Contemporary and Neoclassical | `26eaac94-68f0-482c-9479-931190092457` | Joep Beving | 1976-01-09 | — | Netherlands | 30 | yes |
| 60 | John Williams | Contemporary and Neoclassical | `53b106e7-0cc6-42cc-ac95-ed8d30a3a98e` | John Williams | 1932-02-08 | — | United States | 2420 | yes |
| 61 | Ludovico Einaudi | Contemporary and Neoclassical | `fa34b363-79df-434f-a5b8-be4e6898543f` | Ludovico Einaudi | 1955-11-23 | — | Italy | 169 | yes |
| 62 | Max Richter | Contemporary and Neoclassical | `509f20b2-5df3-4aec-9bbc-002131fb3f99` | Max Richter | 1966-03-22 | — | United Kingdom | 670 | yes |
| 63 | Michael Nyman | Contemporary and Neoclassical | `c3161cf7-cab1-4409-9b1f-876561dd7716` | Michael Nyman | 1944-03-23 | — | United Kingdom | 543 | yes |
| 64 | Nils Frahm | Contemporary and Neoclassical | `d03a54bc-6e07-4c04-a8d4-7fbf2bd07a01` | Nils Frahm | 1982-09-20 | — | Germany | 56 | no |
| 65 | Philip Glass | Contemporary and Neoclassical | `5ae54dee-4dba-49c0-802a-a3b3b3adfe9b` | Philip Glass | 1937-01-31 | — | United States | 1327 | yes |
| 66 | Ryuichi Sakamoto | Contemporary and Neoclassical | `a7f7df4a-77d8-4f12-8acd-5c60c93f4de8` | 坂本龍一 | 1952-01-17 | 2023-03-28 | Japan | 464 | yes |
| 67 | Thomas Newman | Contemporary and Neoclassical | `348f3a5f-5112-4d72-b33b-11c60b4f9af2` | Thomas Newman | 1955-10-20 | — | United States | 1438 | yes |
| 68 | Yann Tiersen | Contemporary and Neoclassical | `12d432a3-feb0-49b1-a107-d20751880764` | Yann Tiersen | 1970-06-23 | — | France | 159 | yes |
| 69 | Yiruma | Contemporary and Neoclassical | `841db5c8-7072-4b89-9bdb-0a0bd0e9d357` | Yiruma | 1978-02-15 | — | South Korea | 65 | yes |
| 70 | Ólafur Arnalds | Contemporary and Neoclassical | `6655955b-1c1e-4bcb-84e4-81bcd9efab30` | Ólafur Arnalds | 1986-11-03 | — | Iceland | 67 | yes |
| 71 | Antonio Diabelli | Classical | `6adee352-9049-45ac-87c5-abaaa2697555` | Anton Diabelli | 1781-09-06 | 1858-04-07 | Austria | 86 | yes |
| 72 | Carl Czerny | Classical | `fb1c27b3-a54c-4c23-b554-9e989a955b39` | Carl Czerny | 1791-02-21 | 1857-07-15 | Austria | 680 | yes |
| 73 | Franz Schubert | Classical | `f91e3a88-24ee-4563-8963-fab73d2765ed` | Franz Schubert | 1797-01-31 | 1828-11-19 | Austria | 2511 | yes |
| 74 | Jan Ladislav Dussek | Classical | `489c293d-c9bc-4e6a-83d7-660984370cbf` | Jan Ladislav Dusík | 1760-02-12 | 1812-03-20 | Czechia | 243 | yes |
| 75 | Johann Nepomuk Hummel | Classical | `f7ef501b-2bc0-4083-ac52-3518255883a2` | Johann Nepomuk Hummel | 1778-11-14 | 1837-10-17 | Austria | 412 | yes |
| 76 | Joseph Haydn | Classical | `c130b0fb-5dce-449d-9f40-1437f889f7fe` | Joseph Haydn | 1732-03-31 | 1809-05-31 | Austria | 3790 | yes |
| 77 | Leopold Koželuh | Classical | `b2c93742-b037-4316-9eb4-0e2a9ceb3408` | Leopold Koželuh | 1747-06-26 | 1818-05-07 | Czechia | 405 | yes |
| 78 | Ludwig van Beethoven | Classical | `1f9df192-a621-4f54-8850-2c5373b7eac9` | Ludwig van Beethoven | 1770-12-17 | 1827-03-26 | Germany | 2493 | yes |
| 79 | Muzio Clementi | Classical | `25f46ed2-ac8a-4428-ad09-5a3fa5162086` | Muzio Clementi | 1752-01-24 | 1832-03-10 | England | 427 | yes |
| 80 | Wolfgang Amadeus Mozart | Classical | `b972f589-fb0e-474e-b64a-803b0364fa75` | Wolfgang Amadeus Mozart | 1756-01-27 | 1791-12-05 | Austria | 4667 | yes |
| 81 | Antonio Soler | Baroque | `bc94f2e1-e6e8-4fce-a767-8c98e910fa3a` | Padre Antonio Soler | 1729-12-03 | 1783-12-20 | Spain | 303 | no |
| 82 | Carl Philipp Emanuel Bach | Baroque | `f6486fc7-90ef-48ad-8ca3-905af1354afe` | Carl Philipp Emanuel Bach | 1714-03-08 | 1788-12-14 | Germany | 2088 | yes |
| 83 | Dieterich Buxtehude | Baroque | `f106fb52-0b54-4135-bdfd-9ccfd7e320cb` | Dieterich Buxtehude | 1637 | 1707-05-09 | Germany | 852 | yes |
| 84 | Domenico Scarlatti | Baroque | `95c7a1d1-5cfd-41d5-99f9-0611262de8e1` | Domenico Scarlatti | 1685-10-26 | 1757-07-23 | Italy | 726 | yes |
| 85 | François Couperin | Baroque | `86523090-6085-42c1-80b7-772f1bc80472` | François Couperin | 1668-11-10 | 1733-09-11 | France | 679 | yes |
| 86 | Georg Philipp Telemann | Baroque | `8f831f50-e409-47c3-8598-71a61bc8cfb3` | Georg Philipp Telemann | 1681-03-14 | 1767-06-25 | Germany | 5198 | yes |
| 87 | George Frideric Handel | Baroque | `27870d47-bb98-42d1-bf2b-c7e972e6befc` | George Frideric Handel | 1685-02-23 | 1759-04-14 | United Kingdom | 5247 | yes |
| 88 | Henry Purcell | Baroque | `ddea5540-2c7d-4266-8507-b367c2635d35` | Henry Purcell | 1659-09-10 | 1695-11-21 | United Kingdom | 1488 | yes |
| 89 | Jean-Philippe Rameau | Baroque | `b29a3b55-785c-4072-9daf-0153cac864b6` | Jean‐Philippe Rameau | 1683-09-25 | 1764-09-12 | France | 1270 | yes |
| 90 | Johann Sebastian Bach | Baroque | `24f1766e-9635-4d58-a4d4-9413f9f98a4c` | Johann Sebastian Bach | 1685-03-21 | 1750-07-28 | Germany | 6319 | yes |
| 91 | Duke Ellington | Ragtime, Jazz and American Music | `3af06bc4-68ad-4cae-bb7a-7eeeb45e411f` | Duke Ellington | 1899-04-29 | 1974-05-24 | United States | 473 | yes |
| 92 | Eubie Blake | Ragtime, Jazz and American Music | `bdbed61b-6a7e-41b2-b9ba-2c42c65128a9` | Eubie Blake | 1887-02-07 | 1983-02-12 | United States | 28 | yes |
| 93 | Fats Waller | Ragtime, Jazz and American Music | `569fc5bf-bcb6-4bc5-9a00-bd0d258e34f1` | Fats Waller | 1904-05-21 | 1943-12-15 | United States | 70 | yes |
| 94 | George Gershwin | Ragtime, Jazz and American Music | `65744963-191a-44ef-a3c7-b693a808a158` | George Gershwin | 1898-09-26 | 1937-07-11 | United States | 466 | yes |
| 95 | James Scott | Ragtime, Jazz and American Music | `13074585-c892-4e07-966d-471efa553e75` | James Scott | 1886-02-12 | 1938-08-30 | United States | 38 | yes |
| 96 | Jelly Roll Morton | Ragtime, Jazz and American Music | `3d094919-071f-4070-95dc-e1f350e4a5f3` | Jelly Roll Morton | 1885-10-20 | 1941-07-10 | United States | 84 | yes |
| 97 | Joseph Lamb | Ragtime, Jazz and American Music | `cf418975-0ac2-4158-8404-ec5594816847` | Joseph F. Lamb | 1887-12-06 | 1960-09-03 | United States | 16 | yes |
| 98 | Scott Joplin | Ragtime, Jazz and American Music | `aec8a328-d2e8-4780-b2ea-318c7f8d6f75` | Scott Joplin | 1868-11-24 | 1917-04-01 | United States | 102 | yes |
| 99 | William Bolcom | Ragtime, Jazz and American Music | `a74a8341-2e42-4914-a0b5-26f63b9ee58b` | William Bolcom | 1938-05-26 | — | United States | 304 | yes |
| 100 | Zez Confrey | Ragtime, Jazz and American Music | `29fa57fe-26de-4249-9e85-5d41f760b252` | Zez Confrey | 1895-04-03 | 1971-11-22 | United States | 43 | yes |
