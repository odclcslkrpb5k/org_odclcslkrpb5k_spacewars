package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

/** Plays the session with careful pilots until it is back on the map (or [limit] ticks). */
private fun Session.flyUntilMap(limit: Int = 4 * 60 * Battle.RATE) {
    var n = 0
    while (mode != Mode.Map && n++ < limit) {
        val input =
            when (val m = mode) {
                is Mode.Fighting -> spacePilot(m.battle)
                is Mode.Landing -> groundPilot(m.surface)
                is Mode.Jumping -> FlightInput(steerX = (m.warp.apart * 3f).coerceIn(-1f, 1f))
                else -> FlightInput()
            }
        step(input)
    }
}

class SessionTest :
    StringSpec({
        "a game begins in the first system, at its way in, on the map, with a full tank" {
            checkAll(Arb.long()) { seed ->
                val s = Session(seed)
                s.system shouldBe 0
                s.at shouldBe s.here.entry
                s.mode shouldBe Mode.Map
                s.fuel shouldBe Session.FULL
            }
        }

        "she can jump only to sectors she can reach: never a cloud, never past a fleet" {
            checkAll(100, Arb.long()) { seed ->
                val s = Session(seed)
                val reach = s.reachable()
                check(reach.none { it in s.here.clouds })
                for (c in s.here.clouds) {
                    s.tap(c)
                    s.mode shouldBe Mode.Map
                }
                check(reach.isNotEmpty())
            }
        }

        "a jump lands her where she tapped; a fleet there means a fight, her planet a dock" {
            checkAll(30, Arb.long()) { seed ->
                val s = Session(seed)
                val target = s.reachable().first()
                s.tap(target)
                s.mode.shouldBeInstanceOf<Mode.Jumping>()
                repeat(Warp.TICKS.toInt() + 1) { s.step(FlightInput()) }
                s.at shouldBe target
                val fleet = s.state.fleets.any { it.at == target }
                when {
                    fleet -> s.mode.shouldBeInstanceOf<Mode.Fighting>()
                    s.here.places[target] == Place.HOME -> s.mode.shouldBeInstanceOf<Mode.Landing>()
                    else -> Unit
                }
                check(s.fuel < Session.FULL)
            }
        }

        "careful pilots cross every system and light the beacon" {
            checkAll(10, Arb.long()) { seed ->
                val s = Session(seed)
                var guard = 0
                while (!s.lit && guard++ < 400) {
                    s.flyUntilMap()
                    if (s.lit) break
                    // Fuel first when low; else the way to the exit; else fight what blocks it.
                    val reach = s.reachable()
                    val target =
                        when {
                            s.fuel < 40f && s.here.home in reach -> s.here.home
                            s.here.exit in reach -> s.here.exit
                            else ->
                                reach.firstOrNull { c -> s.state.fleets.any { it.at == c } }
                                    ?: reach.first()
                        }
                    s.tap(target)
                }
                check(s.lit) { "seed $seed: stuck in system ${s.system}" }
            }
        }

        "a roaming fleet left long enough reaches her planet and attacks it; defending it ends the attack" {
            checkAll(20, Arb.long()) { seed ->
                val s = Session(seed)
                // Through the first gate (no roamers there) by careful flying.
                var guard = 0
                while (s.system == 0 && guard++ < 100) {
                    s.flyUntilMap()
                    // Stop at the first gate: a tap now would already be in the next system.
                    if (s.system != 0) break
                    val reach = s.reachable()
                    s.tap(
                        if (s.here.exit in reach) s.here.exit
                        else
                            reach.firstOrNull { c -> s.state.fleets.any { it.at == c } }
                                ?: reach.first()
                    )
                }
                s.flyUntilMap()
                var alarms = 0
                repeat((12 * Session.ROAM_TICKS).toInt()) {
                    if (s.state.attackers == 0)
                        s.step(FlightInput()) { h -> if (h == Happened.ALARM) alarms++ }
                }
                check(s.state.attackers > 0) {
                    "seed $seed: no attack; system ${s.system} at ${s.at} mode ${s.mode} fleets ${s.state.fleets}"
                }
                alarms shouldBe 1
                if (s.here.home in s.reachable()) {
                    s.tap(s.here.home)
                    s.flyUntilMap()
                    s.state.attackers shouldBe 0
                }
            }
        }

        "running dry tows her home with a full tank: no game over" {
            val s = Session(4)
            // Jump back and forth until the tank is dry.
            var guard = 0
            while (s.mode !is Mode.Towed && guard++ < 1000) {
                s.flyUntilMap(Warp.TICKS.toInt() + 2)
                val empty =
                    s.reachable().firstOrNull { c ->
                        s.state.fleets.none { it.at == c } && c !in s.here.places
                    }
                s.tap(empty ?: break)
                repeat(Warp.TICKS.toInt() + 1) { s.step(FlightInput(steerX = 1f)) }
            }
            s.mode.shouldBeInstanceOf<Mode.Towed>()
            repeat(Session.TOW_TICKS.toInt() + 1) { s.step(FlightInput()) }
            s.mode shouldBe Mode.Map
            s.at shouldBe s.here.home
            s.fuel shouldBe Session.FULL
        }
    })
