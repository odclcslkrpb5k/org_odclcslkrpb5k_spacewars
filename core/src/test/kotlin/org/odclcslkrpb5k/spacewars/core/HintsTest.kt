package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class HintsTest :
    StringSpec({
        "a new player is shown how to tap the map, after a moment, until she has jumped three times" {
            val s = Session(1)
            s.step(FlightInput())
            s.hints.showing shouldBe null
            repeat(2 * Battle.RATE) { s.step(FlightInput()) }
            s.hints.showing shouldBe Hint.TAP_MAP
            repeat(3) {
                s.tap(
                    s.reachable().first { c ->
                        s.state.fleets.none { it.at == c } && c !in s.here.places
                    }
                )
                repeat(Warp.TICKS.toInt() + 2) { _ -> s.step(FlightInput()) }
            }
            s.hints.learned[Hint.TAP_MAP.ordinal] shouldBe 3
            repeat(2 * Battle.RATE) { s.step(FlightInput()) }
            s.hints.showing shouldBe null
        }

        "a learned hint comes back when she seems stuck, and a reset forgets it all" {
            val s = Session(1)
            Hint.entries.forEach { s.hints.learned[it.ordinal] = it.learnedAfter }
            repeat(5 * Battle.RATE) { s.step(FlightInput()) }
            s.hints.showing shouldBe null
            repeat(Hint.TAP_MAP.stuckTicks.toInt()) { s.step(FlightInput()) }
            s.hints.showing shouldBe Hint.TAP_MAP
            s.hints.reset()
            s.hints.learned.all { it == 0 } shouldBe true
        }

        "in a fight she is shown how to tilt, and how to fire; steering and firing teach her" {
            fun intoFight(unlearned: Hint): Session {
                val s = Session(1)
                Hint.entries.forEach { s.hints.learned[it.ordinal] = it.learnedAfter }
                s.hints.learned[unlearned.ordinal] = 0
                val fleet =
                    s.reachable().first { c -> s.state.fleets.any { it.at == c && !it.swarm } }
                s.tap(fleet)
                var n = 0
                while (s.mode !is Mode.Fighting && n++ < 10 * Battle.RATE) s.step(FlightInput())
                repeat(2 * Battle.RATE) { s.step(FlightInput()) }
                s.hints.showing shouldBe unlearned
                return s
            }
            val tilting = intoFight(Hint.TILT)
            repeat(6 * Battle.RATE) { tilting.step(FlightInput(steerX = 1f)) }
            check(tilting.hints.learned[Hint.TILT.ordinal] >= Hint.TILT.learnedAfter) {
                "tilt not learned"
            }
            // (Not firing for this long, the fire hint may come back: she seems stuck at that.)
            tilting.hints.showing shouldNotBe Hint.TILT
            val firing = intoFight(Hint.FIRE)
            repeat(4 * Battle.RATE) { firing.step(FlightInput(fireLeft = true)) }
            check(firing.hints.learned[Hint.FIRE.ordinal] >= Hint.FIRE.learnedAfter) {
                "fire not learned"
            }
            firing.hints.showing shouldBe null
        }
    })
