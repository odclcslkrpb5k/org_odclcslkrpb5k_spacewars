package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlin.math.abs

private const val THREE_MINUTES = 3 * 60 * Battle.RATE

class FlightTest :
    StringSpec({
        "a careful pilot wins every fleet the game makes, with energy to spare" {
            checkAll(60, Arb.long(), Arb.int(Galaxy.SMALLEST_FLEET, Galaxy.LARGEST_FLEET)) {
                seed,
                size ->
                var b = Battle(size, seed)
                repeat(THREE_MINUTES) { if (!b.won && !b.lost) b = b.step(spacePilot(b)) }
                check(b.won) {
                    "seed $seed size $size: ${b.popped} popped of $size in three minutes, energy ${b.energy}"
                }
                check(b.energy > 0)
            }
        }

        "craft never ram her: they turn back before reaching her ship" {
            checkAll(Arb.long(), Arb.int(1, 12)) { seed, size ->
                var b = Battle(size, seed)
                repeat(THREE_MINUTES / 3) {
                    b = b.step(FlightInput())
                    for (c in b.crafts) check(c.at(b.tick).z > 0.15f)
                }
            }
        }

        "the same fleet and the same steering always play out the same way" {
            checkAll(20, Arb.long(), Arb.int(1, 10)) { seed, size ->
                fun run(): Battle {
                    var b = Battle(size, seed)
                    repeat(2000) { b = b.step(spacePilot(b)) }
                    return b
                }
                run() shouldBe run()
            }
        }

        "left alone, her ship is hit, safe a moment after each hit, and towed when its energy is gone" {
            var b = Battle(8, 3)
            val hits = mutableListOf<Long>()
            repeat(THREE_MINUTES) {
                if (!b.lost) {
                    val before = b
                    b = b.step(FlightInput())
                    if (b.hitsTaken > before.hitsTaken) hits += before.tick
                }
            }
            b.lost shouldBe true
            hits.size shouldBe Battle.ENERGY
            hits.zipWithNext().forEach { (a, c) -> check(c - a >= Battle.GUARD_TICKS) }
        }

        "after a hit she is safe a moment: a second bolt just behind the first does nothing" {
            val step = 0.55f * Battle.DT
            val b = Battle(1, 1)
            val first = Bolt(b.x, b.y, step / 2, 0f, 0f, -step, mine = false)
            val second = first.copy(z = step / 2 + 10 * step)
            var w = b.copy(bolts = listOf(first, second))
            repeat(20) { w = w.step(FlightInput()) }
            w.hitsTaken shouldBe 1
            w.energy shouldBe Battle.ENERGY - 1
        }

        "a carrier sends out minions from where it is, a few at a time, and they must be beaten too" {
            checkAll(20, Arb.long()) { seed ->
                var b = Battle(1, seed)
                var most = 0
                repeat(20 * Battle.RATE) { _ ->
                    val before = b.crafts.size
                    b = b.step(FlightInput())
                    val carrier = b.crafts.first { it.kind == CraftKind.CARRIER }
                    if (b.crafts.size > before && b.crafts.size > 1) {
                        val minion = b.crafts.last()
                        minion.kind shouldBe CraftKind.MINION
                        val here = carrier.at(b.tick - 1)
                        abs(minion.at(minion.born).z - here.z) shouldBeLessThan 0.01f
                    }
                    most = maxOf(most, b.crafts.count { it.kind == CraftKind.MINION && it.flying })
                }
                most shouldBe Battle.MOST_MINIONS
                b.won shouldBe false
            }
        }

        "craft give her a reason to fire: more than one bolt every two seconds comes at her" {
            checkAll(20, Arb.long()) { seed ->
                // A pilot who dodges but never fires, so the craft keep coming.
                var b = Battle(Galaxy.SMALLEST_FLEET, seed)
                repeat(20 * Battle.RATE) {
                    b = b.step(spacePilot(b).copy(fireLeft = false, fireRight = false))
                }
                check(b.enemyFired > 10) { "seed $seed: ${b.enemyFired} bolts in 20 s" }
            }
        }

        "her ship rolls into a turn and levels out after it" {
            var b = Battle(1, 1)
            repeat(Battle.RATE / 2) { b = b.step(FlightInput(steerX = 1f)) }
            b.bank shouldBeGreaterThan 0.9f
            repeat(Battle.RATE) { b = b.step(FlightInput()) }
            abs(b.bank) shouldBeLessThan 0.05f
            repeat(Battle.RATE / 2) { b = b.step(FlightInput(steerX = -1f)) }
            b.bank shouldBeLessThan -0.9f
        }

        "fights last: even the first fleet takes a careful pilot twenty seconds (a child longer)" {
            checkAll(20, Arb.long()) { seed ->
                var b = Battle(Galaxy.SMALLEST_FLEET, seed)
                while (!b.won && !b.lost && b.tick < THREE_MINUTES) b = b.step(spacePilot(b))
                check(b.tick >= 20 * Battle.RATE) { "seed $seed: won in ${b.tick / Battle.RATE} s" }
            }
        }

        "a hit carrier shakes at once, then ranges wider the more it is hit" {
            val calm = Craft(CraftKind.CARRIER, 0f, 0f, born = 0)
            val hit = calm.copy(hits = calm.hits - 1, hitTicks = listOf(100L))
            // Shaken just after the hit, still before it.
            hit.at(100) shouldBe calm.at(100)
            val shake = (101L..110L).maxOf { abs(hit.at(it).x - calm.at(it).x) }
            check(shake > 0.02f) { "a shake of only $shake" }
            // Hit five times: over the next ten seconds it ranges wider than when calm.
            val stirred = calm.copy(hits = calm.hits - 5, hitTicks = List(5) { 100L + it * 10 })
            fun range(c: Craft) = (300L..900L).map { c.at(it).x }.let { it.max() - it.min() }
            check(range(stirred) > range(calm) * 1.25f) { "${range(stirred)} vs ${range(calm)}" }
        }

        "a hit carrier sends out minions sooner, and more of them at once" {
            checkAll(10, Arb.long()) { seed ->
                fun minions(damage: Int): Int {
                    var b = Battle(1, seed).step(FlightInput())
                    val c = b.crafts.single()
                    val hurt = c.copy(hits = c.hits - damage, hitTicks = List(damage) { 0L })
                    b = b.copy(crafts = listOf(hurt))
                    repeat(9 * Battle.RATE) { _ -> b = b.step(FlightInput()) }
                    return b.crafts.count { it.kind == CraftKind.MINION }
                }
                check(minions(9) > minions(0) + 1) { "seed $seed: ${minions(9)} vs ${minions(0)}" }
            }
        }

        "a swarm's bugs never fire; they zip past, and one that reaches her ship costs energy" {
            checkAll(10, Arb.long()) { seed ->
                var b = Battle(Galaxy.SMALLEST_SWARM, seed, swarm = true)
                // 40 s: in 20, 7 seeds of 3000 left her unhit by chance; in 40, none (3 hits at
                // least).
                repeat(40 * Battle.RATE) { _ -> b = b.step(FlightInput()) }
                // Bugs sent but no longer in the battle went past (popped ones stay, to count).
                val passed = b.sent - b.crafts.size
                b.enemyFired shouldBe 0
                check(passed > 5) { "seed $seed: only $passed bugs went past" }
                check(b.hitsTaken > 0) { "seed $seed: bugs aimed at her never hit a still ship" }
            }
        }

        "a swarm is cleared by popping as many bugs as it needs, once the last has burst" {
            val bug = Craft(CraftKind.BUG, 0f, 0f, 0)
            fun popped(n: Int) = List(n) { bug.copy(hits = 0, poppedAt = 0) }
            val settled = Battle.SETTLE_TICKS
            Battle(3, 1, swarm = true, crafts = popped(3), tick = settled).won shouldBe true
            Battle(3, 1, swarm = true, crafts = popped(2), tick = settled).won shouldBe false
            Battle(3, 1, swarm = true, crafts = popped(3), tick = settled - 1).won shouldBe false
        }

        "a careful pilot clears every swarm the game makes, popping enough bugs" {
            checkAll(40, Arb.long(), Arb.int(Galaxy.SMALLEST_SWARM, Galaxy.LARGEST_SWARM)) {
                seed,
                size ->
                var b = Battle(size, seed, swarm = true)
                while (!b.won && !b.lost && b.tick < 5 * THREE_MINUTES / 3) b =
                    b.step(spacePilot(b))
                check(b.won) { "seed $seed size $size: ${b.popped} popped, energy ${b.energy}" }
                check(b.popped >= size)
            }
        }

        "a swarm is a cloud: a dozen or more bugs at once, and about one in ten dives at her" {
            checkAll(10, Arb.long()) { seed ->
                var b = Battle(Galaxy.SMALLEST_SWARM, seed, swarm = true)
                var most = 0
                val seen = mutableMapOf<Long, Craft>()
                repeat(30 * Battle.RATE) { _ ->
                    b = b.step(spacePilot(b).copy(fireLeft = false, fireRight = false))
                    most = maxOf(most, b.crafts.count { it.flying })
                    for (c in b.crafts) seen[c.born] = c
                }
                check(most >= 12) { "seed $seed: at most $most bugs at once" }
                val share = seen.values.count { it.dives }.toFloat() / seen.size
                // Of 258 bugs; 1500 seeds gave 0.043 to 0.182.
                check(share in 0.02f..0.22f) { "seed $seed: $share of ${seen.size} dive" }
            }
        }

        "a diving bug steers at her ship; the others fly straight on" {
            checkAll(20, Arb.long()) { seed ->
                val start = Battle(Galaxy.SMALLEST_SWARM, seed, swarm = true, x = 0.6f, y = 0.6f)
                val diver = Craft(CraftKind.BUG, -0.6f, -0.6f, 0, dives = true)
                val plain = diver.copy(dives = false)
                fun gap(c: Craft): Float {
                    var b = start.copy(crafts = listOf(c), sent = 1_000_000)
                    var last = c
                    repeat(Battle.RATE * 2) { _ ->
                        b = b.step(FlightInput())
                        last = b.crafts.firstOrNull() ?: last
                    }
                    return abs(last.lx - 0.6f) + abs(last.ly - 0.6f)
                }
                check(gap(diver) < gap(plain) - 0.3f) {
                    "seed $seed: ${gap(diver)} vs ${gap(plain)}"
                }
            }
        }

        "points: the carrier's minions least, then bugs, then fleet craft, the carrier most; more later" {
            val first = Battle(1, 1)
            val awards =
                listOf(CraftKind.MINION, CraftKind.BUG, CraftKind.DRONE, CraftKind.CARRIER).map {
                    first.award(it)
                }
            awards.zipWithNext().forEach { (a, b) -> check(b > a) { "$awards" } }
            check(first.award(CraftKind.DART) > first.award(CraftKind.BUG))
            for (kind in CraftKind.entries) {
                val later = (0 until Galaxy.SYSTEMS).map { Battle(1, 1, level = it).award(kind) }
                later.zipWithNext().forEach { (a, b) -> check(b > a) { "$kind: $later" } }
            }
        }

        "with the carrier gone, its minions go wild: they close in on her and fire far faster" {
            checkAll(10, Arb.long()) { seed ->
                var b = Battle(1, seed).copy(x = 0.7f, y = 0.7f)
                // Bounded: a carrier that never sends minions must fail here, not hang.
                while (
                    b.crafts.count { it.kind == CraftKind.MINION } < 2 && b.tick < THREE_MINUTES
                ) {
                    b = b.step(FlightInput())
                }
                check(b.crafts.count { it.kind == CraftKind.MINION } >= 2) {
                    "seed $seed: no minions"
                }
                fun shots(from: Battle): Pair<Int, Float> {
                    var w = from
                    val gap0 =
                        w.crafts
                            .filter { it.kind == CraftKind.MINION }
                            .sumOf { abs(it.lx - 0.7f).toDouble() }
                    repeat(4 * Battle.RATE) { _ -> w = w.step(FlightInput()) }
                    val gap1 =
                        w.crafts
                            .filter { it.kind == CraftKind.MINION }
                            .sumOf { abs(it.lx - 0.7f).toDouble() }
                    return (w.enemyFired - from.enemyFired) to (gap0 - gap1).toFloat()
                }
                val tame = b.copy(crafts = b.crafts.filter { it.kind == CraftKind.MINION })
                val down =
                    b.copy(
                        crafts =
                            b.crafts.map {
                                if (it.kind == CraftKind.CARRIER)
                                    it.copy(hits = 0, poppedAt = b.tick)
                                else it
                            }
                    )
                val (wildShots, closed) = shots(down.step(FlightInput()))
                val (tameShots, _) = shots(tame)
                check(
                    down
                        .step(FlightInput())
                        .crafts
                        .filter { it.kind == CraftKind.MINION }
                        .all { it.wild }
                )
                check(wildShots > tameShots * 2) {
                    "seed $seed: $wildShots wild vs $tameShots tame shots"
                }
                check(closed > 0.2f) { "seed $seed: closed in only $closed" }
            }
        }

        "a won fight lasts a moment past the last pop, so the burst is seen" {
            var b = Battle(1, 1)
            while (!b.won && b.tick < THREE_MINUTES) b = b.step(spacePilot(b))
            check(b.won)
            val last = b.crafts.maxOf { it.poppedAt ?: 0L }
            check(b.tick - last >= Battle.RATE) { "won ${b.tick - last} ticks after the last pop" }
        }

        "raiders on a planet fire at her, every second and a half each while they come" {
            // Ten planets, twenty seconds each: about nine shots each (a beat twice as slow, half).
            val shots =
                (1L..10L).sumOf { seed ->
                    var s = Surface.make(Mission.RESCUE, 4, 2, seed)
                    repeat(20 * Battle.RATE) { _ -> s = s.step(FlightInput()) }
                    s.enemyFired
                }
            check(shots >= 70) { "only $shots shots on ten planets in twenty seconds each" }
        }

        "the fight's bar starts full and falls with each of the fleet's craft, or each bug, popped" {
            var b = Battle(4, 1)
            b.left shouldBe 1f
            while (!b.won && b.tick < THREE_MINUTES) {
                val before = b
                b = b.step(spacePilot(b))
                val mainPopped = b.crafts.count { !it.flying && it.kind != CraftKind.MINION }
                if (
                    mainPopped > before.crafts.count { !it.flying && it.kind != CraftKind.MINION }
                ) {
                    check(b.left < before.left)
                }
            }
            b.left shouldBe 0f
            val bug = Craft(CraftKind.BUG, 0f, 0f, 0)
            val swarm =
                Battle(20, 1, swarm = true, crafts = List(5) { bug.copy(hits = 0, poppedAt = 0) })
            swarm.left shouldBe 0.75f
        }

        "her cannons fire at most four times a second" {
            var b = Battle(5, 1)
            val fired = mutableListOf<Long>()
            repeat(Battle.RATE * 2) {
                val before = b
                b = b.step(FlightInput(fireLeft = true, fireRight = true))
                if (b.fired > before.fired) fired += before.tick
            }
            fired.zipWithNext().forEach { (a, c) -> check(c - a >= Battle.RATE / 4) }
            check(fired.size >= 7)
        }

        "a careful pilot completes every planet mission" {
            checkAll(60, Arb.long(), Arb.int(0, Galaxy.SYSTEMS - 1)) { seed, n ->
                for (mission in Mission.entries) {
                    val raiders = if (mission == Mission.DOCK) 0 else 2 + n
                    val friends = if (mission == Mission.RESCUE) 3 + n / 2 else 0
                    var s = Surface.make(mission, raiders, friends, seed)
                    repeat(THREE_MINUTES) { if (!s.done && !s.lost) s = s.step(groundPilot(s)) }
                    check(s.done) { "$mission seed $seed system $n not done; energy ${s.energy}" }
                }
            }
        }

        "a friend missed comes round again, and nothing starts over" {
            var s = Surface.make(Mission.RESCUE, 0, 1, 7)
            // Steer away from the friend for one pass, then towards it.
            val friend = s.things.single()
            val away = if (friend.lx > 0) -1f else 1f
            repeat((Battle.RATE / Surface.SPEED).toInt() + 30) {
                s = s.step(FlightInput(steerX = away))
            }
            s.done shouldBe false
            repeat(3 * (Battle.RATE / Surface.SPEED).toInt()) {
                if (!s.done) s = s.step(groundPilot(s))
            }
            s.done shouldBe true
            s.picked shouldBe 1
        }

        "a jump never fails; keeping the images together saves fuel" {
            var steady = Warp(Cell(1, 1))
            var still = Warp(Cell(1, 1))
            repeat(Warp.TICKS.toInt()) {
                // Steering towards together: against how far apart they are.
                steady = steady.step(FlightInput(steerX = (steady.apart * 3f).coerceIn(-1f, 1f)))
                still = still.step(FlightInput())
            }
            steady.done shouldBe true
            still.done shouldBe true
            check(steady.fuel < still.fuel) { "${steady.fuel} vs ${still.fuel}" }
            check(steady.fuel in Warp.FUEL..2 * Warp.FUEL && still.fuel in Warp.FUEL..2 * Warp.FUEL)
        }

        "tilting the right edge down steers right, the top edge away steers up, every way the screen is turned" {
            val g = 9.8f
            val level = 0f to 0f
            for (rotation in 0..3) {
                // The gravity the sensor reads, in the device's own axes, for a screen-axis
                // gravity.
                fun device(sx: Float, sy: Float): Pair<Float, Float> =
                    (0..1)
                        .flatMap { listOf(it) }
                        .let {
                            when (rotation) {
                                0 -> sx to sy
                                1 -> sy to -sx
                                2 -> -sx to -sy
                                else -> -sy to sx
                            }
                        }
                val (rx, ry) = device(-0.4f * g, 0f)
                val right = Tilt.steer(Tilt.screen(rx, ry, rotation), level)
                check(right.first > 0f && right.second == 0f) {
                    "rotation $rotation: right is $right"
                }
                val (ux, uy) = device(0f, -0.4f * g)
                val up = Tilt.steer(Tilt.screen(ux, uy, rotation), level)
                check(up.second > 0f && up.first == 0f) { "rotation $rotation: up is $up" }
                Tilt.steer(Tilt.screen(0.2f, 0.2f, rotation), level) shouldBe (0f to 0f)
            }
        }
    })
