# Composition artwork provenance — Gould 0.18.0

Every bundled cover in `app/src/main/assets/catalogue/artwork/` is a scan or manuscript image whose
copyright has expired. Images were taken from Wikimedia Commons, where each file page states the
public-domain status; the recorded SHA-256 is checked by `BundledCompositionArtwork` before a single
byte is decoded, so a swapped or corrupted asset is treated as missing rather than displayed.

The manifest (`manifest.json`, `assetVersion` 1) maps **work entity ids** from the bundled MusicBrainz
catalogue to an asset. Only canonical `composition` entities are mapped: where the catalogue holds
several duplicate MusicBrainz work entities for the same composition, each duplicate is listed
against the same scan. MusicBrainz records arrangements and covers as separate work entities whose
disambiguation names the derivative (for example "for guitar, Tárrega", "orch. Stokowski" or
"catch-all for arrangements"); those ids are deliberately **not** mapped, because the first edition
of the piano original does not depict the arrangement. A scan is never attached to a different
composition, an arrangement, a cover version or a composer portrait, and
`CompositionArtworkAssetsTest` fails the build if an arrangement entity is ever mapped.

Images were converted to WebP (quality 72, longest side ≤ 1024 px, metadata stripped) to keep the
APK small. No image was generated, retouched to look historical, or assigned invented provenance.

| Asset | Work ids | Credit | Author | License | Size | Source |
| --- | --- | --- | --- | --- | --- | --- |
| `014afbad-24bf-4607-931b-8330587b7bfe.webp` | `c62b3c0e-fa80-3755-a675-ffd555cbd546` | Gymnopédie Nº 1 — Satie, Gymnopédie no. 1, autograph manuscript | Erik Satie | Public domain | 825×1024, 64,136 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Gymnop%C3%A9die_1_d%27Erik_Satie,_autographe.jpg) |
| `06213b1a-2f3b-3414-8249-76851159f4d9.webp` | `06213b1a-2f3b-3414-8249-76851159f4d9` | Bolero in A minor, op. 19 — Chopin, first German edition title page (Leipzig: Peters, 1834) | Frédéric Chopin | Public domain | 854×1024, 62,564 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Chopin_%E2%80%93_Bolero_Op._19_%28First_German_Edition%2C_Title_Page%29.png) |
| `11e7e520-f430-306c-90b8-183cbf3cc761.webp` | `11e7e520-f430-306c-90b8-183cbf3cc761`<br>`d754d820-2036-39f6-9fd5-636cda85b3b2` | Sonata for Piano no. 14 in C-sharp minor, op. 27 no. 2 'Moonlight' — Beethoven, Sonata op. 27 no. 2, first edition title page (1802) | Ludwig van Beethoven | Public domain | 1024×718, 77,116 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Beethoven_Piano_Sonata_14_-_title_page_1802.jpg) |
| `199790bc-a069-36ea-ace3-400dff7a2fc1.webp` | `8d331505-4d88-39ae-81c7-bec5da77af96` | Suite bergamasque: Clair de lune — Debussy, Clair de lune, first edition (1905), page 1 | Claude Debussy | Public domain | 845×1024, 67,838 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Clair_de_lune_(Debussy)_-_first_edition,_1905.jpg) |
| `1cc7ad76-726a-35af-921e-301d673cf0e8.webp` | `1cc7ad76-726a-35af-921e-301d673cf0e8` | Piano Concerto no. 26 in D major, K. 537 'Coronation' — Mozart, first edition title page (Offenbach: Johann André, 1794) | Wolfgang Amadeus Mozart | Public domain | 800×1024, 38,738 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Mozart_-_Piano_Concerto_No._26_K._537_-_title_page_of_the_first_edition,_Bibliotheca_Mozartiana.jpg) |
| `1e14127f-0686-3b29-b56f-501044d019b3.webp` | `1e14127f-0686-3b29-b56f-501044d019b3` | Nocturne no. 2 in E-flat major, op. 9 no. 2 — Chopin, Nocturne op. 9 no. 2, opening bars | Frédéric Chopin (music); engraving by Wikimedia Commons user RoodyAlien | Public domain | 1024×316, 22,276 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Nocturne_in_E_flat_major,_Op._9,_No._2_-_first_bars.png) |
| `43ad4521-d89a-3eb0-b474-ece7a28dd242.webp` | `43ad4521-d89a-3eb0-b474-ece7a28dd242` | Ballade no. 4 in F minor, op. 52 — Chopin, autograph manuscript, first page (1842) | Frédéric Chopin | Public domain | 1024×773, 53,792 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Ballade-Op-52-No-4-Chopin.jpeg) |
| `44933da0-ec90-3545-9b1b-7cb7812889bf.webp` | `44933da0-ec90-3545-9b1b-7cb7812889bf` | The Well-Tempered Clavier, Book I: Prelude no. 1 in C major, BWV 846 — Bach, Das Wohltemperierte Klavier I, Prelude BWV 846, autograph | Johann Sebastian Bach | Public domain | 648×1024, 79,930 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Bach-wtc1-prelude1-ms.jpg) |
| `4ecb3381-bc65-3892-860e-ba240239f18e.webp` | `4ecb3381-bc65-3892-860e-ba240239f18e` | Images, Livre 2: Cloches à travers les feuilles — Debussy, autograph manuscript, first page (1907) | Claude Debussy | Public domain | 754×1024, 74,550 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Cloches_%C3%A0_travers_les_feuilles_de_Debussy.jpg) |
| `5c5a1180-3d87-4ad7-be49-9a7f1efc527c.webp` | `5c5a1180-3d87-4ad7-be49-9a7f1efc527c` | Waldszenen, op. 82 — Schumann, first edition cover (Leipzig: Bartholf Senff, 1851) | Robert Schumann | Public domain | 845×1024, 148,252 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Schumann,_Waldscenen,_First_edition.png) |
| `806d7cad-4c1e-3605-b3e6-82068c5bb033.webp` | `806d7cad-4c1e-3605-b3e6-82068c5bb033` | Tarantelle in A-flat major, op. 43 — Chopin, first French edition, opening page (1841) | Frédéric Chopin | Public domain | 791×1024, 41,428 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Chopin_%E2%80%93_Tarantelle_Op._43_%28First_French_Edition%29.jpg) |
| `820e42e0-a3ea-4d23-981b-16e20ccd87e9.webp` | `820e42e0-a3ea-4d23-981b-16e20ccd87e9` | 10 Preludes, op. 23 — Rachmaninoff, first edition cover (Moscow: A. Gutheil, 1904) | Sergei Rachmaninoff | Public domain | 761×1024, 64,506 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Rachmaninoff,_Preludes_Op_23,_First_edition.png) |
| `aced4197-c0f2-3964-b0b3-d71288bf5b20.webp` | `aced4197-c0f2-3964-b0b3-d71288bf5b20` | Bagatelle for Piano in A minor, WoO 59 (Für Elise) — Beethoven, Für Elise, first edition (1867) | Ludwig van Beethoven/Ludwig Nohl | Public domain | 572×658, 58,634 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Beethoven_WoO_59_Erstausgabe.png) |
| `b1fc68bd-e444-40d7-b019-5623cce498dd.webp` | `b1fc68bd-e444-40d7-b019-5623cce498dd` | 13 Preludes, op. 32 — Rachmaninoff, first edition cover (Edition A. Gutheil, 1911) | Sergei Rachmaninoff | Public domain | 737×1024, 118,550 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Rachmaninoff,_Preludes_Op_32,_First_edition.png) |
| `db6b904f-b5ee-4e3c-a172-5aab4aa526e0.webp` | `db6b904f-b5ee-4e3c-a172-5aab4aa526e0` | Petite Suite, L. 65: I. En bateau — Debussy, autograph manuscript for piano four hands (1888–89) | Claude Debussy | Public domain | 773×1024, 59,134 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Petite_suite_de_Debussy_(1).jpg) |
| `edb74458-f902-4c9a-82f0-a808aa5cf0f1.webp` | `edb74458-f902-4c9a-82f0-a808aa5cf0f1` | Allegro de concert in A major, op. 46 — Chopin, first French edition title page (Paris: Schlesinger, 1841) | Frédéric Chopin | Public domain | 784×1024, 25,782 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Chopin_%E2%80%93_Allegro_de_Concert_Op._46_%28First_French_Edition%2C_Title_Page%29.png) |
| `f37059d7-7725-4a49-9c11-39354eac6d81.webp` | `f37059d7-7725-4a49-9c11-39354eac6d81` | Sonata for Piano no. 1 in C minor, op. 4 — Chopin, first edition title page (Vienna: Haslinger, 1851) | Frédéric Chopin | Public domain | 791×1024, 28,960 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Chopin_%E2%80%93_Sonata_Op._4_%28First_Edition%2C_Title_Page%29.jpg) |

Totals: 17 assets mapped to 18 canonical work ids (every asset is referenced). The other 96,406 of
the 96,424 bundled work entities keep the neutral placeholder, and duplicate catalogue ids always
share one identity rather than duplicating bytes.

The 11 assets added in the 0.18.0 artwork expansion (Bolero, Ballade no. 4, Tarantelle, Sonata
no. 1, Allegro de concert, K. 537, both Rachmaninoff Preludes sets, Cloches à travers les feuilles,
Petite Suite and Waldszenen) were each visually inspected in full before inclusion; every one is a
public-domain scan whose pages and licence were checked through the Commons API. Candidates that
could not be tied to a canonical `composition` entity — for example the Chopin Prelude op. 28 no. 4
scan, whose canonical work is absent from the bundle, and the Liszt Hungarian Rhapsody no. 2 first
edition, whose original-piano work is likewise absent — were deliberately not added. Modern
photographs of first editions carrying CC BY-SA licences (the Hammerklavier and K. 475 files) were
also rejected, so the manifest remains exclusively public-domain.
