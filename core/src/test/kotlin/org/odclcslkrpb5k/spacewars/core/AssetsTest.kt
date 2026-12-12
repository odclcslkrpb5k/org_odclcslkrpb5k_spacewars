package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlin.math.abs

class AssetsTest :
    StringSpec({
        "every sprite is a rectangle of known colors, with something to see" {
            for (s in Sprites.ALL) {
                check(s.height > 0 && s.width > 0) { "${s.name} is empty" }
                check(s.rows.all { it.length == s.width }) {
                    "${s.name} has rows of different widths"
                }
                val unknown = s.rows.joinToString("").toSet() - Sprites.PALETTE.keys
                check(unknown.isEmpty()) { "${s.name} uses $unknown" }
                check(s.pixels(Sprites.PALETTE).any { it != 0 }) { "${s.name} is all clear" }
            }
        }

        "every sound is short, gentle, audible, and starts and ends at silence" {
            val peak = (Tones.PEAK * Short.MAX_VALUE).toInt() + 1
            for (t in Tones.ALL) {
                val s = t.samples
                // Short, but the jump's roar lasts as long as the jump (three seconds).
                check(s.size in Tones.RATE / 50..Tones.RATE * 7 / 2) {
                    "${t.name}: ${s.size} samples"
                }
                check(s.all { abs(it.toInt()) <= peak }) { "${t.name} is louder than its peak" }
                check(s.any { abs(it.toInt()) > peak / 3 }) { "${t.name} is nearly silent" }
                check(abs(s.first().toInt()) < peak / 20 && abs(s.last().toInt()) < peak / 20) {
                    "${t.name} would click"
                }
            }
        }

        "no sound jumps between samples, even where its notes meet" {
            val peak = Tones.PEAK * Short.MAX_VALUE
            for (t in Tones.ALL) {
                val worst = t.samples.toList().zipWithNext { a, b -> abs(a - b) }.max()
                check(worst < peak * 0.6) { "${t.name} jumps by $worst" }
            }
        }

        "the best score and the sensitivity read back as written; anything else is an error" {
            checkAll(Arb.int(0, BestCodec.MAX), Arb.enum<Sensitivity>()) { best, sensitivity ->
                val saved = Saved(best, sensitivity)
                BestCodec.decode(BestCodec.encode(saved)) shouldBe Outcome.Ok(saved)
            }
            checkAll(Arb.byteArray(Arb.int(0, 14), Arb.byte())) { bytes ->
                val r = BestCodec.decode(bytes)
                if (r is Outcome.Ok && bytes[4].toInt() == BestCodec.VERSION) {
                    BestCodec.encode(r.value).toList() shouldBe bytes.toList()
                }
            }
            val good = BestCodec.encode(Saved(5, Sensitivity.QUICK))
            BestCodec.decode(good.copyOf().also { it[0] = 0 }) shouldBe
                Outcome.Err(BestError.NOT_BEST)
            BestCodec.decode(good.copyOf().also { it[4] = 3 }) shouldBe
                Outcome.Err(BestError.UNKNOWN_VERSION)
            BestCodec.decode(good.copyOf().also { it[9] = -1 }) shouldBe
                Outcome.Err(BestError.OUT_OF_RANGE)
            BestCodec.decode(good.copyOf().also { it[10] = 9 }) shouldBe
                Outcome.Err(BestError.OUT_OF_RANGE)
            // A version 1 file (the best alone) reads with the normal sensitivity.
            val v1 = byteArrayOf(0x53, 0x50, 0x57, 0x52, 1, 0, 7, 0, 0, 0)
            BestCodec.decode(v1) shouldBe Outcome.Ok(Saved(7, Sensitivity.NORMAL))
        }

        "a quicker sensitivity steers more for the same tilt, and the button goes round all three" {
            val level = 0f to 0f
            val tilt = -2f to 0f
            val steers = Sensitivity.entries.map { Tilt.steer(tilt, level, it).first }
            steers.zipWithNext().forEach { (a, b) -> check(b > a) { "$steers" } }
            Sensitivity.GENTLE.next().next().next() shouldBe Sensitivity.GENTLE
        }
    })
