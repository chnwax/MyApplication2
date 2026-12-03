package com.example.myapplication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dopasowanie nazw folderów do tytułów z MAL — to samo porównanie służy
 * automatycznemu powiązaniu i wyszukiwarce w Zbiorze.
 */
class TitleMatchTest {

    // ── Klucz porównania ─────────────────────────────────────────────────────

    @Test fun `klucz ignoruje wielkosc liter spacje i interpunkcje`() =
        assertEquals("shingekinokyojin", TitleMatch.key("Shingeki no Kyojin!"))

    @Test fun `klucz zdejmuje znaki diakrytyczne`() =
        assertEquals("zolwninjaatakl", TitleMatch.key("Żółw Ninja: Atak Ł"))

    @Test fun `klucz zostawia japonskie znaki`() =
        assertEquals("進撃の巨人", TitleMatch.key("進撃の巨人"))

    // ── Czyszczenie nazwy folderu ────────────────────────────────────────────

    @Test fun `czyszczenie usuwa tagi grup i rok`() =
        assertEquals("Sousou no Frieren", TitleMatch.cleanSeriesName("[SubsPlease] Sousou no Frieren (2023)"))

    @Test fun `czyszczenie zamienia kropki i podkreslenia na spacje`() =
        assertEquals("Shingeki no Kyojin", TitleMatch.cleanSeriesName("Shingeki_no.Kyojin"))

    @Test fun `czyszczenie nie zostawia pustej nazwy`() =
        assertEquals("[Batch]", TitleMatch.cleanSeriesName("[Batch]"))

    // ── Podobieństwo ─────────────────────────────────────────────────────────

    @Test fun `sklejona nazwa folderu to ten sam tytul`() =
        assertEquals(1.0, TitleMatch.similarity("marriagetoxin", "Marriage Toxin"), 0.0)

    @Test fun `film o podobnej nazwie przegrywa z dokladnym tytulem`() {
        val exact = TitleMatch.similarity("One Piece", "One Piece")
        val movie = TitleMatch.similarity("One Piece", "One Piece Film: Red")
        assertTrue(exact > movie)
    }

    @Test fun `obcy tytul ma niskie podobienstwo`() =
        assertTrue(TitleMatch.similarity("Naruto", "Kaguya-sama wa Kokurasetai") < 0.3)

    @Test fun `najlepszy wynik z listy tytulow`() =
        assertEquals(
            1.0,
            TitleMatch.bestSimilarity("Attack on Titan", listOf("Shingeki no Kyojin", "Attack on Titan")),
            0.0
        )
}
