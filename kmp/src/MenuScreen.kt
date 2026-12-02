import korlibs.image.color.*
import korlibs.image.text.*
import korlibs.korge.view.*
import korlibs.math.geom.*

/** New-game menu: map size, number of colors, human players and AI difficulty. */
class MenuScreen(private val app: App) : Container() {
    private var s = app.settings

    init {
        onStageResized { w, h -> build(w.toDouble(), h.toDouble()) }
    }

    private fun build(w: Double, h: Double) {
        removeChildren()
        val assets = app.assets
        val font = assets.font
        val ui = uiScale(w, h)

        image(assets.background) { size(Size(w, h)) }
        solidRect(w, h, RGBA(0, 0, 0, 0x50))

        // decorative hex strip
        val hexSize = minOf(70 * ui, h * 0.065)
        val colorsShown = s.colors
        val stripW = colorsShown * hexSize * 0.9
        for (i in 0 until colorsShown) {
            image(assets.hexFor(i)) {
                size(Size(hexSize, hexSize * assets.hexAspect))
                xy((w - stripW) / 2 + i * hexSize * 0.9, h * 0.05)
            }
        }
        text(Str.TITLE, minOf(96 * ui, h * 0.09), Colors.WHITE, font, TextAlignment.MIDDLE_CENTER) { xy(w / 2, h * 0.05 + hexSize * 2.1) }

        val bw = minOf(w * 0.8, 520 * ui)
        val top = h * 0.05 + hexSize * 3.4
        val options = 9
        // the buttons shrink so that all options, the play button and the hints fit on a phone
        val bh = minOf(78 * ui, h * 0.062, (h * 0.9 - top) / (options * 1.2 + 1.9))
        val ts = bh / 78 * 32
        var y = top
        fun option(text: String, action: () -> Unit) {
            uiButton(bw, bh, font, text, textSize = ts).apply {
                xy((w - bw) / 2, y)
                onTap {
                    action()
                    app.settings = s
                    build(w, h)
                }
            }
            y += bh * 1.2
        }
        option("${Str.SIZE}: ${Str.SIZE_NAMES[s.sizeIndex]}") { s = s.copy(sizeIndex = (s.sizeIndex + 1) % 4) }
        option(if (s.archipelago) Str.MAP_ARCHIPELAGO else Str.MAP_CONTINENT) { s = s.copy(archipelago = !s.archipelago) }
        option("${Str.COLORS}: ${s.colors}") {
            val c = if (s.colors >= 7) 2 else s.colors + 1
            s = s.copy(colors = c, humans = minOf(s.humans, c))
        }
        option("${Str.HUMANS}: ${if (s.humans == 0) Str.SPECTATE else s.humans.toString()}") {
            s = s.copy(humans = (s.humans + 1) % (s.colors + 1))
        }
        option("${Str.DIFFICULTY}: ${Str.DIFFICULTY_NAMES[s.difficulty]}") { s = s.copy(difficulty = (s.difficulty + 1) % 5) }
        option(if (s.newPieces) Str.NEW_PIECES_ON else Str.NEW_PIECES_OFF) { s = s.copy(newPieces = !s.newPieces) }
        option(if (s.fog) Str.FOG_ON else Str.FOG_OFF) { s = s.copy(fog = !s.fog) }
        option(if (s.sound) Str.SOUND_ON else Str.SOUND_OFF) {
            s = s.copy(sound = !s.sound)
            app.assets.soundEnabled = s.sound
        }
        uiButton(bw, bh, font, Str.EDITOR, textSize = ts, bg = RGBA(0x5a, 0x4c, 0x8c, 0xF0)).apply {
            xy((w - bw) / 2, y)
            onTap {
                app.settings = s
                app.openEditor()
            }
        }
        y += bh * 1.2

        y += bh * 0.3
        val green = RGBA(0x3c, 0x9a, 0x4a, 0xF0)
        if (app.hasSave()) {
            // continue the interrupted match, or start over
            val half = (bw - bh * 0.25) / 2
            uiButton(half, bh * 1.25, font, Str.CONTINUE, textSize = ts * 1.2, bg = green).apply {
                xy((w - bw) / 2, y)
                onTap { app.continueGame() }
            }
            uiButton(half, bh * 1.25, font, Str.NEW_GAME, textSize = ts * 1.2).apply {
                xy((w + bw) / 2 - half, y)
                onTap { app.startGame(s) }
            }
        } else {
            uiButton(bw, bh * 1.25, font, Str.PLAY, textSize = ts * 1.35, bg = green).apply {
                xy((w - bw) / 2, y)
                onTap { app.startGame(s) }
            }
        }
        val hs = minOf(20 * ui, h * 0.022, w * 0.9 / 30)
        text(Str.HOLD_FOR_HELP, hs, RGBA(255, 255, 255, 0xB0), font, TextAlignment.MIDDLE_CENTER) { xy(w / 2, h - h * 0.025 - hs * 1.5) }
        text(Str.HINT, hs, RGBA(255, 255, 255, 0xB0), font, TextAlignment.MIDDLE_CENTER) { xy(w / 2, h - h * 0.025) }
    }
}
