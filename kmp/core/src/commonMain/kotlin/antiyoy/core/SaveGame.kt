package antiyoy.core

/**
 * Saves a match as plain text: the config (the map is regenerated from its seed, which fixes which hexes
 * exist) followed by a [Snapshot] of everything that changed since.
 */
object SaveGame {
    private const val HEADER = "antiyoy-save 1"

    fun encode(game: Game): String {
        val c = game.config
        val cfg = listOf(c.fractionsQuantity, c.playersNumber, c.difficulty, c.levelSize, c.seed, c.genProvinces, if (c.newPieces) 1 else 0, if (c.newRules) 1 else 0, if (c.fogOfWar) 1 else 0, if (c.archipelago) 1 else 0)
        return HEADER + "\n" + cfg.joinToString(" ") + "\n" + game.takeSnapshot().encode()
    }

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
        )
        val game = Game.create(config)
        val snapshot = Snapshot.decode(lines.drop(2))
        require(snapshot.coversExactly(game))
        game.restore(snapshot)
        game
    } catch (e: Exception) {
        null
    }
}
