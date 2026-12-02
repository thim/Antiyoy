package antiyoy.core

/**
 * Saves a match as plain text: the config (the map is regenerated from its seed, which fixes which hexes
 * exist) followed by a [Snapshot] of everything that changed since.
 */
object SaveGame {
    private const val HEADER = "antiyoy-save 1"

    fun encode(game: Game): String = encodeAs(game, game.config)

    private fun encodeAs(game: Game, c: GameConfig): String {
        val cfg = listOf(c.fractionsQuantity, c.playersNumber, c.difficulty, c.levelSize, c.seed, c.genProvinces, if (c.newPieces) 1 else 0, if (c.newRules) 1 else 0, if (c.fogOfWar) 1 else 0, if (c.archipelago) 1 else 0, if (c.customMap) 1 else 0)
        val layout = if (c.customMap) layoutLine(game) + "\n" else ""
        return HEADER + "\n" + cfg.joinToString(" ") + "\n" + layout + game.takeSnapshot().encode()
    }

    /** Custom maps: the water that matters (shallows) and the fishing hexes; land is in the snapshot itself. */
    private fun layoutLine(game: Game): String {
        val all = game.field.cells.flatMap { it.asIterable() }
        fun list(f: (Hex) -> Boolean) = all.filter(f).joinToString(",") { "${it.index1}.${it.index2}" }
        return "map " + list { it.shallow } + "|" + list { it.fishing }
    }

    private fun parseCells(text: String): Set<Pair<Int, Int>> =
        text.split(',').filter { it.isNotBlank() }.map { c -> c.split('.').let { it[0].toInt() to it[1].toInt() } }.toSet()

    /** A copy of [game] with another config (same map and pieces), e.g. the editor's map turned into a match. */
    fun copy(game: Game, config: GameConfig): Game? = decode(encodeAs(game, config))

    /** The saved match, or null when the text is not a valid save (old format, damaged, ...). */
    fun decode(text: String): Game? = try {
        val lines = text.split('\n')
        require(lines[0] == HEADER)
        val v = lines[1].trim().split(' ')
        val config = GameConfig(
            fractionsQuantity = v[0].toInt(), playersNumber = v[1].toInt(), difficulty = v[2].toInt(),
            levelSize = v[3].toInt(), seed = v[4].toLong(), genProvinces = v[5].toInt(), newPieces = v[6] == "1",
            newRules = v.getOrNull(7)?.let { it == "1" } ?: (v[6] == "1"),
            fogOfWar = v.getOrNull(8) == "1",
            archipelago = v.getOrNull(9) == "1",
            customMap = v.getOrNull(10) == "1",
        )
        if (config.customMap) {
            require(lines[2].startsWith("map "))
            val (shallows, fishing) = lines[2].removePrefix("map ").split('|').let { parseCells(it[0]) to parseCells(it.getOrElse(1) { "" }) }
            val snapshot = Snapshot.decode(lines.drop(3))
            val game = Game(config)
            game.applyLayout(snapshot.landCells(), snapshot.bridgeCells(), shallows, fishing)
            game.restore(snapshot)
            game
        } else {
            val game = Game.create(config)
            val snapshot = Snapshot.decode(lines.drop(2))
            require(snapshot.coversExactly(game))
            game.restore(snapshot)
            game
        }
    } catch (e: Exception) {
        null
    }
}
