package org.odclcslkrpb5k.spacewars.core

/**
 * Her ship as a little model of cubes, so it can be drawn from any side: built from the top-down
 * picture [Sprites.SHIP] (its rows from the nose back, two cubes thick: the picture's colors on
 * top, a darker belly below, the cockpit raised).
 */
object ShipModel {
    // Before the cubes: an object's properties are set up in order.
    /** The belly under each top color: blue hull deep blue, white trim grey. */
    private val BELLY_OF = mapOf('B' to 'b', 'W' to 's', 'C' to 'b')

    /** Her ship's cubes (flames apart). */
    val VOXELS: List<Voxel> =
        Voxels.fromTop(Sprites.SHIP.rows, BELLY_OF, 2, towards = false).let { cubes ->
            cubes + cubes.filter { it.color == 'C' && it.y > 0f }.map { it.copy(y = CANOPY) }
        }

    /** Her engines: the picture's last row of orange cubes, where the flames come out. */
    val ENGINES: List<Voxel> =
        Sprites.SHIP.rows
            .last()
            .withIndex()
            .filter { it.value == 'O' }
            .map { (c, _) ->
                Voxel(c - (Sprites.SHIP.width - 1) / 2f, 0f, -(Sprites.SHIP.height - 1) / 2f, 'O')
            }

    /** Flames behind each engine [lengths] cubes long (a yellow core, orange beyond). */
    fun flames(lengths: List<Int>): List<Voxel> =
        ENGINES.zip(lengths).flatMap { (e, n) ->
            (1..n).map { k -> Voxel(e.x, e.y, e.z - k, if (k <= (n + 1) / 2) 'Y' else 'O') }
        }

    private const val CANOPY = 1.5f
}
