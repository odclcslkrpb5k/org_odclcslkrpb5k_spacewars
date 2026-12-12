package org.odclcslkrpb5k.spacewars.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class EnemyModelsTest :
    StringSpec({
        "every craft's model is small enough to draw many of at once" {
            for (kind in CraftKind.entries) {
                val n = EnemyModels.of(kind, 0).size
                check(n in 1..MOST_CUBES) { "$kind: $n cubes" }
            }
        }

        "darts and the carrier face her: the dart's cockpit and the carrier's bay are at the front" {
            // Nearer the camera is lower z: the front of a craft coming at her.
            val dart = EnemyModels.DART
            check(dart.filter { it.color == 'Y' }.all { it.z < 0f }) { "dart cockpit behind" }
            val bay = EnemyModels.CARRIER.filter { it.color == 'K' }
            check(bay.isNotEmpty() && bay.all { it.z < 0f }) { "carrier bay behind" }
        }

        "the saucers are round: turned a quarter, a drone is the same" {
            for (saucer in listOf(EnemyModels.DRONE, EnemyModels.MINION)) {
                val cubes = saucer.map { Triple(it.x + 0f, it.y, it.z + 0f) }.toSet()
                saucer.map { Triple(it.z, it.y, -it.x + 0f) }.toSet() shouldBe cubes
            }
        }

        "the mantis bug has two pairs of wings on both sides, and they beat" {
            val bug = EnemyModels.bug(0)
            val wings = bug.filter { it.color == 'W' || it.color == 'C' }
            for (side in listOf(-1f, 1f)) {
                val mine = wings.filter { it.x * side > 1f }
                // The front pair at the thorax, the rear pair behind it: two separate spans.
                val zs = mine.map { it.z }.toSet()
                check(zs.min() < 1.5f && zs.max() > 1.5f) { "side $side: wings at $zs" }
            }
            check(EnemyModels.bug(2) != bug) { "the wings did not move" }
            check(bug.any { it.color == 'Y' && it.z < 0f }) { "no eyes at the front" }
        }
    })

private const val MOST_CUBES = 450
