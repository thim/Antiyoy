import antiyoy.core.*
import korlibs.image.color.*
import korlibs.korge.*
import korlibs.korge.service.storage.*
import korlibs.korge.view.*
import korlibs.math.geom.*
import korlibs.time.*
import kotlin.coroutines.coroutineContext

suspend fun main() = Korge(
    windowSize = Size(720, 1280),
    title = "Antiyoy",
    backgroundColor = Colors["#1e4a7a"],
    displayMode = KorgeDisplayMode.NO_SCALE,
) {
    PointerInput.install(this)
    val assets = Assets.load()
    assets.context = coroutineContext
    App(this, assets).showMenu()
}

/** Switches between the menu and a running match. */
class App(val stage: Stage, val assets: Assets) {
    private val storage get() = stage.views.storage

    var settings = MenuSettings.decode(storage.getOrNull(KEY_SETTINGS)).also { assets.soundEnabled = it.sound }
        set(value) {
            field = value
            storage[KEY_SETTINGS] = value.encode()
        }

    /** Defense badges on the map (kept between matches). */
    var showDefense = false

    /** Attack badges over soldiers (kept between matches). */
    var showAttack = false
    private var current: View? = null

    fun showMenu() {
        current?.removeFromParent()
        PointerInput.gestureTarget = null
        current = MenuScreen(this).addTo(stage)
    }

    /** The interrupted match, if any (loaded lazily, null when the save is missing or unreadable). */
    fun savedGame(): Game? = storage.getOrNull(KEY_SAVE)?.let { SaveGame.decode(it) }

    fun hasSave() = storage.getOrNull(KEY_SAVE) != null

    fun saveGame(game: Game) {
        storage[KEY_SAVE] = game.save()
    }

    fun clearSave() {
        storage.remove(KEY_SAVE)
    }

    fun continueGame() {
        val game = savedGame()
        if (game == null) {
            clearSave()
            showMenu()
            return
        }
        current?.removeFromParent()
        current = GameScreen(this, game).addTo(stage)
    }

    private fun configFrom(s: MenuSettings) = GameConfig(
        fractionsQuantity = s.colors,
        playersNumber = s.humans,
        difficulty = s.difficulty,
        levelSize = LevelSize.ALL[s.sizeIndex],
        seed = DateTime.nowUnixMillisLong(),
        newPieces = s.newPieces,
        fogOfWar = s.fog,
        archipelago = s.archipelago,
    )

    fun startGame(s: MenuSettings) {
        settings = s
        clearSave()
        current?.removeFromParent()
        current = GameScreen(this, Game.create(configFrom(s))).addTo(stage)
    }

    // ---------------------------------------------------------------- map editor

    /** Opens the map being edited (kept in storage), or a random one from the menu's choices the first time. */
    fun openEditor() {
        val editor = storage.getOrNull(KEY_EDITOR)?.let { MapEditor.load(it) } ?: MapEditor.generated(configFrom(settings))
        showEditor(editor)
    }

    /** Starts over with a random map ([random]) or an empty sea, of the size, colors and terrain chosen in the menu. */
    fun newEditorMap(random: Boolean) {
        val c = configFrom(settings)
        val editor = if (random) MapEditor.generated(c) else MapEditor.blank(c)
        saveEditor(editor)
        showEditor(editor)
    }

    private fun showEditor(editor: MapEditor) {
        current?.removeFromParent()
        current = GameScreen(this, editor.game, editor).addTo(stage)
    }

    fun saveEditor(editor: MapEditor) {
        storage[KEY_EDITOR] = editor.save()
    }

    /** A match on the edited map with the menu's players, AI level and fog. False when the map isn't ready. */
    fun playEditedMap(editor: MapEditor): Boolean {
        val match = editor.toMatch(configFrom(settings)) ?: return false
        clearSave()
        current?.removeFromParent()
        current = GameScreen(this, match).addTo(stage)
        return true
    }
}

const val KEY_EDITOR = "antiyoy.editor"

const val KEY_SETTINGS = "antiyoy.settings"
const val KEY_SAVE = "antiyoy.save"

data class MenuSettings(
    val sizeIndex: Int = 1,
    val colors: Int = 5,
    val humans: Int = 1,
    val difficulty: Int = Difficulty.NORMAL,
    val newPieces: Boolean = true,
    val sound: Boolean = true,
    val fog: Boolean = false,
    val archipelago: Boolean = false,
) {
    fun encode() = listOf(sizeIndex, colors, humans, difficulty, if (newPieces) 1 else 0, if (sound) 1 else 0, if (fog) 1 else 0, if (archipelago) 1 else 0).joinToString(" ")

    companion object {
        fun decode(text: String?): MenuSettings {
            val v = text?.split(' ')?.mapNotNull { it.toIntOrNull() } ?: return MenuSettings()
            if (v.size < 6) return MenuSettings()
            val colors = v[1].coerceIn(2, 7)
            return MenuSettings(v[0].coerceIn(0, 3), colors, v[2].coerceIn(0, colors), v[3].coerceIn(0, 4), v[4] == 1, v[5] == 1, v.getOrNull(6) == 1, v.getOrNull(7) == 1)
        }
    }
}
