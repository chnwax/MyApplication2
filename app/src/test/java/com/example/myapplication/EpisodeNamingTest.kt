package com.example.myapplication

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Przypadki wzięte 1:1 z biblioteki na serwerze (428 plików, 25 serii) —
 * po jednym na każdą kombinację nazewnictwa, jaka tam występuje.
 *
 * Zasada: tekst przed numerem odcinka to nazwa serii i idzie do kosza,
 * tekst po numerze to tytuł odcinka i zostaje. Gdy tytułu nie ma — „Odcinek N".
 */
class EpisodeNamingTest {

    private fun name(file: String, series: String? = null, index: Int? = null) =
        prettyEpisodeName(file, series, index)

    // ── Wzorzec 1: "S01E02-Tytuł [CRC].mkv" ──────────────────────────────────

    @Test fun `tag sezonu sklejony z tytulem`() = assertEquals(
        "Curiosity, Shushu, Undress",
        name("S01E02-Curiosity, Shushu, Undress [31356291].mkv", "Chained Soldier", 1)
    )

    @Test fun `tytul wersalikami z apostrofem`() = assertEquals(
        "WHAT'S YOUR NAME",
        name("S01E01-WHAT'S YOUR NAME [C2287287].mkv", "Love of Kill", 0)
    )

    @Test fun `znacznik wersji V2 nie jest czescia tytulu`() = assertEquals(
        "Jobless Reincarnation",
        name("S01E01-Jobless Reincarnation V2 [911C3607].mkv", "Mushoku Tensei", 0)
    )

    @Test fun `odcinek zero to specjal, nie brak numeru`() = assertEquals(
        "Guardian Fitz",
        name("S02E00-Guardian Fitz [F94A097E].mkv", "Mushoku Tensei", 24)
    )

    // ── Wzorzec 2: kropki + ogon wydania, bez tytułu ─────────────────────────

    @Test fun `kropkowana nazwa bez tytulu odcinka`() = assertEquals(
        "Odcinek 1",
        name("Chained.Soldier.S02E01.1080p.ADN.WEB-DL.DUAL.AAC2.0.H.264-VARYG.mkv", "Chained Soldier", 12)
    )

    @Test fun `kropkowana nazwa z AV1 i HDR`() = assertEquals(
        "Odcinek 1",
        name("Love.Through.a.Prism.S01E01.1080p.NF.WEB-DL.MULTi.Opus5.1.AV1.HDR10P-Trix.mkv", "Love Through a Prism", 0)
    )

    // ── Wzorzec 3: kropki + tytuł odcinka ────────────────────────────────────

    @Test fun `kropkowana nazwa z tytulem`() = assertEquals(
        "Contract and Payment",
        name("Classroom.of.the.Elite.S04E02.Contract.and.Payment.1080p.CR.WEB-DL.DUAL.AAC2.0.H.264-VARYG.mkv", "Classroom of the Elite", 41)
    )

    @Test fun `tytul z MSubs w ogonie`() = assertEquals(
        "My First",
        name("MARRIAGETOXIN.S01E03.My.First.1080p.CR.WEB-DL.DUAL.AAC2.0.H.264.MSubs-ToonsHub.mkv", "Marriagetoxin", 2)
    )

    @Test fun `tytul specjalu powtarzajacy nazwe serii zostaje`() = assertEquals(
        "Wistoria Wand and Sword Special Episode",
        name("Wistoria.Wand.and.Sword.S02E00.Wistoria.Wand.and.Sword.Special.Episode.1080p.CR.WEB-DL.AAC2.0.H.264-VARYG.mkv", "Wistoria: Wand and Sword", 12)
    )

    // ── Wzorzec 4: "[Grupa]Nazwa_-_01_(tagi)" ────────────────────────────────

    @Test fun `grupa DB z podkresleniami`() = assertEquals(
        "Odcinek 1",
        name("[DB]Made in Abyss_-_01_(Dual Audio_10bit_BD1080p_x265).mkv", "Made in Abyss", 0)
    )

    @Test fun `japonski tytul serii nie wchodzi do wiersza`() = assertEquals(
        "Odcinek 1",
        name("[DB]Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e_-_01_(Dual Audio_10bit_BD1080p_x265).mkv", "Classroom of the Elite", 0)
    )

    @Test fun `nazwa serii inna niz katalog`() = assertEquals(
        "Odcinek 1",
        name("[DB]Tongari Boushi no Atelier_-_01_(Dual Audio_10bit_1080p_x265).mkv", "Witch Hat Atelier", 0)
    )

    @Test fun `grupa w nawiasie i myslnik przed numerem`() = assertEquals(
        "Odcinek 1",
        name("[Anime Time] Dorohedoro - 01.mkv", "Dorohedoro", 0)
    )

    @Test fun `numer sezonu w nazwie serii przed tagiem`() = assertEquals(
        "Odcinek 1",
        name("[Ironclad] Dorohedoro 2 - S02E01 [WEB.1080p.HEVC].mkv", "Dorohedoro", 12)
    )

    @Test fun `polamane nawiasy nie robia sie tytulem`() = assertEquals(
        "Odcinek 3",
        name("[DKB] Nippon Sangoku - S01E03 [1080p][HEVC x265 10bit]Dual-Audio][Multi-Subs][2CFFDFF0].mkv", "Nippon Sangoku", 2)
    )

    @Test fun `czysta nazwa z myslnikiem`() = assertEquals(
        "Odcinek 1",
        name("Death Parade - 01.mkv", "Death Parade", 0)
    )

    // ── Wzorzec 5: numer porządkowy z przodu ─────────────────────────────────

    @Test fun `numer porzadkowy i brak spacji przed myslnikiem`() = assertEquals(
        "Odcinek 3",
        name("003_[Sokudo] Pluto- 03 [1080p AV1][dual audio].mkv", "Pluto", 2)
    )

    @Test fun `numer porzadkowy przed tagiem sezonu`() = assertEquals(
        "Odcinek 1",
        name("001_Summer Time Rendering - S01E01 [v2].mkv", "Summer Time Rendering", 0)
    )

    // ── Wzorzec 6: filmy i specjale bez numeru ───────────────────────────────

    @Test fun `film bez numeru pokazuje swoja nazwe`() = assertEquals(
        "Made in Abyss Movie Fukaki Tamashii no Reimei",
        name("Made in Abyss Movie Fukaki Tamashii no Reimei.mkv", "Made in Abyss Movie Fukaki Tamashii no Reimei", 0)
    )

    @Test fun `film z rocznikiem i tagami`() = assertEquals(
        "Princess Mononoke",
        name("Princess Mononoke (1997) [1080p x265 HEVC 10bit BluRay Dual Audio AAC 5.1] [Prof].mkv", "Princess Mononoke", 0)
    )

    @Test fun `film z podtytulem po myslniku`() = assertEquals(
        "Childhood's End",
        name("[DB]Tengen Toppa Gurren Lagann Movie - Childhood's End (2008).mkv", "Tengen Toppa Gurren Lagann Movie", 0)
    )

    @Test fun `film gdzie nazwa serii to prefiks tytulu`() = assertEquals(
        "Ill Be Here Future",
        name("Beyond.the.Boundary.Ill.Be.Here.Future.2015.REPACK.1080p.BluRay.Opus5.1.x265-Flugel.mkv", "Beyond the Boundary - Future", 0)
    )

    @Test fun `film w nawiasach zostawia sama nazwe`() = assertEquals(
        "Bubble",
        name("[Judas] Bubble (2022) [1080p][HEVC x265 10bit][Dual-Audio][Multi-Subs].mkv", "Bubble", 0)
    )

    // ── Tytuły z myślnikiem w środku ─────────────────────────────────────────

    @Test fun `myslnik wewnatrz tytulu zostaje`() = assertEquals(
        "FateStay Night Heaven's Feel I - Presage Flower",
        name("FateStay Night - S00E06 - FateStay Night Heaven's Feel I - Presage Flower.mkv", "FateStay Night Heaven's Feel", 0)
    )

    @Test fun `tytul po dwoch myslnikach`() = assertEquals(
        "Opening Act",
        name("FateStay Night - S01E03 - Opening Act.mkv", "Fate Stay Night", 2)
    )

    @Test fun `ampersand w tytule`() = assertEquals(
        "Order & Watcher",
        name("Wistoria Wand And Sword - S01E03 - Order & Watcher.mkv", "Wistoria: Wand and Sword", 2)
    )

    @Test fun `sam tag sezonu bez tytulu`() = assertEquals(
        "Odcinek 4",
        name("[Judas] Mob Psycho 100 - S02E04.mkv", "Mob Psycho 100", 15)
    )

    // ── Ścieżki z katalogiem sezonu ──────────────────────────────────────────

    @Test fun `katalog sezonu nie wchodzi do nazwy`() = assertEquals(
        "Odcinek 1",
        name("Sezon 2/[DB]Made in Abyss Retsujitsu no Ougonkyou_-_01_(Dual Audio_10bit_BD1080p_x265).mkv", "Made in Abyss", 13)
    )

    // ── Zapasy ───────────────────────────────────────────────────────────────

    @Test fun `nierozpoznana nazwa nie gubi informacji`() = assertEquals(
        "zagadka",
        name("zagadka.mkv", null, null)
    )
}
