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
                // Bounded by game time too: a fight that cannot be won must fail here, not hang.
                while (!s.lit && guard++ < 400 && s.tick < 40L * 60 * Battle.RATE) {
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

        "a fight won cheers a moment before the map" {
            checkAll(10, Arb.long()) { seed ->
                val s = Session(seed)
                val fleet = s.reachable().firstOrNull { c -> s.state.fleets.any { it.at == c } }
                if (fleet != null) {
                    s.tap(fleet)
                    var n = 0
                    while (s.mode !is Mode.Cheering && n++ < 4 * 60 * Battle.RATE) {
                        val m = s.mode
                        s.step(if (m is Mode.Fighting) spacePilot(m.battle) else FlightInput())
                    }
                    s.mode.shouldBeInstanceOf<Mode.Cheering>()
                    // A cheer of between one and three seconds, then the map.
                    var cheer = 0
                    while (s.mode is Mode.Cheering && cheer < 10 * Battle.RATE) {
                        s.step(FlightInput())
                        cheer++
                    }
                    check(cheer in Battle.RATE..3 * Battle.RATE) { "a cheer of $cheer ticks" }
                    s.mode shouldBe Mode.Map
                }
            }
        }

        "docking fills the tank evenly over three and a half seconds, then she blasts off" {
            checkAll(10, Arb.long()) { seed ->
                val s = Session(seed)
                if (s.here.home in s.reachable()) {
                    s.tap(s.here.home)
                    var n = 0
                    while (s.mode !is Mode.Refuelling && n++ < 60 * Battle.RATE) {
                        val m = s.mode
                        s.step(if (m is Mode.Landing) groundPilot(m.surface) else FlightInput())
                    }
                    s.mode.shouldBeInstanceOf<Mode.Refuelling>()
                    val start = s.fuel
                    check(start < Session.FULL)
                    var last = start
                    var heard = 0
                    var ticks = 0
                    while (s.mode is Mode.Refuelling && ticks < 10 * Battle.RATE) {
                        s.step(FlightInput()) { h -> if (h == Happened.REFUELLED) heard++ }
                        ticks++
                        check(s.fuel >= last) { "fuel ${s.fuel} after $last" }
                        if (s.mode is Mode.Refuelling) check(s.fuel > last && s.fuel < Session.FULL)
                        last = s.fuel
                    }
                    // Three to four seconds of fuel flowing in.
                    check(ticks in 3 * Battle.RATE..4 * Battle.RATE) { "refuelled in $ticks ticks" }
                    s.fuel shouldBe Session.FULL
                    heard shouldBe 1
                    val off = s.mode
                    off.shouldBeInstanceOf<Mode.BlastOff>()
                    off.alarm shouldBe false
                    repeat(Session.BLAST_TICKS.toInt()) { s.step(FlightInput()) }
                    s.mode shouldBe Mode.Map
                }
            }
        }

        "shooting the fuel depot: an alarm, she blasts off with no fuel, and it stays out until she wins a fight" {
            checkAll(10, Arb.long()) { seed ->
                val s = Session(seed)
                if (s.here.home in s.reachable()) {
                    s.tap(s.here.home)
                    var hit = 0
                    var n = 0
                    while (s.mode !is Mode.BlastOff && n++ < 60 * Battle.RATE) {
                        val m = s.mode
                        val input =
                            if (m is Mode.Landing) {
                                val dock = m.surface.things.first { it.kind == GroundKind.DOCK }
                                val dx = dock.at(m.surface.tick).x - m.surface.x
                                FlightInput(steerX = (dx * 8f).coerceIn(-1f, 1f), fireLeft = true)
                            } else FlightInput()
                        s.step(input) { h -> if (h == Happened.DEPOT_HIT) hit++ }
                    }
                    val off = s.mode
                    off.shouldBeInstanceOf<Mode.BlastOff>()
                    off.alarm shouldBe true
                    hit shouldBe 1
                    s.depotOut shouldBe true
                    val fuel = s.fuel
                    // A longer blast-off than a calm one: two and a half to four seconds.
                    var blast = 0
                    while (s.mode is Mode.BlastOff && blast < 10 * Battle.RATE) {
                        s.step(FlightInput())
                        blast++
                    }
                    check(blast in 5 * Battle.RATE / 2..4 * Battle.RATE) { "blast-off of $blast" }
                    s.mode shouldBe Mode.Map
                    check(s.fuel <= fuel)
                    // Away and back: the depot does not open.
                    val away =
                        s.reachable().firstOrNull { c ->
                            c !in s.here.places && s.state.fleets.none { it.at == c }
                        }
                    if (away != null) {
                        s.tap(away)
                        s.flyUntilMap()
                        s.tap(s.here.home)
                        var out = 0
                        repeat(Warp.TICKS.toInt() + 1) {
                            s.step(FlightInput()) { h -> if (h == Happened.DEPOT_OUT) out++ }
                        }
                        out shouldBe 1
                        s.mode shouldBe Mode.Map
                    }
                    // A fight won opens it again.
                    val fleet = s.reachable().firstOrNull { c -> s.state.fleets.any { it.at == c } }
                    if (fleet != null) {
                        s.tap(fleet)
                        s.flyUntilMap()
                        s.depotOut shouldBe false
                    }
                }
            }
        }

        "a wreck shows a while before the tow truck comes; then home, in about eleven seconds" {
            val s = Session(4)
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
            var towedAt = -1
            var ticks = 0
            while (s.mode is Mode.Towed && ticks < 20 * Battle.RATE) {
                s.step(FlightInput()) { h -> if (h == Happened.TOWED) towedAt = ticks }
                ticks++
            }
            // The moment it happened, then adrift: five seconds or more before the truck.
            check(towedAt in 5 * Battle.RATE..7 * Battle.RATE) { "the tow truck came at $towedAt" }
            check(ticks in 10 * Battle.RATE..13 * Battle.RATE) { "home after $ticks ticks" }
        }

        "away a few minutes, she comes back to a new bug swarm or two; never too many" {
            checkAll(20, Arb.long()) { seed ->
                fun swarms(s: Session) = s.state.fleets.count { it.swarm }
                val s = Session(seed)
                val before = swarms(s)
                s.infest(1)
                swarms(s) shouldBe before
                var heard = 0
                s.infest(5) { if (it == Happened.INFESTED) heard++ }
                swarms(s) shouldBe before + 1
                heard shouldBe 1
                s.infest(60)
                s.infest(60)
                check(swarms(s) <= 4) { "${swarms(s)} swarms" }
                val cells = s.state.fleets.map { it.at }
                cells.toSet().size shouldBe cells.size
                for (f in s.state.fleets.filter { it.swarm }) {
                    check(f.at !in s.here.clouds && f.at !in s.here.places && f.at != s.at)
                }
            }
        }

        "out of fuel she stalls; out of energy she is wrecked: each told apart" {
            // Running dry between sectors: a stall.
            val s = Session(4)
            val heard = mutableListOf<Happened>()
            var guard = 0
            while (s.mode !is Mode.Towed && guard++ < 1000) {
                s.flyUntilMap(Warp.TICKS.toInt() + 2)
                val empty =
                    s.reachable().firstOrNull { c ->
                        s.state.fleets.none { it.at == c } && c !in s.here.places
                    }
                s.tap(empty ?: break)
                repeat(Warp.TICKS.toInt() + 1) {
                    s.step(FlightInput(steerX = 1f)) { h -> heard += h }
                }
            }
            s.mode.shouldBeInstanceOf<Mode.Towed>().cause shouldBe Down.FUEL
            check(Happened.STALLED in heard && Happened.WRECKED !in heard)
            // Sitting still in a fight until her energy is gone: a wreck.
            val f = Session(1)
            val fleet = f.reachable().first { c -> f.state.fleets.any { it.at == c && !it.swarm } }
            f.tap(fleet)
            val fightHeard = mutableListOf<Happened>()
            var n = 0
            while (f.mode !is Mode.Towed && n++ < 5 * 60 * Battle.RATE) f.step(FlightInput()) {
                fightHeard += it
            }
            f.mode.shouldBeInstanceOf<Mode.Towed>().cause shouldBe Down.ENERGY
            check(Happened.WRECKED in fightHeard && Happened.STALLED !in fightHeard)
        }

        "the score counts up the moment a craft pops, not only when the fight is won" {
            val s = Session(1)
            val fleet = s.reachable().first { c -> s.state.fleets.any { it.at == c && !it.swarm } }
            s.tap(fleet)
            var n = 0
            while (n++ < 4 * 60 * Battle.RATE) {
                val m = s.mode
                if (m is Mode.Fighting && m.battle.popped > 0) break
                s.step(if (m is Mode.Fighting) spacePilot(m.battle) else FlightInput())
            }
            val m = s.mode
            check(m is Mode.Fighting && !m.battle.won)
            check(s.liveScore > s.score) { "live ${s.liveScore}, banked ${s.score}" }
            s.opponent?.at shouldBe fleet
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
