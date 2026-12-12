package org.odclcslkrpb5k.spacewars.core

/**
 * The space tow truck that hauls a wrecked ship home, as a model of cubes built from a side view
 * (facing right): an orange truck with hazard stripes, a cab with a window, a flashing amber light
 * on the roof, a crane boom at the back with a hook, and thruster pods under it. Three cubes deep.
 */
object TowTruck {
    private val SIDE =
        listOf(
            "S..............YY.....",
            ".s............OOOOOO..",
            "..s...........OCCCCO..",
            "...s..........OCCCCOO.",
            "....s.OOOOOOOOOOOOOOOO",
            "....sOKYKYKYKYKYKOOOOO",
            ".....OOOOOOOOOOOOOOOOO",
            "......ss.........ss...",
        )

    /** The truck with its light on, and off (it flashes between them). */
    val LIT: List<Voxel> = build(SIDE)
    val DARK: List<Voxel> =
        build(SIDE.map { it.replace('Y', 'd') }.let { listOf(it[0]) + SIDE.drop(1) })

    /** Where the hook hangs, in the model's cubes (the tow line runs from here). */
    val HOOK: Voxel = LIT.first { it.color == 'S' }

    private fun build(rows: List<String>): List<Voxel> {
        val width = rows.maxOf { it.length }
        return rows.indices.flatMap { r ->
            rows[r]
                .withIndex()
                .filter { it.value != '.' }
                .flatMap { (c, color) ->
                    (0 until DEPTH).map { k ->
                        Voxel(
                            c - (width - 1) / 2f,
                            (rows.size - 1) / 2f - r,
                            k - (DEPTH - 1) / 2f,
                            color,
                        )
                    }
                }
        }
    }

    private const val DEPTH = 3
}
