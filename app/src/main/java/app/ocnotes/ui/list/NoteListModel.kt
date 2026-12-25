package app.ocnotes.ui.list

import app.ocnotes.data.local.NoteEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields

// A flat, ready-to-render list of section headers and note cards.
sealed interface NoteListEntry {
    data class Header(val section: DateSection) : NoteListEntry
    data class Card(val note: NoteEntity) : NoteListEntry
}

// Chronological sections of the list. The UI turns them into localized labels.
sealed interface DateSection {
    data object Today : DateSection
    data object Yesterday : DateSection
    data object ThisWeek : DateSection
    data object LastWeek : DateSection
    data object ThisMonth : DateSection
    data object LastMonth : DateSection
    data class Month(val year: Int, val month: Int) : DateSection
}

// Local calendar date of a note's `modified` (Unix seconds), as shown on the card.
fun cardDate(epochSeconds: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochSecond(epochSeconds).atZone(zone).toLocalDate()

private val IMAGE_MD = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
private val LINK_MD = Regex("\\[([^\\]]+)]\\([^)]*\\)")
private val HTML_TAG = Regex("<[^>]*>")
private val HEADING_MARKER = Regex("^\\s*#{1,6}\\s*", RegexOption.MULTILINE)
private val BULLET_MARKER = Regex("(?m)^\\s*[-*+]\\s+")
private val TASK_MARKER = Regex("(?m)^\\s*\\[[ xX]]\\s*")
// A table's separator row (|---|:--:|) says nothing; its other rows keep their
// cells, without the pipes. Only lines that start with a pipe count as rows,
// so a pipe inside ordinary text stays.
private val TABLE_SEPARATOR = Regex("(?m)^\\s*\\|[\\s:|-]*-[\\s:|-]*$")
private val TABLE_ROW = Regex("(?m)^\\s*\\|.*$")
private val QUOTE_MARKER = Regex("(?m)^\\s*>\\s*")
private val CODE_MARKER = Regex("`{1,3}")
private val EMPHASIS_MARKER = Regex("\\*{1,3}|_{1,3}|~~")

// Plain, single-line text for the list preview: no markdown, no HTML, no markers.
// Nextcloud Notes keeps the title as the first line of the content, so that line
// is dropped when it says the same as the title the card already shows in bold.
fun plainPreview(content: String, title: String = ""): String {
    if (content.isBlank()) return ""
    var t = content.trimStart()
    if (title.isNotBlank()) {
        val first = t.substringBefore('\n')
        if (strip(first).equals(title.trim(), ignoreCase = true)) t = t.substringAfter('\n', "")
    }
    return strip(t)
}

private fun strip(content: String): String {
    var t = content
    t = t.replace(TABLE_SEPARATOR, "")
    t = t.replace(TABLE_ROW) { it.value.replace('|', ' ') }
    t = t.replace(IMAGE_MD, "$1")
    t = t.replace(LINK_MD, "$1")
    t = t.replace(HTML_TAG, " ")
    t = t.replace(HEADING_MARKER, "")
    t = t.replace(BULLET_MARKER, "")
    t = t.replace(TASK_MARKER, "")
    t = t.replace(QUOTE_MARKER, "")
    t = t.replace(CODE_MARKER, "")
    t = t.replace(EMPHASIS_MARKER, "")
    return t.replace(Regex("\\s+"), " ").trim()
}

// (order, label) for one note's date. Lower order = more recent section.
private fun classify(date: LocalDate, today: LocalDate, wf: WeekFields): Pair<Int, DateSection> {
    if (date == today) return 0 to DateSection.Today
    if (date == today.minusDays(1)) return 1 to DateSection.Yesterday

    val thisWeekYear = today.get(wf.weekBasedYear())
    val thisWeek = today.get(wf.weekOfWeekBasedYear())
    val dYear = date.get(wf.weekBasedYear())
    val dWeek = date.get(wf.weekOfWeekBasedYear())
    if (dYear == thisWeekYear && dWeek == thisWeek) return 2 to DateSection.ThisWeek

    val lastWeek = today.minusWeeks(1)
    if (dYear == lastWeek.get(wf.weekBasedYear()) && dWeek == lastWeek.get(wf.weekOfWeekBasedYear())) {
        return 3 to DateSection.LastWeek
    }
    if (date.year == today.year && date.month == today.month) return 4 to DateSection.ThisMonth
    val lastMonth = today.minusMonths(1)
    if (date.year == lastMonth.year && date.month == lastMonth.month) return 5 to DateSection.LastMonth

    val monthsBetween = (today.year * 12 + today.monthValue) - (date.year * 12 + date.monthValue)
    return (5 + monthsBetween) to DateSection.Month(date.year, date.monthValue)
}

// Favorites first (no header), then the rest grouped chronologically. Groups are
// emitted in order so a section never repeats even when buckets interleave.
fun buildNoteList(
    notes: List<NoteEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<NoteListEntry> {
    if (notes.isEmpty()) return emptyList()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val wf = WeekFields.ISO

    val favorites = notes.filter { it.favorite }.sortedByDescending { it.modified }
    val others = notes.filter { !it.favorite }

    val grouped = others.groupBy { note ->
        val date = Instant.ofEpochSecond(note.modified).atZone(zone).toLocalDate()
        classify(date, today, wf)
    }

    val out = mutableListOf<NoteListEntry>()
    favorites.forEach { out.add(NoteListEntry.Card(it)) }
    grouped.entries.sortedBy { it.key.first }.forEach { (key, list) ->
        out.add(NoteListEntry.Header(key.second))
        list.sortedByDescending { it.modified }.forEach { out.add(NoteListEntry.Card(it)) }
    }
    return out
}
