package org.odclcslkrpb5k.spacewars.core

/**
 * A picture as rows of characters, one per pixel, each looked up in a palette ('.' is clear). The
 * game's art is these grids and nothing else: original by construction, tiny, and checked by a test
 * (every row the same width, every character a color).
 */
class Sprite(val name: String, val rows: List<String>) {
    val width: Int = rows.firstOrNull()?.length ?: 0
    val height: Int = rows.size

    /** ARGB per pixel, row by row, with [palette]. */
    fun pixels(palette: Map<Char, Int> = Sprites.PALETTE): IntArray =
        IntArray(width * height) { i -> palette.getValue(rows[i / width][i % width]) }
}

/** Every picture in the game, and its colors. */
object Sprites {
    val PALETTE: Map<Char, Int> =
        mapOf(
            '.' to 0x00000000,
            'W' to 0xFFFFFFFF.toInt(),
            'K' to 0xFF1A1A2E.toInt(), // dark
            'B' to 0xFF42A5F5.toInt(), // blue
            'b' to 0xFF1565C0.toInt(), // deep blue
            'C' to 0xFF4DD0E1.toInt(), // cyan
            'Y' to 0xFFFFD54F.toInt(), // yellow
            'O' to 0xFFFF8F00.toInt(), // orange
            'R' to 0xFFE53935.toInt(), // red
            'd' to 0xFF8E1B1B.toInt(), // dark red
            'G' to 0xFF66BB6A.toInt(), // green
            'g' to 0xFF2E7D32.toInt(), // dark green
            'P' to 0xFFF06292.toInt(), // pink
            'V' to 0xFF9575CD.toInt(), // violet
            'v' to 0xFF5E35B1.toInt(), // dark violet
            'S' to 0xFFB0BEC5.toInt(), // silver
            's' to 0xFF607D8B.toInt(), // grey
            'E' to 0xFF101010.toInt(), // eye
        )

    /** The beacon unlit: its lamp grey. */
    val DARK_LAMP: Map<Char, Int> = PALETTE + ('Y' to 0xFF607D8B.toInt())

    /** Her ship, seen from behind: a white and blue arrow with orange engines. */
    val SHIP: Sprite =
        Sprite(
            "ship",
            listOf(
                ".......WW.......",
                "......WBBW......",
                "......WBBW......",
                ".....WBCCBW.....",
                "....WBBCCBBW....",
                "...WBBBBBBBBW...",
                "..WBBWBBBBWBBW..",
                ".WBBW.WBBW.WBBW.",
                "WBBW..WOOW..WBBW",
                ".OO...OOOO...OO.",
            ),
        )

    /** A bug swarm on the map: a green mantis seen from above, two pairs of pale wings. */
    val BUG: Sprite =
        Sprite(
            "bug",
            listOf(
                "..G........G..",
                "...G......G...",
                "....GGGGGG....",
                "...YGGGGGGY...",
                ".G...gGGg...G.",
                "G....gGGg....G",
                ".CCC.gGGg.CCC.",
                "CWWCCgGGgCCWWC",
                ".CCC.gGGg.CCC.",
                "CWWCCgGGgCCWWC",
                ".CCC.gGGg.CCC.",
                ".....gGGg.....",
                "......gg......",
            ),
        )

    /** The fuel can by the fuel bar: yellow, marked with a cross. */
    val FUEL: Sprite =
        Sprite(
            "fuel",
            listOf(
                "..OOO...",
                ".OYYYO..",
                "OYYYYYOO",
                "OYKYKYYO",
                "OYYKYYYO",
                "OYKYKYYO",
                "OYYYYYYO",
                ".OOOOOO.",
            ),
        )

    /** The hints' ghost hand: a pointing finger (its tip at the top, column 4 to 5). */
    val HAND: Sprite =
        Sprite(
            "hand",
            listOf(
                "....ss......",
                "...sWWs.....",
                "...sWWs.....",
                "...sWWs.....",
                "...sWWsss...",
                "...sWWsWWss.",
                ".sssWWsWWsWs",
                "sWWsWWWWWWWs",
                "sWWWWWWWWWWs",
                ".sWWWWWWWWWs",
                "..sWWWWWWWs.",
                "...sWWWWWWs.",
                "....sWWWWs..",
                "....ssssss..",
            ),
        )

    /** A robot drone: a silver saucer with a yellow visor. */
    val DRONE: Sprite =
        Sprite(
            "drone",
            listOf(
                "....SSSS....",
                "..SSSSSSSS..",
                ".SSEYYYYESS.",
                "SSSSSSSSSSSS",
                ".sSsSsSsSsS.",
                "..ssssssss..",
                "...R....R...",
                "............",
            ),
        )

    /** A robot dart: a red arrowhead, quicker than a drone. */
    val DART: Sprite =
        Sprite(
            "dart",
            listOf(
                ".....RR.....",
                "....RRRR....",
                "...RRYYRR...",
                "..RRRRRRRR..",
                ".RRsRRRRsRR.",
                "RRs..RR..sRR",
                "Rs........sR",
                "............",
            ),
        )

    /** A fleet's carrier: a big violet ship with a launch bay in its middle. */
    val CARRIER: Sprite =
        Sprite(
            "carrier",
            listOf(
                "........VVVVVVVV........",
                ".....VVVVVVVVVVVVVV.....",
                "...VVVYYVVVVVVVVYYVVV...",
                ".VVVVVVVVVVVVVVVVVVVVVV.",
                "VVvVvVvVKKKKKKKKvVvVvVvV",
                "VVVVVVVVKSSSSSSKVVVVVVVV",
                ".vvvvvvvKSSSSSSKvvvvvvv.",
                "..vvvvvvKKKKKKKKvvvvvv..",
                "....vvvvvvvvvvvvvvvv....",
                ".....OO..........OO.....",
                "....O..O........O..O....",
            ),
        )

    /** A carrier's minion: a small violet craft. */
    val MINION: Sprite =
        Sprite(
            "minion",
            listOf(
                "..VVVV..",
                ".VYYYYV.",
                "VVVVVVVV",
                ".v.vv.v.",
                "..O..O..",
            ),
        )

    /** A robot raider on a planet: a little green walker. */
    val RAIDER: Sprite =
        Sprite(
            "raider",
            listOf(
                "....GGGG....",
                "...GGGGGG...",
                "..GGEGGEGG..",
                "..GGGGGGGG..",
                "...gggggg...",
                "..gGGGGGGg..",
                ".gGGGGGGGGg.",
                ".g.GGGGGG.g.",
                "...G....G...",
                "..gg....gg..",
            ),
        )

    /** A stranded friend, waving both arms. */
    val FRIEND: Sprite =
        Sprite(
            "friend",
            listOf(
                "P......P",
                ".P.YY.P.",
                "..PYYP..",
                "...YY...",
                "..PPPP..",
                "..PPPP..",
                "...PP...",
                "..P..P..",
                "..P..P..",
                ".PP..PP.",
            ),
        )

    /** Her planet's dock: a landing pad with lights. */
    val DOCK: Sprite =
        Sprite(
            "dock",
            listOf(
                "SSSSSSSSSSSSSSSS",
                "SYYSSSSSSSSSSYYS",
                "SYYSKKKKKKKKSYYS",
                "SSSSKCCCCCCKSSSS",
                "SSSSKCCCCCCKSSSS",
                "SYYSKKKKKKKKSYYS",
                "SYYSSSSSSSSSSYYS",
                "SSSSSSSSSSSSSSSS",
            ),
        )

    /** Her planet on the map: blue seas and green land. */
    val HOME: Sprite =
        Sprite(
            "home",
            listOf(
                "....BBBB....",
                "..BBGGBBBB..",
                ".BBGGGBBBBB.",
                ".BGGGBBBGGB.",
                "BBBGBBBGGGBB",
                "BBBBBBGGGGBB",
                "BBGBBBBGGBBB",
                "BGGGBBBBBBBB",
                ".BGGBBBBBGB.",
                ".BBBBBBBGGB.",
                "..BBBBBBBB..",
                "....BBBB....",
            ),
        )

    /** A planet with friends stranded on it: orange and dusty. */
    val STRANDED: Sprite =
        Sprite(
            "stranded",
            listOf(
                "....OOOO....",
                "..OOYYOOOO..",
                ".OOYYYOOOOO.",
                ".OYYYOOOYYO.",
                "OOOYOOOYYYOO",
                "OOOOOOYYYYOO",
                "OOYOOOOYYOOO",
                "OYYYOOOOOOOO",
                ".OYYOOOOOYO.",
                ".OOOOOOOYYO.",
                "..OOOOOOOO..",
                "....OOOO....",
            ),
        )

    /** The gate to the next system: a ring of light. */
    val GATE: Sprite =
        Sprite(
            "gate",
            listOf(
                "....CCCC....",
                "..CC....CC..",
                ".C..WWWW..C.",
                ".C.W....W.C.",
                "C.W......W.C",
                "C.W......W.C",
                "C.W......W.C",
                "C.W......W.C",
                ".C.W....W.C.",
                ".C..WWWW..C.",
                "..CC....CC..",
                "....CCCC....",
            ),
        )

    /** The beacon at the journey's end: a tower with a lamp (Y lit, s dark). */
    val BEACON: Sprite =
        Sprite(
            "beacon",
            listOf(
                "...YY...",
                "..YYYY..",
                "..YYYY..",
                "...SS...",
                "..SSSS..",
                "..SKKS..",
                "..SSSS..",
                "..SKKS..",
                ".SSSSSS.",
                ".SSKKSS.",
                ".SSSSSS.",
                "SSSSSSSS",
            ),
        )

    /** An asteroid cloud: grey rocks that block the way. */
    val CLOUD: Sprite =
        Sprite(
            "cloud",
            listOf(
                "..s....S....",
                ".SSs..sSSs..",
                "..s..SSsSS.s",
                "s...SsSSs..S",
                ".SS..sSs..SS",
                "SsSs.....sSs",
                ".SS...s...S.",
                "....SSs.....",
            ),
        )

    /** The best score's trophy, in gold. */
    val TROPHY: Sprite =
        Sprite(
            "trophy",
            listOf(
                ".YYYYYYYYYY.",
                "YYOYYYYYYOYY",
                "Y.OYYYYYYO.Y",
                "Y..OYYYYO..Y",
                ".Y.OYYYYO.Y.",
                "..YOYYYYOY..",
                "....OYYO....",
                ".....YY.....",
                ".....YY.....",
                "...OOOOOO...",
                "...YYYYYY...",
                "..OOOOOOOO..",
            ),
        )

    /** A rescued planet blooms: the stranded planet's dust turned green. */
    val BLOOMED: Map<Char, Int> =
        PALETTE + mapOf('O' to 0xFF2E7D32.toInt(), 'Y' to 0xFF9CCC65.toInt())

    /** A craft's picture, by [CraftKind]: a `when`, so a kind without one does not compile. */
    fun of(kind: CraftKind): Sprite =
        when (kind) {
            CraftKind.DRONE -> DRONE
            CraftKind.DART -> DART
            CraftKind.CARRIER -> CARRIER
            CraftKind.MINION -> MINION
            CraftKind.BUG -> BUG
        }

    /** A thing on a planet's ground, by [GroundKind]. */
    fun of(kind: GroundKind): Sprite =
        when (kind) {
            GroundKind.RAIDER -> RAIDER
            GroundKind.FRIEND -> FRIEND
            GroundKind.DOCK -> DOCK
        }

    /** A place on the star map, by [Place]. */
    fun of(place: Place): Sprite =
        when (place) {
            Place.HOME -> HOME
            Place.RESCUE -> STRANDED
            Place.GATE -> GATE
            Place.BEACON -> BEACON
        }

    val ALL: List<Sprite> =
        listOf(
            SHIP,
            DRONE,
            DART,
            CARRIER,
            MINION,
            BUG,
            FUEL,
            HAND,
            RAIDER,
            FRIEND,
            DOCK,
            HOME,
            STRANDED,
            GATE,
            BEACON,
            CLOUD,
            TROPHY,
        )
}
