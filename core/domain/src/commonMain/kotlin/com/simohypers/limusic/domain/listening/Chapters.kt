package com.simohypers.limusic.domain.listening

/** A part of something long, as its uploader named it: [at] seconds in. */
data class Chapter(
    val at: Int,
    val title: String,
)

/** Fewer than YouTube's own least are times in a text, not a list. */
private const val FEWEST = 3
private const val MARKS = "-–—|:•·.,→►▶~*"
private val EMPTY = listOf("()", "[]", "( - )", "[ - ]", "(-)", "[-]")

/**
 * The chapters the uploader of something [length] seconds long wrote into its description [text]: the
 * first list of lines with a time each that starts at 0:00 and only goes up, as YouTube reads one.
 * `docs/xrnzic/chapters-sample.json` holds the laptop app to the same.
 */
fun chaptersIn(
    text: String,
    length: Int,
): List<Chapter> {
    val list = mutableListOf<Chapter>()
    for (line in text.lineSequence()) {
        val times = timesIn(line, length)
        val at = times.firstOrNull()?.second ?: continue
        if (list.lastOrNull()?.let { at <= it.at } ?: (at != 0)) {
            if (list.size >= FEWEST) break
            list.clear()
            if (at != 0) continue
        }
        val title = titleIn(line, times.map { it.first })
        if (title.isNotEmpty() && at < length) list += Chapter(at, title)
    }
    return if (list.size < FEWEST) emptyList() else list
}

/** The chapter [secs] is in. */
fun List<Chapter>.at(secs: Double): Int = indexOfLast { secs >= it.at }

/** Where chapter [i] ends: where the next begins, and the last with the whole. */
fun List<Chapter>.end(
    i: Int,
    length: Double,
): Double = (getOrNull(i + 1)?.at?.toDouble() ?: length).coerceAtLeast(this[i].at.toDouble())

/** How much of chapter [i] is played at [secs], 0 to 1. */
fun List<Chapter>.heard(
    i: Int,
    secs: Double,
    length: Double,
): Float {
    val long = end(i, length) - this[i].at
    return if (long > 0) ((secs - this[i].at) / long).coerceIn(0.0, 1.0).toFloat() else 0f
}

/** [line] without its times and what set them apart. */
private fun titleIn(
    line: String,
    times: List<IntRange>,
): String {
    var out = times.asReversed().fold(line) { left, range -> left.removeRange(range) }
    EMPTY.forEach { out = out.replace(it, " ") }
    val mark = { c: Char -> c.isWhitespace() || c in MARKS }
    return out.trimStart { mark(it) || it in ")]" }.trimEnd { (mark(it) && it != '.') || it in "([" }
}

/**
 * The times in [text] and their seconds: `m:ss` or `h:mm:ss` standing alone, not glued to a word, a
 * digit, a colon or a decimal point. One past [length] stays text, when that is known (above 0).
 */
internal fun timesIn(
    text: String,
    length: Int,
): List<Pair<IntRange, Int>> {
    val out = mutableListOf<Pair<IntRange, Int>>()
    var i = 0
    while (i < text.length) {
        val before = text.getOrNull(i - 1)
        if (!text[i].isClockDigit() || before?.let { it.isWord() || it in ":." } == true) {
            i++
            continue
        }
        var end = i
        while (end < text.length && (text[end].isClockDigit() || text[end] == ':')) end++
        val after = text.getOrNull(end)
        val decimal = after == '.' && text.getOrNull(end + 1)?.isClockDigit() == true
        if (after?.isWord() != true && !decimal) {
            clock(text.substring(i, end))?.takeIf { length <= 0 || it <= length }?.let { out += (i until end) to it }
        }
        i = end
    }
    return out
}

private fun Char.isClockDigit() = this in '0'..'9'

private fun Char.isWord() = isLetterOrDigit() || this == '_'

/** Seconds of a clock; none for a second past 59, or a minute past 59 when hours lead it. */
private fun clock(text: String): Int? {
    val parts = text.split(':')
    val fits =
        when (parts.size) {
            2 -> parts[0].length in 1..3 && parts[1].length == 2
            3 -> parts[0].length in 1..2 && parts[1].length == 2 && parts[2].length == 2
            else -> false
        }
    if (!fits) return null
    val n = parts.map { it.toInt() }
    if (n.last() >= 60 || (n.size == 3 && n[1] >= 60)) return null
    return n.fold(0) { all, part -> all * 60 + part }
}
