package com.opus.piano.data.catalogue

/**
 * Owner-curated default composer order for Library → All.
 *
 * Identity is the canonical MusicBrainz composer MBID already shipped in
 * `catalogue/classical-composers.json`, never a display name: the catalogue contains works whose
 * titles collide with composer names, and two different composers can share a name. Names are kept
 * only for documentation and for the regression test that proves the identifiers still match the
 * reviewed selection.
 *
 * This list only decides ordering. It never filters the catalogue, so all 100 composers and all of
 * their works stay installed, searchable and paginated exactly as before.
 */
internal object CuratedDefaults {
    val composers: List<Pair<String, String>> = listOf(
        "Johann Sebastian Bach" to "24f1766e-9635-4d58-a4d4-9413f9f98a4c",
        "Ludwig van Beethoven" to "1f9df192-a621-4f54-8850-2c5373b7eac9",
        "Frédéric Chopin" to "09ff1fe8-d61c-4b98-bb82-18487c74d7b7",
        "Wolfgang Amadeus Mozart" to "b972f589-fb0e-474e-b64a-803b0364fa75",
        "Franz Liszt" to "2cd475bb-1abd-40c4-9904-6d4b691c752c",
        "Claude Debussy" to "be50643c-0377-4968-b48c-47e06b2e2a3b",
        "Sergei Rachmaninoff" to "44b16e44-da77-4580-b851-0d765904573e",
        "Joseph Haydn" to "c130b0fb-5dce-449d-9f40-1437f889f7fe",
        "Franz Schubert" to "f91e3a88-24ee-4563-8963-fab73d2765ed",
        "Robert Schumann" to "3cd3882c-00f8-4362-a0c2-ad89ed248533",
        "Johannes Brahms" to "c70d12a2-24fe-4f83-a6e6-57d84f8efb51",
        "Maurice Ravel" to "6fdd3b3e-1ea6-4da9-8d6f-8f8de01c133a",
        "Pyotr Ilyich Tchaikovsky" to "9ddd7abc-9e1b-471d-8031-583bc6bc8be9",
        "Sergei Prokofiev" to "0e43fe9d-c472-4b62-be9e-55f971a023e1",
        "Erik Satie" to "e1d521ea-5b97-4981-987c-ba988b2a87d7",
        "George Frideric Handel" to "27870d47-bb98-42d1-bf2b-c7e972e6befc",
        "Edvard Grieg" to "013c8e5b-d72a-4cd3-8dee-6c64d6125823",
        "Alexander Scriabin" to "a4eba7b5-aceb-4acf-b297-3c0a3cd42757",
        "Béla Bartók" to "fd14da1b-3c2d-4cc8-9ca6-fc8c62ce6988",
        "Scott Joplin" to "aec8a328-d2e8-4780-b2ea-318c7f8d6f75",
        "Domenico Scarlatti" to "95c7a1d1-5cfd-41d5-99f9-0611262de8e1",
        "Modest Mussorgsky" to "c1380b12-3909-47d8-a5fd-d20e76123310",
        "Philip Glass" to "5ae54dee-4dba-49c0-802a-a3b3b3adfe9b",
        // Canonical identity correction: the catalogue ships "Dmitri Shostakovich"; there is no
        // "Sergei Shostakovich" entity anywhere and none is created here.
        "Dmitri Shostakovich" to "519dd32e-8f30-4380-8826-7aa99169e1bb",
        "Ludovico Einaudi" to "fa34b363-79df-434f-a5b8-be4e6898543f",
    )

    /** Canonical MBIDs in the exact display order; the only value the query layer binds. */
    val ids: List<String> = composers.map { it.second }

    fun rankOf(id: String): Int? = ids.indexOf(id).takeIf { it >= 0 }
}
