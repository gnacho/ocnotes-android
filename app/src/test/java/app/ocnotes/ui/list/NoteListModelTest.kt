package app.ocnotes.ui.list

import app.ocnotes.testutil.note
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteListModelTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun `plainPreview strips markdown and html`() {
        assertEquals("Exterior Herrero: Marquesina", plainPreview("## Exterior\nHerrero:\n- Marquesina"))
        assertEquals("negrita cursiva", plainPreview("**negrita** *cursiva*"))
        assertEquals("link code", plainPreview("[link](http://u) `code`"))
        assertEquals("", plainPreview("<a href=\"x\"><img src=\"y\"></a>"))
    }

    @Test
    fun `plainPreview drops the first line when it repeats the title`() {
        assertEquals("Dates: 12-15 March", plainPreview("# Trip to Lisbon\n\n**Dates:** 12-15 March", "Trip to Lisbon"))
        assertEquals("Next meeting", plainPreview("Book club\nNext meeting", "book club"))
        assertEquals("", plainPreview("# Only a title\n", "Only a title"))
        // A first line that is not the title stays.
        assertEquals("Groceries Milk", plainPreview("Groceries\nMilk", "Shopping"))
        assertEquals("Groceries Milk", plainPreview("Groceries\nMilk"))
    }

    @Test
    fun `plainPreview reads a markdown table as its cells`() {
        assertEquals(
            "Day Distance Mon 5 km Sat 12 km",
            plainPreview("# Running plan\n\n| Day | Distance |\n|-----|:--------:|\n| Mon | 5 km |\n| Sat | 12 km |\n", "Running plan"),
        )
        // A pipe inside ordinary text is not a table.
        assertEquals("cats | dogs", plainPreview("cats | dogs"))
    }

    @Test
    fun `plainPreview drops task list markers`() {
        assertEquals(
            "Bread Olive oil Tomatoes",
            plainPreview("# Weekend shopping\n\n- [x] Bread\n- [X] Olive oil\n- [ ] Tomatoes\n", "Weekend shopping"),
        )
        assertEquals("Call mum", plainPreview("[ ] Call mum"))
    }

    private fun secs(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atTime(12, 0).atZone(zone).toEpochSecond()

    @Test
    fun `card date is the local calendar day`() {
        assertEquals(LocalDate.of(2026, 6, 20), cardDate(secs(2026, 6, 20), zone))
        assertEquals(LocalDate.of(2026, 12, 14), cardDate(secs(2026, 12, 14), zone))
        val lateUtc = LocalDate.of(2026, 4, 24).atTime(23, 30).atZone(zone).toEpochSecond()
        assertEquals(LocalDate.of(2026, 4, 25), cardDate(lateUtc, ZoneId.of("Europe/Madrid")))
    }

    @Test
    fun `empty list yields no entries`() {
        assertTrue(buildNoteList(emptyList(), nowMillis = secs(2026, 11, 8) * 1000, zone = zone).isEmpty())
    }

    @Test
    fun `favorites first then chronological sections`() {
        val now = secs(2026, 11, 8) // Sunday
        val fav = note(1, modified = secs(2026, 6, 20), favorite = true)
        val hoy = note(2, modified = secs(2026, 11, 8))
        val ayer = note(3, modified = secs(2026, 11, 7))
        val estaSemana = note(4, modified = secs(2026, 11, 4))
        val semanaPasada = note(5, modified = secs(2026, 10, 30))
        val mesPasado = note(6, modified = secs(2026, 10, 14))
        val septiembre = note(7, modified = secs(2026, 9, 20))

        val entries = buildNoteList(
            listOf(hoy, ayer, estaSemana, semanaPasada, mesPasado, septiembre, fav),
            nowMillis = now * 1000,
            zone = zone,
        )

        assertEquals(
            listOf(
                NoteListEntry.Card(fav),
                NoteListEntry.Header(DateSection.Today), NoteListEntry.Card(hoy),
                NoteListEntry.Header(DateSection.Yesterday), NoteListEntry.Card(ayer),
                NoteListEntry.Header(DateSection.ThisWeek), NoteListEntry.Card(estaSemana),
                NoteListEntry.Header(DateSection.LastWeek), NoteListEntry.Card(semanaPasada),
                NoteListEntry.Header(DateSection.LastMonth), NoteListEntry.Card(mesPasado),
                NoteListEntry.Header(DateSection.Month(2026, 9)), NoteListEntry.Card(septiembre),
            ),
            entries,
        )
    }

    @Test
    fun `favorites are not repeated in date sections`() {
        val now = secs(2026, 11, 8)
        val favToday = note(1, modified = secs(2026, 11, 8), favorite = true)
        val entries = buildNoteList(listOf(favToday), nowMillis = now * 1000, zone = zone)
        assertEquals(listOf(NoteListEntry.Card(favToday)), entries)
    }
}
