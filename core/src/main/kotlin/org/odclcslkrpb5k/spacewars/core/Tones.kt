package org.odclcslkrpb5k.spacewars.core

import kotlin.math.PI
import kotlin.math.sin

/** A game sound, as 16-bit mono samples at [Tones.RATE]. */
class Tone(val name: String, val samples: ShortArray)

/** What a note sounds like. */
enum class Wave {
    /** A pure tone. */
    SINE,

    /** A buzz: odd harmonics, square-ish but soft-edged, so it never clicks. */
    BUZZ,
}

/**
 * The game's sounds, made from waves when the game starts: no recordings, so they are original,
 * tiny, and the same on every device. Each note fades in and out over a few milliseconds and stays
 * well below full scale. A note can slide from one pitch to another and wobble around it.
 */
object Tones {
    const val RATE: Int = 22_050

    /** Loudest sample, as a share of full scale. */
    const val PEAK: Double = 0.35

    /** A jump: a rising whoosh of a buzz. */
    val JUMP: Tone = Tone("jump", notes(listOf(Note(200.0, 0.35, to = 900.0, wave = Wave.BUZZ))))

    /** Her cannon: a quick pew. */
    val FIRE: Tone = Tone("fire", notes(listOf(Note(1400.0, 0.07, to = 700.0))))

    /** A robot craft pops: a sharp pok and a squeak up. */
    val POP: Tone =
        Tone("pop", notes(listOf(Note(1100.0, 0.03, to = 350.0), Note(700.0, 0.07, to = 1300.0))))

    /** Her ship is hit: a short wobbling buzz, a bump not a punishment. */
    val HURT: Tone =
        Tone("hurt", notes(listOf(Note(260.0, 0.25, to = 180.0, wave = Wave.BUZZ, wobble = 30.0))))

    /** A friend picked up: two bright notes. */
    val PICK: Tone = Tone("pick", notes(listOf(Note(1047.0, 0.07), Note(1319.0, 0.12))))

    /** Docked: a short happy run up. */
    val DOCK: Tone =
        Tone("dock", notes(listOf(Note(523.0, 0.08), Note(659.0, 0.08), Note(784.0, 0.16))))

    /** Her planet is attacked: a gentle two-note chime, twice. */
    val ALARM: Tone =
        Tone(
            "alarm",
            notes(
                listOf(
                    Note(880.0, 0.12),
                    Note(660.0, 0.12),
                    Note(0.0, 0.08),
                    Note(880.0, 0.12),
                    Note(660.0, 0.16),
                )
            ),
        )

    /** A fight or a mission won: a little tune up. */
    val WON: Tone =
        Tone(
            "won",
            notes(listOf(Note(523.0, 0.1), Note(659.0, 0.1), Note(784.0, 0.1), Note(1047.0, 0.25))),
        )

    /** Towed home: a slow slide down. */
    val TOW: Tone = Tone("tow", notes(listOf(Note(700.0, 0.6, to = 250.0))))

    /** The beacon lit: the tune up, then higher and longer. */
    val LIT: Tone =
        Tone(
            "lit",
            notes(
                listOf(
                    Note(523.0, 0.1),
                    Note(659.0, 0.1),
                    Note(784.0, 0.1),
                    Note(1047.0, 0.15),
                    Note(784.0, 0.1),
                    Note(1047.0, 0.15),
                    Note(1319.0, 0.28),
                )
            ),
        )

    /** The tank full: a quick bubbling run up and a bright note. */
    val FULL: Tone =
        Tone(
            "full",
            notes(
                listOf(
                    Note(392.0, 0.06),
                    Note(494.0, 0.06),
                    Note(587.0, 0.06),
                    Note(784.0, 0.06),
                    Note(988.0, 0.22, wobble = 12.0),
                )
            ),
        )

    /** Blasting off: a long whoosh climbing away. */
    val LIFT: Tone =
        Tone("lift", notes(listOf(Note(150.0, 0.9, to = 1200.0, wave = Wave.BUZZ, wobble = 20.0))))

    /** The fuel depot shot: a siren, up and down and up again. */
    val SIREN: Tone =
        Tone(
            "siren",
            notes(
                listOf(
                    Note(500.0, 0.3, to = 900.0, wave = Wave.BUZZ),
                    Note(900.0, 0.3, to = 500.0, wave = Wave.BUZZ),
                    Note(500.0, 0.3, to = 900.0, wave = Wave.BUZZ),
                )
            ),
        )

    /** The depot is out of order: two low notes down, a no rather than a punishment. */
    val CLOSED: Tone = Tone("closed", notes(listOf(Note(330.0, 0.15), Note(247.0, 0.25))))

    val ALL: List<Tone> =
        listOf(JUMP, FIRE, POP, HURT, PICK, DOCK, ALARM, WON, TOW, LIT, FULL, LIFT, SIREN, CLOSED)

    /**
     * How many of [tone] may sound at once. A sound is never cut short (stopping a wave mid-cycle
     * clicks); one asked for while all its copies sound is skipped. Her shots and pops come close
     * together, so they have three; the rest two.
     */
    fun voices(tone: Tone): Int = if (tone == FIRE || tone == POP) BUSY else 2

    /**
     * A note of [seconds], sliding from [hertz] to [to], [wobble] hertz up and down around that
     * [WOBBLE_HERTZ] times a second; [hertz] 0 with a sine is a rest.
     */
    private class Note(
        val hertz: Double,
        val seconds: Double,
        val to: Double = hertz,
        val wave: Wave = Wave.SINE,
        val wobble: Double = 0.0,
    )

    private fun notes(notes: List<Note>): ShortArray {
        val out = ShortArray(notes.sumOf { (it.seconds * RATE).toInt() })
        var at = 0
        for (note in notes) {
            val n = (note.seconds * RATE).toInt()
            val fade = minOf((FADE_SECONDS * RATE).toInt(), n / 2)
            var phase = 0.0
            for (i in 0 until n) {
                val envelope = minOf(1.0, i.toDouble() / fade, (n - 1 - i).toDouble() / fade)
                val t = i.toDouble() / RATE
                val hertz =
                    note.hertz +
                        (note.to - note.hertz) * i / n +
                        note.wobble * sin(2 * PI * WOBBLE_HERTZ * t)
                phase += 2 * PI * hertz / RATE
                val value =
                    when (note.wave) {
                        Wave.SINE -> sin(phase)
                        Wave.BUZZ -> buzz(phase, hertz)
                    }
                out[at + i] = (value * envelope * PEAK * Short.MAX_VALUE).toInt().toShort()
            }
            at += n
        }
        return out
    }

    /**
     * Odd harmonics to the seventh, each weaker, scaled to stay within -1..1; none above [BUZZ_TOP]
     * hertz, so a high buzz stays smooth.
     */
    private fun buzz(phase: Double, hertz: Double): Double {
        var sum = 0.0
        for (k in 1..BUZZ_LAST step 2) if (k == 1 || k * hertz < BUZZ_TOP) sum += sin(k * phase) / k
        return sum / BUZZ_SCALE
    }

    private const val FADE_SECONDS = 0.006
    private const val BUSY = 3
    private const val WOBBLE_HERTZ = 12.0
    private const val BUZZ_SCALE = 1.2
    private const val BUZZ_TOP = 2_000.0
    private const val BUZZ_LAST = 7
}
