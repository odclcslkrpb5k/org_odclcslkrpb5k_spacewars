package org.odclcslkrpb5k.spacewars.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Why a saved best score could not be read. */
enum class BestError {
    WRONG_SIZE,
    NOT_BEST,
    UNKNOWN_VERSION,
    OUT_OF_RANGE,
}

/**
 * What the game keeps between games: the best score, the tilt sensitivity she chose, and how far
 * she has learned each [Hint] (by position).
 */
data class Saved(
    val best: Int = 0,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val learned: List<Int> = List(Hint.entries.size) { 0 },
)

/**
 * The saved form of [Saved]. Little-endian:
 *
 *     magic "SPWR" | version u16 | best u32 | sensitivity u8 | learned u8 x hints
 *
 * (sensitivity from version 2; learned hints from version 3, one byte each, [HINTS] of them.)
 * Version 1 reads with the normal sensitivity; versions 1 and 2 with nothing learned. Anything else
 * read back is an error value, never an exception (BD-1): the game then starts afresh rather than
 * crash.
 */
object BestCodec {
    const val VERSION: Int = 3

    /** Hints kept in a version 3 file. */
    const val HINTS: Int = 4
    const val MAX: Int = 999_999
    private const val MAGIC = 0x52575053 // "SPWR" read little-endian
    private const val V1_SIZE = 4 + 2 + 4
    private const val V2_SIZE = V1_SIZE + 1
    private const val SIZE = V2_SIZE + HINTS
    private const val U16 = 0xFFFF
    private const val U8 = 0xFF

    fun encode(saved: Saved): ByteArray {
        require(saved.best in 0..MAX) { "best" }
        return ByteBuffer.allocate(SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MAGIC)
            .putShort(VERSION.toShort())
            .putInt(saved.best)
            .put(saved.sensitivity.ordinal.toByte())
            .apply {
                for (i in 0 until HINTS) put(
                    (saved.learned.getOrElse(i) { 0 }).coerceIn(0, U8).toByte()
                )
            }
            .array()
    }

    fun decode(bytes: ByteArray): Outcome<Saved, BestError> {
        if (bytes.size < V1_SIZE) return Outcome.Err(BestError.WRONG_SIZE)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (b.int != MAGIC) return Outcome.Err(BestError.NOT_BEST)
        val version = b.short.toInt() and U16
        val expected =
            when (version) {
                1 -> V1_SIZE
                2 -> V2_SIZE
                VERSION -> SIZE
                else -> return Outcome.Err(BestError.UNKNOWN_VERSION)
            }
        if (bytes.size != expected) return Outcome.Err(BestError.WRONG_SIZE)
        val best = b.int
        val sensitivity =
            if (version == 1) Sensitivity.NORMAL
            else Sensitivity.entries.getOrNull(b.get().toInt() and U8)
        if (best !in 0..MAX || sensitivity == null) return Outcome.Err(BestError.OUT_OF_RANGE)
        val learned = List(HINTS) { if (version == VERSION) b.get().toInt() and U8 else 0 }
        return Outcome.Ok(Saved(best, sensitivity, learned))
    }
}
