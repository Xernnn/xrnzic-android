package com.simohypers.limusic.domain.twins

import com.simohypers.limusic.domain.data.model.browse.album.TwinSegment
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

// Where a song's moments are in its music video, found by listening to both. docs/xrnzic/twins.md has the
// steps, which the laptop follows too (align.rs); twins-sample.json holds both to them.

/**
 * What the coarse look pays, against how alike two moments are (1 at most): to drift by a step, to jump
 * elsewhere in the song, and for a moment of the video that is not in the song.
 */
private const val DRIFT = 0.5f
private const val JUMP = 6f
private const val OUTSIDE = 0.75f

/** The least alike two moments of one song are, and the least a stretch is as a whole. */
private const val ALIKE = 0.3f
private const val ALIKE_ALL = 0.5f

/** The shortest stretch believed, in steps: 4 s. */
private const val SHORTEST = 20

/** Two versions of one song: this much of the shorter is found, this much alike. */
private const val FOUND = 0.5f
private const val FOUND_ALIKE = 0.6f

/** How far the fine look goes either way, in 10 ms. */
private const val REACH = 30

/** The stretches [song] and [video] share, in the song's order, or null when the video plays something else. */
fun align(
    song: Heard,
    video: Heard,
): List<TwinSegment>? {
    if (song.steps < SHORTEST || video.steps < SHORTEST) return null
    val path = follow(song, video)
    val runs = forward(stretches(path), path)
    val found = runs.sumOf { it.last - it.first + 1 }
    val alike = runs.flatMap { run -> run.map { path.alike[it] } }
    if (found < FOUND * min(song.steps, video.steps) || median(alike) < FOUND_ALIKE) return null
    val pieces = mutableListOf<Piece>()
    for (run in runs) place(path, run.first, run.last + 1, song, video, pieces)
    for (i in 1 until pieces.size) {
        if (pieces[i - 1].exact && pieces[i].exact) cut(pieces[i - 1], pieces[i], song, video)
    }
    val list = pieces.filter { it.long > 0 }
    // The first stretch begins where the song or the video does.
    val first = list.firstOrNull() ?: return null
    val more = min(first.song, first.video)
    first.song -= more
    first.video -= more
    first.long += more
    return list.map { TwinSegment(it.song, it.video, it.long) }
}

private class Piece(
    var song: Long,
    var video: Long,
    var long: Long,
    /** One offset for all of it: the same recording. */
    val exact: Boolean,
)

/** What each step of the video is: [off] steps later than the song's moment it sounds like. */
private class Path(
    size: Int,
) {
    val off = IntArray(size)
    val alike = FloatArray(size)

    /** The song is playing at all. */
    val inside = BooleanArray(size)
}

/**
 * The cheapest way through the video: at every step one offset to the song, which may stay, drift by a
 * step or jump.
 */
private fun follow(
    song: Heard,
    video: Heard,
): Path {
    val ns = song.steps
    val nv = video.steps
    val width = ns + nv
    var cost = FloatArray(width)
    var next = FloatArray(width)
    // Which way each was come by, in two bits: as it was, from below, from above, a jump.
    val back = ByteArray(((width.toLong() * nv + 3) / 4).toInt())
    val best = IntArray(nv)
    for (i in 0 until nv) {
        val cheapest = least(cost)
        best[i] = cheapest
        val jump = cost[cheapest] + JUMP
        for (o in 0 until width) {
            var c = cost[o]
            var from = 0
            if (o > 0 && cost[o - 1] + DRIFT < c) {
                c = cost[o - 1] + DRIFT
                from = 1
            }
            if (o + 1 < width && cost[o + 1] + DRIFT < c) {
                c = cost[o + 1] + DRIFT
                from = 2
            }
            if (jump < c) {
                c = jump
                from = 3
            }
            // The song's step under this offset, when it has one.
            val at = i + ns - o
            next[o] = c + if (at in 0 until ns) 1 - dot(song.tones, at, video.tones, i, TONES) else OUTSIDE
            val k = i.toLong() * width + o
            val slot = (k shr 2).toInt()
            back[slot] = (back[slot].toInt() or (from shl ((k and 3).toInt() * 2))).toByte()
        }
        cost = next.also { next = cost }
    }
    val path = Path(nv)
    var o = least(cost)
    for (i in nv - 1 downTo 0) {
        val at = i + ns - o
        path.off[i] = o - ns
        path.inside[i] = at in 0 until ns
        if (path.inside[i]) path.alike[i] = dot(song.tones, at, video.tones, i, TONES)
        val k = i.toLong() * width + o
        when (back[(k shr 2).toInt()].toInt() shr ((k and 3).toInt() * 2) and 3) {
            1 -> o -= 1
            2 -> o += 1
            3 -> o = best[i]
        }
    }
    return path
}

private fun least(list: FloatArray): Int {
    var at = 0
    for (i in list.indices) if (list[i] < list[at]) at = i
    return at
}

/** Row [i] of [a] times row [j] of [b], rows being [wide]. */
private fun dot(
    a: FloatArray,
    i: Int,
    b: FloatArray,
    j: Int,
    wide: Int,
): Float {
    var sum = 0f
    for (t in 0 until wide) sum += a[i * wide + t] * b[j * wide + t]
    return sum
}

private fun median(list: List<Float>): Float = list.sorted().getOrElse(list.size / 2) { 0f }

/** The stretches of the video, in steps, in which the song plays on. */
private fun stretches(path: Path): List<IntRange> {
    val list = mutableListOf<IntRange>()
    val size = path.off.size
    var from = 0
    for (i in 1..size) {
        if (i < size && path.inside[i] && abs(path.off[i] - path.off[i - 1]) <= 1) continue
        var a = from
        var b = i
        while (a < b && path.alike[a] < ALIKE) a++
        while (b > a && path.alike[b - 1] < ALIKE) b--
        var sum = 0f
        for (k in a until b) sum += path.alike[k]
        if (b - a >= SHORTEST && sum >= ALIKE_ALL * (b - a)) list += a until b
        from = i
    }
    return list
}

/**
 * Those of them that tell the song in its order, the heaviest such choice: noise and a chorus sung again
 * are left out.
 */
private fun forward(
    runs: List<IntRange>,
    path: Path,
): List<IntRange> {
    fun song(i: Int) = i - path.off[i]
    val own = FloatArray(runs.size) { r -> runs[r].fold(0f) { sum, i -> sum + path.alike[i] } }
    val best = own.copyOf()
    val before = IntArray(runs.size) { -1 }
    for (b in runs.indices) {
        for (a in 0 until b) {
            if (song(runs[a].last) <= song(runs[b].first) + 1 && best[a] + own[b] > best[b]) {
                best[b] = best[a] + own[b]
                before[b] = a
            }
        }
    }
    val list = mutableListOf<IntRange>()
    var at = runs.indices.maxByOrNull { best[it] } ?: -1
    while (at >= 0) {
        list.add(0, runs[at])
        at = before[at]
    }
    return list
}

/**
 * The steps [from] until [to] of the video with their moments in the song: one piece when it is the same
 * recording, a piece a second when it is another performance.
 */
private fun place(
    path: Path,
    from: Int,
    to: Int,
    song: Heard,
    video: Heard,
    list: MutableList<Piece>,
) {
    val lags = mutableListOf<Float>()
    val sure = mutableListOf<Float>()
    var i = from
    while (i < max(from + 1, to - 30)) {
        val end = min(i + 30, to)
        val near = path.off[min((i + end) / 2, path.off.size - 1)] * 20
        val (ms, c) = lag(song.rises, video.rises, i * 20, min(end * 20, video.rises.size / BANDS), near)
        lags += ms
        sure += c
        i += 15
    }
    val middle = median(lags)
    val agree = lags.count { abs(it - middle) < 30 }
    val start = from * STEP_MS
    if (median(sure) >= 0.5f && agree * 5 > lags.size * 4) {
        list += Piece(start - middle.roundToLong(), start, (to - from) * STEP_MS, exact = true)
        return
    }
    // The steps of a slow drift, smoothed over 6 s and gone on with past the ends.
    val last = to - from - 1

    fun at(i: Int) = (path.off[from + i] * STEP_MS).toDouble()

    fun off(i: Int) =
        when {
            i < 0 -> 2 * at(0) - at(min(-i, last))
            i > last -> 2 * at(last) - at(max(2 * last - i, 0))
            else -> at(i)
        }
    for (step in from until to step 5) {
        val middleOf = step - from + 2
        val smooth = (-15..15).sumOf { off(middleOf + it) } / 31
        val at = step * STEP_MS
        list += Piece(at - smooth.roundToLong(), at, min(to - step, 5) * STEP_MS, exact = false)
    }
}

/**
 * The offset near [near] (in 10 ms) at which the video's [from] until [to] and the song rise together, in
 * milliseconds, and how well they do.
 */
private fun lag(
    song: FloatArray,
    video: FloatArray,
    from: Int,
    to: Int,
    near: Int,
): Pair<Float, Float> {
    val rows = song.size / BANDS

    fun both(
        a: FloatArray,
        i: Int,
        b: FloatArray,
        j: Int,
        long: Int,
    ): Float {
        var sum = 0f
        for (k in 0 until long * BANDS) sum += a[i * BANDS + k] * b[j * BANDS + k]
        return sum
    }
    val long = max(0, to - from)
    val own = both(video, from, video, from, long)
    val c =
        FloatArray(2 * REACH + 1) {
            val there = from - (near - REACH + it)
            if (there < 0 || there + long > rows) {
                -1f
            } else {
                both(song, there, video, from, long) / sqrt(both(song, there, song, there, long) * own + 1e-9f)
            }
        }
    var k = 0
    for (i in c.indices) if (c[i] >= c[k]) k = i
    // Between two looks: the top of the curve through the best and its neighbours.
    var fine = 0f
    if (k > 0 && k + 1 < c.size && c[k - 1] > -1 && c[k + 1] > -1) {
        fine = (c[k + 1] - c[k - 1]) / (2 * (2 * c[k] - c[k - 1] - c[k + 1]) + 1e-9f)
    }
    return (near - REACH + k + fine) * 10 to c[k]
}

/**
 * Where between two exact stretches one ends and the other begins, to 10 ms: in the song when the video has
 * more there, in the video when it leaves some of the song out.
 */
private fun cut(
    a: Piece,
    b: Piece,
    song: Heard,
    video: Heard,
) {
    val first = a.video - a.song
    val second = b.video - b.song
    val more = second >= first

    fun of(piece: Piece) = if (more) piece.song else piece.video
    val end = of(a) + a.long
    val start = of(b)
    val last = of(b) + b.long
    val lo = max(min(end, start) / 10 - 60, of(a) / 10 + 1)
    val hi = min(max(end, start) / 10 + 60, last / 10)
    if (lo >= hi) return

    fun far(
        off: Long,
        at: Long,
    ): Float {
        val i = if (more) at else at - off
        val j = if (more) at + off else at
        if (i !in 0 until song.rises.size / BANDS || j !in 0 until video.rises.size / BANDS) return 9f
        var sum = 0f
        for (band in 0 until BANDS) sum += abs(song.rises[i.toInt() * BANDS + band] - video.rises[j.toInt() * BANDS + band])
        return sum
    }
    val before = (first / 10.0).roundToLong()
    val after = (second / 10.0).roundToLong()
    // Everything before the cut under the first, everything after it under the second.
    var sum = 0f
    for (t in lo until hi) sum += far(after, t)
    var best = sum
    var at = lo
    for (t in lo until hi) {
        sum += far(before, t) - far(after, t)
        if (sum < best) {
            best = sum
            at = t + 1
        }
    }
    at *= 10
    a.long = at - of(a)
    b.song = if (more) at else at - second
    b.video = if (more) at + second else at
    b.long = last - at
}
