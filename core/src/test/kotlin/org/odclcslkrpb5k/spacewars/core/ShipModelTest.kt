package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.float
import io.kotest.property.checkAll
import kotlin.math.roundToInt

/** What shows: each screen cell's nearest cube's color (the cubes come farthest first). */
private fun shows(placed: List<Placed>): Map<Pair<Int, Int>, Char> {
    val seen = mutableMapOf<Pair<Int, Int>, Char>()
    for (p in placed) seen[p.x.roundToInt() to p.y.roundToInt()] = p.color
    return seen
}

private val BELLY = setOf('b', 's')

/** The share of what shows that is belly. */
private fun belly(view: View): Float {
    val seen = shows(ShipModel.place(ShipModel.VOXELS, view)).values
    return seen.count { it in BELLY }.toFloat() / seen.size
}

class ShipModelTest :
    StringSpec({
        "low on the screen her top shows; high on it, her belly" {
            checkAll(Arb.float(0.6f, 1f, includeNaNs = false)) { raw ->
                // Kotest offers 0 as an edge case even outside the range; kept to it.
                val dy = raw.coerceIn(0.6f, 1f)
                // Mostly top from above, mostly belly from below (a low angle shows a sliver of the
                // other).
                val above = belly(ShipModel.viewFrom(0f, dy, 0f))
                val below = belly(ShipModel.viewFrom(0f, -dy, 0f))
                check(above < 0.25f && below > 0.5f && below > 3 * above) {
                    "dy $dy: belly $above above, $below below"
                }
            }
        }

        "her nose points towards the middle of the screen" {
            fun nose(view: View): Placed {
                val placed = ShipModel.place(ShipModel.VOXELS, view)
                val tip = ShipModel.VOXELS.maxOf { it.z }
                return placed[
                    ShipModel.VOXELS.indexOfFirst { it.z == tip }
                        .let { i ->
                            placed.indexOfFirst { p ->
                                val v = ShipModel.VOXELS[i]
                                p == ShipModel.place(listOf(v), view).single()
                            }
                        }]
            }
            check(nose(ShipModel.viewFrom(0f, 0.8f, 0f)).y > 0f) { "low: nose not up" }
            check(nose(ShipModel.viewFrom(0f, -0.8f, 0f)).y < 0f) { "high: nose not down" }
            check(nose(ShipModel.viewFrom(0.8f, 0.5f, 0f)).x < 0f) { "right: nose not left" }
            check(nose(ShipModel.viewFrom(-0.8f, 0.5f, 0f)).x > 0f) { "left: nose not right" }
        }

        "a roll to the right dips the right wing" {
            checkAll(Arb.float(0.2f, 1.2f, includeNaNs = false)) { raw ->
                val roll = raw.coerceIn(0.2f, 1.2f)
                val view = ShipModel.viewFrom(0f, 0.5f, roll)
                val right = ShipModel.VOXELS.filter { it.x == ShipModel.VOXELS.maxOf { v -> v.x } }
                val left = ShipModel.VOXELS.filter { it.x == ShipModel.VOXELS.minOf { v -> v.x } }
                val r = ShipModel.place(right, view).map { it.y }.average()
                val l = ShipModel.place(left, view).map { it.y }.average()
                check(r < l) { "roll $roll: right wing at $r, left at $l" }
            }
        }

        "flames stream back from every engine, a yellow core first" {
            val lengths = ShipModel.ENGINES.indices.map { it + 2 }
            val flames = ShipModel.flames(lengths)
            flames.size shouldBe lengths.sum()
            for ((e, n) in ShipModel.ENGINES.zip(lengths)) {
                val mine = flames.filter { it.x == e.x }
                mine.size shouldBe n
                check(mine.all { it.z < e.z })
                mine.maxBy { it.z }.color shouldBe 'Y'
            }
        }
    })
