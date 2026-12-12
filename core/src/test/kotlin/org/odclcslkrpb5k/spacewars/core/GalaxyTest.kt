package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

class GalaxyTest :
    StringSpec({
        "every system: in on the left, out on the right, her planet, and the beacon at the end" {
            checkAll(200, Arb.long()) { seed ->
                val systems = Galaxy.make(seed)
                systems.size shouldBe Galaxy.SYSTEMS
                systems.forEachIndexed { n, s ->
                    s.entry.x shouldBe 0
                    s.exit.x shouldBe Galaxy.COLS - 1
                    s.places.values.count { it == Place.HOME } shouldBe 1
                    val exit = if (n == Galaxy.SYSTEMS - 1) Place.BEACON else Place.GATE
                    s.places[s.exit] shouldBe exit
                    check(s.places.values.count { it == Place.GATE || it == Place.BEACON } == 1)
                }
            }
        }

        "in every system every open sector can be reached: she is never shut in" {
            checkAll(200, Arb.long()) { seed ->
                for (s in Galaxy.make(seed)) {
                    val reached = mutableSetOf(s.entry)
                    val queue = ArrayDeque(listOf(s.entry))
                    while (queue.isNotEmpty()) {
                        for (n in Galaxy.neighbours(queue.removeFirst())) {
                            if (s.inside(n) && n !in s.clouds && reached.add(n)) queue.addLast(n)
                        }
                    }
                    for (y in 0 until Galaxy.ROWS) for (x in 0 until Galaxy.COLS) {
                        val c = Cell(x, y)
                        if (c !in s.clouds)
                            check(c in reached) { "seed $seed system ${s.number}: $c shut in" }
                    }
                }
            }
        }

        "fleets, clouds and places never share a sector, and no fleet waits beside the way in" {
            checkAll(200, Arb.long()) { seed ->
                for (s in Galaxy.make(seed)) {
                    val fleetCells = s.fleets.map { it.at }
                    fleetCells.toSet().size shouldBe fleetCells.size
                    for (c in fleetCells) {
                        check(c !in s.clouds && c !in s.places && c != s.entry)
                        check(c !in Galaxy.neighbours(s.entry))
                    }
                    check(s.clouds.none { it in s.places || it == s.entry })
                }
            }
        }

        "systems get harder: bigger fleets, and roaming ones after the first" {
            checkAll(Arb.long()) { seed ->
                val systems = Galaxy.make(seed)
                systems.first().fleets.none { it.roams } shouldBe true
                systems.drop(1).all { s -> s.fleets.any { it.roams } } shouldBe true
                systems
                    .map { s -> s.fleets.maxOf { it.size } }
                    .zipWithNext()
                    .forEach { (a, b) -> check(b > a) }
            }
        }

        "a system is made the same every time from its seed" {
            checkAll(Arb.long()) { seed -> Galaxy.make(seed) shouldBe Galaxy.make(seed) }
        }

        "every system has one bug swarm, needing more bugs popped in each later system" {
            checkAll(30, Arb.long()) { seed ->
                val sizes =
                    Galaxy.make(seed).map { system ->
                        val swarms = system.fleets.filter { it.swarm }
                        swarms.size shouldBe 1
                        check(!swarms.single().roams)
                        swarms.single().size
                    }
                sizes.zipWithNext().forEach { (a, b) -> check(b > a) { "$sizes" } }
                sizes.first() shouldBe Galaxy.SMALLEST_SWARM
            }
        }
    })
