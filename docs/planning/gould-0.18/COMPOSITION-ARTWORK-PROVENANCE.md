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
| `11e7e520-f430-306c-90b8-183cbf3cc761.webp` | `11e7e520-f430-306c-90b8-183cbf3cc761`<br>`d754d820-2036-39f6-9fd5-636cda85b3b2` | Sonata for Piano no. 14 in C-sharp minor, op. 27 no. 2 'Moonlight' — Beethoven, Sonata op. 27 no. 2, first edition title page (1802) | Ludwig van Beethoven | Public domain | 1024×718, 77,116 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Beethoven_Piano_Sonata_14_-_title_page_1802.jpg) |
| `199790bc-a069-36ea-ace3-400dff7a2fc1.webp` | `8d331505-4d88-39ae-81c7-bec5da77af96` | Suite bergamasque: Clair de lune — Debussy, Clair de lune, first edition (1905), page 1 | Claude Debussy | Public domain | 845×1024, 67,838 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Clair_de_lune_(Debussy)_-_first_edition,_1905.jpg) |
| `1e14127f-0686-3b29-b56f-501044d019b3.webp` | `1e14127f-0686-3b29-b56f-501044d019b3` | Nocturne no. 2 in E-flat major, op. 9 no. 2 — Chopin, Nocturne op. 9 no. 2, opening bars | Frédéric Chopin (music); engraving by Wikimedia Commons user RoodyAlien | Public domain | 1024×316, 22,276 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Nocturne_in_E_flat_major,_Op._9,_No._2_-_first_bars.png) |
| `44933da0-ec90-3545-9b1b-7cb7812889bf.webp` | `44933da0-ec90-3545-9b1b-7cb7812889bf` | The Well-Tempered Clavier, Book I: Prelude no. 1 in C major, BWV 846 — Bach, Das Wohltemperierte Klavier I, Prelude BWV 846, autograph | Johann Sebastian Bach | Public domain | 648×1024, 79,930 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Bach-wtc1-prelude1-ms.jpg) |
| `aced4197-c0f2-3964-b0b3-d71288bf5b20.webp` | `aced4197-c0f2-3964-b0b3-d71288bf5b20` | Bagatelle for Piano in A minor, WoO 59 (Für Elise) — Beethoven, Für Elise, first edition (1867) | Ludwig van Beethoven/Ludwig Nohl | Public domain | 572×658, 58,634 B | [Commons file page](https://commons.wikimedia.org/wiki/File:Beethoven_WoO_59_Erstausgabe.png) |

Totals: 6 assets mapped to 7 canonical work ids (every asset is referenced). The other 96,417 of
the 96,424 bundled work entities keep the neutral placeholder, and duplicate catalogue ids always
share one identity rather than duplicating bytes.
