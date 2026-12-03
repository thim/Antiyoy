import antiyoy.core.*
import korlibs.image.bitmap.*
import korlibs.image.color.*
import korlibs.image.text.*
import korlibs.korge.view.*
import korlibs.math.geom.*
import korlibs.time.*
import kotlin.math.PI
import kotlin.math.atan2

/** Match screen: renders the field with the original sprites and turns input into PlayerController calls. */
/** A running match; with an [editor], the map editor (same drawing, editing tools instead of the game's controls). */
class GameScreen(private val app: App, private val game: Game, private val editor: MapEditor? = null) : Container(), GestureTarget {
    private val assets = app.assets
    private val font = assets.font
    private val controller = PlayerController(game)
    private val hvs = game.field.hexViewSize

    /** Drawn tile radius: a hair over the field's hex size so neighbouring tiles leave no seams. */
    private val tileR = 1.02 * game.field.hexSize
    private val spriteBox = 1.55 * game.field.hexSize

    // --- layers
    private val background = image(assets.background)
    private val world = container()
    /** Archipelago: the light water of the shallows, under the land. */
    private val shallowLayer = world.container()
    private val hexLayer = world.container()

    /** Pale veil over every tile while it is winter. */
    private val snowLayer = world.container().also { it.alpha = 0.32 }
    private val overlayLayer = world.container()
    private val borderLayer = world.container()

    /**
     * Fog of war: an opaque cloud over every hex the viewing player can't see. It sits under the sprites: what stands
     * on a hidden hex is simply not drawn, and units on the edge of the light keep their heads.
     */
    private val fogLayer = world.container()
    private val objectLayer = world.container()
    private val unitLayer = world.container()
    private val defenseLayer = world.container()
    private val attackLayer = world.container()

    private val fogImages = HashMap<Hex, Image>()

    /** Hexes the viewing player sees; null when there is no fog. */
    private var seenHexes: Set<Hex>? = null

    /** Whose eyes the map is drawn with: the human whose turn it is, or the last one who played. */
    private var fogViewer = 0

    private fun seen(hex: Hex) = seenHexes?.contains(hex) ?: true

    private fun computeFog() {
        if (!game.config.fogOfWar || game.playersNumber == 0) {
            seenHexes = null
            return
        }
        if (game.isPlayerTurn()) fogViewer = game.turn
        seenHexes = game.visibleHexes(fogViewer)
    }
    private val hud = container()

    private val hexImages = HashMap<Hex, Image>()
    private val shallowImages = HashMap<Hex, Image>()

    /** Editor: a faint outline over every sea hex that can become land. */
    private val gridImages = HashMap<Hex, Image>()

    /** Editor: every hex inside the map's area. */
    private val editableHexes: List<Hex> =
        if (editor == null) emptyList() else game.field.cells.flatMap { it.asIterable() }.filter { game.isEditable(it) }
    private val unitViews = HashMap<GameUnit, UnitView>()

    private var drawnGameVersion = -1
    private var drawnSelectionVersion = -1
    private var drawnTurn = -1

    // --- camera
    private var zoom = 1.0
    private var camX = 0.0 // screen offset of world origin
    private var camY = 0.0
    private var screenW = 720.0
    private var screenH = 1280.0
    private var ui = 1.0
    private var topBarH = 64.0
    private var bottomBarH = 112.0

    // --- AI pacing
    private var aiTimer = 0.0
    private var waitingHandover = false
    private var timeSec = 0.0

    // --- HUD views
    private lateinit var turnChip: Image
    private lateinit var turnText: Text
    private lateinit var snowIcon: Image
    private lateinit var moneyText: Text
    private lateinit var infoText: Text
    private val buildButtons = HashMap<BuildAction, UiButton>()
    private lateinit var undoButton: UiButton
    private lateinit var endTurnButton: UiButton
    private lateinit var defenseButton: UiButton
    private var overlay: Container? = null

    /** Re-opens the current overlay after a resize. */
    private var overlayRebuild: (() -> Unit)? = null
    private var endSoundPlayed = false

    init {
        game.listener = object : GameListener {
            override fun onUnitMoved(unit: GameUnit, from: Hex, to: Hex, attack: Boolean) {
                if (game.isPlayerTurn()) assets.play(if (attack) "attack" else "walk")
            }

            override fun onBuilt(hex: Hex, what: Int) {
                if (game.isPlayerTurn()) assets.play("build")
            }

            override fun onUnitBuilt(hex: Hex, strength: Int, attack: Boolean) {
                if (game.isPlayerTurn()) assets.play(if (attack) "attack" else "build")
            }

            override fun onCatapultShot(from: Hex, target: Hex) {
                if (seen(from) || seen(target)) showStone(from, target)
                if (game.isPlayerTurn() || game.isPlayerTurn(target.fraction)) assets.play("attack")
            }

            override fun onTreasureFound(hex: Hex, amount: Int) {
                if (seen(hex)) showFloatingText(hex, "${Str.TREASURE} +$amount")
                if (game.isPlayerTurn()) assets.play("coin")
            }

            override fun onLanding(from: Hex, target: Hex) {
                if (game.isPlayerTurn()) assets.play(if (target.previousFraction != target.fraction) "attack" else "walk")
            }

            override fun onCapitalPlundered(hex: Hex, amount: Int, victim: Int) {
                if (seen(hex)) showFloatingText(hex, "${Str.PLUNDER} +$amount")
                if (game.isPlayerTurn() || game.isPlayerTurn(victim)) assets.play("coin")
            }
        }
        buildStaticField()
        onStageResized { w, h -> layout(w.toDouble(), h.toDouble()) }
        PointerInput.gestureTarget = this
        addUpdater { dt -> update(dt.seconds) }
        if (editor == null) startTurnIfNeeded()
    }

    // ================================================================ field drawing

    private fun toWorldY(y: Float) = -y.toDouble()

    /** Land that appeared after the start (a boat moored as land): the fixed layers are drawn again, in order. */
    private fun rebuildStaticField() {
        for (l in listOf(shallowLayer, hexLayer, snowLayer, fogLayer)) l.removeChildren()
        hexImages.clear()
        shallowImages.clear()
        gridImages.clear()
        fogImages.clear()
        buildStaticField()
    }

    private fun buildStaticField() {
        // hexes are created once, back to front so each side band is covered by the tile below; only textures change afterwards
        val f = game.field
        val shallows = ((0 until f.fWidth).flatMap { i -> (0 until f.fHeight).map { j -> f[i, j] } }.filter { it.shallow } + editableHexes).distinct()
        // slightly smaller than a tile, so the sea shows a grid of where land can go
        val gr = 0.9 * tileR
        for (hex in editableHexes) gridImages[hex] = shallowLayer.image(assets.whiteHex) {
            size(Size(2 * gr, 2 * HALF_SQRT3 * gr))
            xy(hex.x - gr, toWorldY(hex.y) - HALF_SQRT3 * gr)
            alpha = 0.1
        }
        for (hex in shallows) shallowImages[hex] = shallowLayer.image(assets.whiteHex) {
            size(Size(2 * tileR, 2 * HALF_SQRT3 * tileR))
            xy(hex.x - tileR, toWorldY(hex.y) - HALF_SQRT3 * tileR)
            colorMul = RGBA(0x9c, 0xd9, 0xe8)
            alpha = 0.55
        }
        val sorted = (game.field.activeHexes + shallows).distinct().sortedByDescending { it.y }
        for (hex in sorted) {
            hexImages[hex] = hexLayer.image(assets.hexFor(hex.fraction)) {
                size(Size(2 * tileR, 2 * tileR * assets.hexAspect))
                xy(hex.x - tileR, toWorldY(hex.y) - HALF_SQRT3 * tileR)
            }
            if (!hex.active || editor != null) continue // a shallow: its tile shows up once a bridge is built
            snowLayer.image(assets.whiteHex) {
                size(Size(2 * tileR, 2 * tileR * assets.hexAspect))
                xy(hex.x - tileR, toWorldY(hex.y) - HALF_SQRT3 * tileR)
            }
        }
        // fog covers the sea too, over the whole map area, so hidden coasts and islands look like any other fog
        if (game.config.fogOfWar && editor == null) {
            val margin = 3 * game.field.hexSize
            val area = f.cells.flatMap { it.asIterable() }.filter {
                it.x > -margin && it.x < game.boundWidth + margin && it.y > -margin && it.y < game.boundHeight + margin
            }
            for (hex in (area + game.field.activeHexes).distinct().sortedByDescending { it.y }) fogImages[hex] = fogLayer.image(assets.whiteHex) {
                size(Size(2 * tileR, 2 * tileR * assets.hexAspect))
                xy(hex.x - tileR, toWorldY(hex.y) - HALF_SQRT3 * tileR)
                colorMul = RGBA(0xa7, 0xb3, 0xc0)
            }
        }
        snowLayer.visible = game.isWinter
    }

    private fun refreshField() {
        if (editor == null && game.field.activeHexes.any { it !in hexImages }) rebuildStaticField()
        computeFog()
        for ((hex, img) in fogImages) img.visible = !seen(hex)
        for ((hex, img) in hexImages) {
            img.bitmap = assets.hexFor(hex.fraction)
            img.visible = hex.active
        }
        for ((hex, img) in shallowImages) img.visible = !hex.active && hex.shallow
        for ((hex, img) in gridImages) img.visible = !hex.active && !hex.shallow
        snowLayer.visible = game.isWinter
        refreshBorders()
        refreshObjects()
        syncUnits()
        refreshDefense()
    }

    /** Shield with the defense number on every hex that belongs to a kingdom (toggle in the HUD). */
    private fun refreshDefense() {
        defenseLayer.removeChildren()
        defenseLayer.visible = app.showDefense
        if (!app.showDefense) return
        val hs = game.field.hexSize
        val w = 0.8 * hs
        val h = w * 112 / 96
        for (hex in game.field.activeHexes) {
            if (hex.isNeutral || !seen(hex)) continue
            val d = hex.getDefenseNumber().coerceAtMost(5)
            if (d <= 0) continue
            defenseLayer.image(assets.defenseBadges[d]) {
                size(Size(w, h))
                // centred on the lower right of the tile, beside the sprite standing in the middle
                xy(hex.x + 0.5 * hs - w / 2, toWorldY(hex.y) + 0.42 * hs - h / 2)
            }
        }
    }

    private fun refreshBorders() {
        borderLayer.removeChildren()
        val thickness = 0.09 * hvs
        val half = 0.5 * game.field.hexSize
        for (hex in game.field.activeHexes) {
            for (dir in 0 until 3) { // each pair once
                val adj = hex.adjacent(dir)
                if (!adj.active || adj.fraction == hex.fraction) continue
                if (!seen(hex) || !seen(adj)) continue
                drawEdge(hex, adj, half, thickness, Colors.BLACK.withAd(0.3))
            }
        }
    }

    private fun drawEdge(a: Hex, b: Hex, half: Double, thickness: Double, color: RGBA) {
        val ax = a.x.toDouble()
        val ay = toWorldY(a.y)
        val bx = b.x.toDouble()
        val by = toWorldY(b.y)
        val ang = atan2(by - ay, bx - ax) + PI / 2
        val cx = (ax + bx) / 2
        val cy = (ay + by) / 2
        borderLayer.solidRect(2 * half, thickness, color) {
            anchor(Anchor.CENTER)
            xy(cx, cy)
            rotation = ang.radians
        }
    }

    private fun objectBitmap(hex: Hex) = when (hex.objectInside) {
        Obj.TOWN -> assets.castleFor(hex.fraction)
        Obj.TOWER -> assets.tower
        Obj.WALL -> assets.wall
        Obj.STRONG_TOWER -> assets.strongTowerFor(hex.fraction)
        Obj.FARM -> assets.farms[hex.visualDiversityIndex]
        Obj.PINE -> assets.pine
        Obj.PALM -> assets.palm
        Obj.GRAVE -> assets.grave
        Obj.PORT -> assets.port
        else -> null
    }

    private fun landmarkBitmap(hex: Hex) = when (hex.landmark) {
        Landmark.TREASURE -> assets.chest
        Landmark.LIGHTHOUSE -> assets.lighthouse
        Landmark.RUIN -> assets.ruin
        else -> if (hex.fishing && hex.isCoastal()) assets.fish else null
    }

    private fun refreshObjects() {
        objectLayer.removeChildren()
        if (game.config.archipelago) {
            for (hex in game.field.activeHexes.filter { it.bridge && seen(it) }) objectLayer.image(assets.bridge) {
                size(Size(spriteBox, spriteBox))
                xy(hex.x - spriteBox / 2, toWorldY(hex.y) - 0.62 * spriteBox)
            }
            // landmarks: full size on an empty hex, small in the lower left when something stands there
            for (hex in game.field.activeHexes.filter { seen(it) }.sortedByDescending { it.y }) {
                val bmp = landmarkBitmap(hex) ?: continue
                val crowded = hex.containsObject() || hex.containsUnit()
                val box = if (crowded) 0.5 * spriteBox else 0.85 * spriteBox
                val cx = if (crowded) hex.x - 0.42 * game.field.hexSize else hex.x.toDouble()
                objectLayer.image(bmp) {
                    size(Size(box, box))
                    xy(cx - box / 2, toWorldY(hex.y) - SPRITE_FOOT * box + (if (crowded) 0.3 * game.field.hexSize else 0.0))
                }
            }
        }
        val withObjects = game.field.activeHexes.filter { it.containsObject() && seen(it) }.sortedByDescending { it.y }
        for (hex in withObjects) {
            val bmp = objectBitmap(hex) ?: continue
            objectLayer.image(bmp) {
                size(Size(spriteBox, spriteBox))
                xy(hex.x - spriteBox / 2, toWorldY(hex.y) - SPRITE_FOOT * spriteBox)
            }
        }
    }

    private inner class UnitView(val unit: GameUnit) {
        val image = unitLayer.image(bitmapFor(unit)) { size(Size(spriteBox, spriteBox)) }

        /** Attack strength badge; archers never attack, so they get none. */
        val badge: Image? = if (unit.canConquer || unit.kind == UnitKind.BOAT) attackLayer.image(assets.attackBadges[unit.strength.coerceIn(1, 4)]) {
            size(Size(ATTACK_BADGE * game.field.hexSize, ATTACK_BADGE * game.field.hexSize))
        } else null

        /** Turns a mercenary still stays (or a catapult still reloads), upper right of the sprite. */
        val timer: Image? = if (unit.kind == UnitKind.MERCENARY || unit.kind == UnitKind.CATAPULT) unitLayer.image(assets.timers[unit.turnsLeft.coerceIn(1, 3)]) {
            size(Size(TIMER_BADGE * game.field.hexSize, TIMER_BADGE * game.field.hexSize))
        } else null
        var turnsLeft = unit.turnsLeft
        var seenMoves = unit.moveCounter
        var animStart = -10.0
        var strength = unit.strength
        var cargo: UnitKind? = null

        fun update() {
            if (unit.kind == UnitKind.BOAT && cargo != unit.cargoKind) {
                // a boat shows its passenger and his strength
                cargo = unit.cargoKind
                image.bitmap = bitmapFor(unit)
                badge?.bitmap = assets.attackBadges[unit.cargoStrength.coerceIn(1, 4)]
            }
            if (strength != unit.strength) {
                strength = unit.strength
                image.bitmap = bitmapFor(unit)
                badge?.bitmap = assets.attackBadges[strength.coerceIn(1, 4)]
            }
            if (turnsLeft != unit.turnsLeft) {
                turnsLeft = unit.turnsLeft
                timer?.bitmap = assets.timers[turnsLeft.coerceIn(1, 3)]
            }
            if (seenMoves != unit.moveCounter) {
                seenMoves = unit.moveCounter
                animStart = timeSec
            }
            val t = ((timeSec - animStart) / MOVE_TIME).coerceIn(0.0, 1.0)
            val e = 1 - (1 - t) * (1 - t)
            val from = unit.lastHex
            val to = unit.currentHex
            val x = from.x + (to.x - from.x) * e
            val y = from.y + (to.y - from.y) * e
            var jump = 0.0
            if (unit.isReadyToMove && game.isPlayerTurn() && game.isCurrentTurn(unit.fraction)) {
                val p = (timeSec % JUMP_PERIOD) / JUMP_PERIOD
                jump = 4 * 0.11 * p * (1 - p) * hvs
            }
            image.xy(x - spriteBox / 2, -y - SPRITE_FOOT * spriteBox - jump)
            badge?.let {
                // upper left of the unit, so it never covers the defense shield (lower right of the tile)
                val hs = game.field.hexSize
                val size = ATTACK_BADGE * hs
                it.xy(x - 0.5 * hs - size / 2, -y - 0.78 * hs - size / 2 - jump)
            }
            timer?.let {
                val hs = game.field.hexSize
                val size = TIMER_BADGE * hs
                it.xy(x + 0.5 * hs - size / 2, -y - 0.78 * hs - size / 2 - jump)
            }
        }

        fun remove() {
            image.removeFromParent()
            badge?.removeFromParent()
            timer?.removeFromParent()
        }
    }

    private fun iconFor(a: BuildAction) = when (a) {
        BuildAction.TOWER -> assets.tower
        BuildAction.STRONG_TOWER -> assets.strongTowerFor(game.turn)
        BuildAction.WALL -> assets.wall
        BuildAction.FARM -> assets.farms[0]
        BuildAction.ARCHER -> assets.archer
        BuildAction.SCOUT -> assets.scout
        BuildAction.MERCENARY -> assets.mercenary
        BuildAction.MONK -> assets.monk
        BuildAction.CATAPULT -> assets.catapult
        BuildAction.SHIELD -> assets.shield
        BuildAction.TREE -> assets.pine
        BuildAction.PORT -> assets.port
        BuildAction.BRIDGE -> assets.bridge
        BuildAction.BOAT -> assets.boat
        else -> assets.units[a.unitStrength - 1]
    }

    private fun bitmapFor(unit: GameUnit) = when (unit.kind) {
        UnitKind.ARCHER -> assets.archer
        UnitKind.SCOUT -> assets.scout
        UnitKind.MERCENARY -> assets.mercenary
        UnitKind.MONK -> assets.monk
        UnitKind.CATAPULT -> assets.catapult
        UnitKind.SHIELD -> assets.shield
        UnitKind.BOAT -> if (unit.hasCargo) assets.boatLoaded else assets.boat
        UnitKind.SOLDIER -> assets.units[(unit.strength - 1).coerceIn(0, 3)]
    }

    private fun syncUnits() {
        val alive = game.units.toHashSet()
        val dead = unitViews.keys.filter { it !in alive }
        for (u in dead) unitViews.remove(u)?.remove()
        for (u in game.units) if (u !in unitViews) unitViews[u] = UnitView(u)
        // draw order: units further up first
        val ordered = unitViews.values.sortedByDescending { it.unit.currentHex.y }
        for ((i, v) in ordered.withIndex()) unitLayer.addChildAt(v.image, i)
        for (v in unitViews.values) {
            val show = seen(v.unit.currentHex)
            v.image.visible = show
            v.badge?.visible = show && (v.unit.kind != UnitKind.BOAT || v.unit.hasCargo)
            v.timer?.visible = show && (v.unit.kind != UnitKind.CATAPULT || v.unit.turnsLeft > 0)
        }
    }

    private fun refreshOverlay() {
        overlayLayer.removeChildren()
        val zone = controller.moveZone
        if (zone.isNotEmpty()) {
            val inZone = zone.toHashSet()
            for (hex in game.field.activeHexes) {
                if (hex in inZone) continue
                hexOverlay(hex, Colors.BLACK, 0.45)
            }
            for (hex in zone) when {
                // sea a boat can sail to: light enough to read on the blue
                !hex.active -> hexOverlay(hex, RGBA(0xd8, 0xf2, 0xff), if (hex.shallow) 0.45 else 0.32)
                !hex.sameFraction(game.turn) -> hexOverlay(hex, Colors.WHITE, 0.18)
            }
        }
        for (hex in controller.selectedHexes) hexOverlay(hex, Colors.WHITE, 0.28)
        controller.selectedUnit?.let { hexOverlay(it.currentHex, Colors.YELLOW, 0.35) }
    }

    private fun hexOverlay(hex: Hex, color: RGBA, alpha: Double) {
        overlayLayer.image(assets.whiteHex) {
            size(Size(2 * tileR, 2 * HALF_SQRT3 * tileR))
            xy(hex.x - tileR, toWorldY(hex.y) - HALF_SQRT3 * tileR)
            colorMul = color
            this.alpha = alpha
        }
    }

    // ================================================================ layout / HUD

    private fun layout(w: Double, h: Double) {
        screenW = w
        screenH = h
        ui = uiScale(w, h)
        topBarH = 64 * ui
        background.size(Size(w, h))
        buildHud()
        // the first resize events may still carry the default window size: re-frame until the player moves the map
        if (!userMovedCamera) startCamera() else clampCamera()
        drawnSelectionVersion = -1
        drawnGameVersion = -1
    }

    /** Narrow screens (phones in portrait) put the build buttons on their own row. */
    private fun cssWidth() = screenW / PointerInput.devicePixelRatio

    private fun buildHud() {
        hud.removeChildren()
        buildButtons.clear()
        if (editor != null) {
            buildEditorHud(editor)
            return
        }
        val w = screenW
        val h = screenH
        hud.solidRect(w, topBarH, RGBA(0, 0, 0, 0x90))
        turnChip = hud.image(assets.hexFor(0)) {
            size(Size(topBarH * 0.7, topBarH * 0.7 * assets.hexAspect))
            xy(topBarH * 0.2, topBarH * 0.15)
        }
        turnText = hud.text("", 22 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_LEFT) { xy(topBarH * 1.05, topBarH / 2) }
        // winter: a snowflake on the turn chip
        snowIcon = hud.image(assets.snow) {
            size(Size(topBarH * 0.42, topBarH * 0.42))
            xy(topBarH * 0.52, topBarH * 0.5)
            visible = game.isWinter
        }
        val coinX = maxOf(w * 0.36, topBarH * 1.05 + 110 * ui)
        hud.image(assets.coin) {
            size(Size(topBarH * 0.55, topBarH * 0.55))
            xy(coinX, topBarH * 0.22)
        }
        moneyText = hud.text("", 24 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_LEFT) { xy(coinX + topBarH * 0.65, topBarH / 2) }
        val menuW = 96 * ui
        hud.uiButton(menuW, topBarH * 0.8, font, Str.MENU, textSize = 20 * ui).apply {
            xy(w - menuW - 8 * ui, topBarH * 0.1)
            onTap { app.showMenu() }
        }
        infoText = hud.text("", 18 * ui, RGBA(255, 255, 255, 0xD0), font, TextAlignment.MIDDLE_CENTER) {
            xy(w / 2, topBarH + 20 * ui)
        }

        // zoom buttons (pinch and wheel also work)
        val zb = 56 * ui
        hud.uiButton(zb, zb, font, "+", textSize = 34 * ui).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui)
            onTap { zoomAt(1.25, screenW / 2, playCenterY()) }
        }
        hud.uiButton(zb, zb, font, "−", textSize = 34 * ui).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 1.15)
            onTap { zoomAt(0.8, screenW / 2, playCenterY()) }
        }
        defenseButton = hud.uiButton(zb, zb, font, "", assets.defenseBadges[0]).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 2.3)
            highlighted = app.showDefense
            onTap {
                app.showDefense = !app.showDefense
                highlighted = app.showDefense
                refreshDefense()
            }
        }
        hud.uiButton(zb, zb, font, "", assets.attackBadges[0]).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 3.45)
            highlighted = app.showAttack
            onTap {
                app.showAttack = !app.showAttack
                highlighted = app.showAttack
                attackLayer.visible = app.showAttack
            }
        }
        attackLayer.visible = app.showAttack
        hud.uiButton(zb, zb, font, "", assets.stats).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 4.6)
            onTap { showStats() }
        }

        // bottom bar: one row on wide screens; on phones two rows (units + undo / buildings + end turn)
        val extended = game.config.newPieces
        val units = listOf(
            BuildAction.UNIT_1, BuildAction.UNIT_2, BuildAction.UNIT_3, BuildAction.UNIT_4,
            BuildAction.SCOUT, BuildAction.MERCENARY, BuildAction.ARCHER, BuildAction.MONK, BuildAction.CATAPULT, BuildAction.SHIELD,
        ).filter { extended || !it.isNewPiece } + (if (game.config.archipelago) listOf(BuildAction.BOAT) else emptyList())
        val buildings = listOf(BuildAction.TOWER, BuildAction.STRONG_TOWER, BuildAction.WALL, BuildAction.FARM)
            .filter { extended || !it.isNewPiece } + (if (game.config.archipelago) listOf(BuildAction.PORT, BuildAction.BRIDGE) else emptyList())
        val gap = 6 * ui
        val singleSlots = units.size + buildings.size + 2
        val singleRowW = (w - gap * (singleSlots + 1)) / singleSlots
        val twoRows = singleRowW / PointerInput.devicePixelRatio < 60
        // phones: two rows, or three when two would make the buttons too narrow
        val rows = if (!twoRows) 1 else if ((units.size + buildings.size + 3) / 2 > 8) 3 else 2
        val rowH = (when (rows) { 1 -> 100; 2 -> 76; else -> 64 }) * ui
        bottomBarH = rows * rowH + (rows + 1) * gap
        val barY = h - bottomBarH
        hud.solidRect(w, bottomBarH, RGBA(0, 0, 0, 0x90)) { y = barY }

        fun buildButton(a: BuildAction, bw: Double, x: Double, y: Double) {
            val icon = iconFor(a)
            buildButtons[a] = hud.uiButton(bw, rowH, font, "", icon, textSize = 16 * ui).apply {
                xy(x, y)
                onTap {
                    if (controller.buildAction == a) controller.cancelBuild() else controller.chooseBuild(a)
                }
                onLongPress { showPieceInfo(a) }
            }
        }

        fun undo(bw: Double, x: Double, y: Double) {
            undoButton = hud.uiButton(bw, rowH, font, Str.UNDO, textSize = 14 * ui).apply {
                xy(x, y)
                onTap { controller.undo() }
            }
        }

        fun endTurn(bw: Double, x: Double, y: Double) {
            endTurnButton = hud.uiButton(
                bw, rowH, font, Str.END_TURN, assets.endTurn, textSize = 16 * ui, bg = RGBA(0x3c, 0x7a, 0x4a, 0xF0),
            ).apply {
                xy(x, y)
                onTap {
                    assets.play("end_turn")
                    controller.endTurn()
                }
            }
        }

        if (twoRows) {
            // pieces fill row 1 then row 2; end turn takes what is left of row 2 (at least two slots); undo joins the side column
            val all = units + buildings
            val slots = (all.size + 2 + rows - 1) / rows
            val bw = (w - gap * (slots + 1)) / slots
            undoButton = hud.uiButton(zb, zb, font, "", assets.undo).apply {
                xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 5.75)
                onTap { controller.undo() }
            }
            var x = gap
            var rowY = barY + gap
            for (r in 0 until rows) {
                x = gap
                rowY = barY + gap + r * (rowH + gap)
                for (a in all.drop(r * slots).take(slots)) {
                    buildButton(a, bw, x, rowY)
                    x += bw + gap
                }
            }
            endTurn(w - x - gap, x, rowY)
        } else {
            val bw = minOf(singleRowW, 110 * ui)
            val totalW = singleSlots * bw + (singleSlots - 1) * gap
            var x = (w - totalW) / 2
            undo(bw, x, barY + gap)
            x += bw + gap
            for (a in units + buildings) {
                buildButton(a, bw, x, barY + gap)
                x += bw + gap
            }
            endTurn(bw, x, barY + gap)
        }
        refreshHud()
        // overlays are laid out for the screen size: rebuild the open one
        overlayRebuild?.let {
            overlay?.removeFromParent()
            overlay = null
            it()
        }
    }

    /** A stone flying in an arc from a catapult to its target, then a puff of dust. */
    private fun showStone(from: Hex, target: Hex) {
        val hs = game.field.hexSize
        val x0 = from.x.toDouble(); val y0 = toWorldY(from.y) - 0.7 * hs
        val x1 = target.x.toDouble(); val y1 = toWorldY(target.y) - 0.2 * hs
        val peak = 0.6 * hs + 0.35 * kotlin.math.hypot(x1 - x0, y1 - y0)
        val r = 0.13 * hs
        val stone = unitLayer.circle(r, RGBA(0x8f, 0x96, 0x9c)) { anchor(0.5, 0.5); xy(x0, y0) }
        stone.zIndex = 2.0
        val flight = 0.55
        var age = 0.0
        stone.addUpdater { dt ->
            age += dt.seconds
            val k = (age / flight).coerceAtMost(1.0)
            stone.xy(x0 + (x1 - x0) * k, y0 + (y1 - y0) * k - peak * 4 * k * (1 - k))
            if (k >= 1.0) {
                stone.removeFromParent()
                val dust = unitLayer.circle(0.5 * hs, RGBA(0xd8, 0xc8, 0xa8, 0xC0)) { anchor(0.5, 0.5); xy(x1, y1) }
                dust.zIndex = 2.0
                var t = 0.0
                dust.addUpdater { d ->
                    t += d.seconds
                    dust.scale = 0.6 + t * 1.6
                    dust.alpha = (1.0 - t / 0.45).coerceAtLeast(0.0) * 0.75
                    if (t >= 0.45) dust.removeFromParent()
                }
            }
        }
    }

    /** Gold text that rises and fades over a hex (capital plunder). */
    private fun showFloatingText(hex: Hex, text: String) {
        val hs = game.field.hexSize
        val t = unitLayer.text(text, 0.72 * hs, RGBA(0xff, 0xd4, 0x5a), font, TextAlignment.BOTTOM_CENTER) {
            xy(hex.x.toDouble(), toWorldY(hex.y) - 0.9 * hs)
        }
        val shadow = unitLayer.text(text, 0.72 * hs, RGBA(0x40, 0x28, 0x00, 0xC0), font, TextAlignment.BOTTOM_CENTER) {
            xy(hex.x.toDouble() + 0.04 * hs, toWorldY(hex.y) - 0.86 * hs)
        }
        shadow.zIndex = -1.0
        t.zIndex = 1.0
        var age = 0.0
        t.addUpdater { dt ->
            age += dt.seconds
            val k = (age / 1.8).coerceAtMost(1.0)
            t.y -= dt.seconds * 0.5 * hs
            shadow.y = t.y + 0.04 * hs
            t.alpha = 1.0 - k * k
            shadow.alpha = t.alpha * 0.75
            if (k >= 1.0) {
                t.removeFromParent()
                shadow.removeFromParent()
            }
        }
    }

    /** Why a tapped boat of ours can or can't sail, shown in the hint line until the next tap. */
    private var boatNote: String? = null

    private fun refreshHud() {
        if (editor != null) {
            refreshEditorHud(editor)
            return
        }
        if (!::endTurnButton.isInitialized) return
        turnChip.bitmap = assets.hexFor(game.turn)
        snowIcon.visible = game.isWinter
        turnText.text = "${Str.TURN} ${game.turnsMade + 1}"
        val p = controller.selectedProvince
        if (p != null && game.provinces.contains(p)) {
            val profit = p.profit
            moneyText.text = "${p.money}  (${if (profit >= 0) "+" else ""}$profit)"
            infoText.text = boatNote ?: (if (game.empire == p.fraction) Str.EMPIRE_NOTE else "")
        } else {
            moneyText.text = "—"
            infoText.text = when {
                !controller.isActive -> ""
                game.isWinter && game.winterRoundsLeft == Rules.WINTER_LENGTH -> Str.WINTER_NOW
                game.roundsUntilWinter == 1 -> Str.WINTER_NEXT
                else -> Str.TAP_PROVINCE
            }
        }
        val active = controller.isActive
        for ((a, b) in buildButtons) {
            b.enabled = active && p != null && controller.canAfford(a)
            b.highlighted = controller.buildAction == a
            b.label = "$${controller.price(a)}"
        }
        undoButton.enabled = active && controller.canUndo
        endTurnButton.enabled = active
    }

    // ================================================================ map editor

    private var editorGroup = 0
    private var editorNote: String? = null
    private val editorButtons = ArrayList<Pair<UiButton, () -> Boolean>>()
    private var editorUndo: UiButton? = null

    /** One editor tool button: icon, what tapping it selects, and whether it is the one selected. */
    private class EditorToolButton(val icon: BmpSlice, val select: () -> Unit, val selected: () -> Boolean)

    private fun editorTools(ed: MapEditor): List<EditorToolButton> {
        val arch = game.config.archipelago
        val extended = game.config.newPieces
        fun tool(icon: BmpSlice, t: EditorTool) = EditorToolButton(icon, { ed.tool = t }, { ed.tool == t })
        return when (editorGroup) {
            0 -> buildList {
                add(tool(assets.hexFor(Rules.NEUTRAL_FRACTION), EditorTool.LAND))
                add(tool(assets.water, EditorTool.WATER))
                if (arch) add(tool(assets.shallowIcon, EditorTool.SHALLOW))
                for (f in 0 until game.fractionsQuantity) add(EditorToolButton(assets.hexFor(f), {
                    ed.tool = EditorTool.COLOR
                    ed.color = f
                }, { ed.tool == EditorTool.COLOR && ed.color == f }))
                add(tool(assets.eraser, EditorTool.ERASE))
            }
            1 -> buildList {
                add(tool(assets.pine, EditorTool.TREE))
                add(tool(assets.castleFor(ed.color), EditorTool.TOWN))
                add(tool(assets.tower, EditorTool.TOWER))
                add(tool(assets.strongTowerFor(ed.color), EditorTool.STRONG_TOWER))
                add(tool(assets.farms[0], EditorTool.FARM))
                if (extended) add(tool(assets.wall, EditorTool.WALL))
                add(tool(assets.grave, EditorTool.GRAVE))
                if (arch) add(tool(assets.port, EditorTool.PORT))
            }
            2 -> listOf(
                BuildAction.UNIT_1, BuildAction.UNIT_2, BuildAction.UNIT_3, BuildAction.UNIT_4,
                BuildAction.SCOUT, BuildAction.MERCENARY, BuildAction.ARCHER, BuildAction.MONK, BuildAction.CATAPULT, BuildAction.SHIELD, BuildAction.BOAT,
            ).filter { (extended || !it.isNewPiece) && (arch || it != BuildAction.BOAT) }.map { a ->
                EditorToolButton(iconFor(a), {
                    ed.tool = EditorTool.UNIT
                    ed.unitKind = a.unitKind!!
                    ed.unitStrength = a.unitStrength
                }, { ed.tool == EditorTool.UNIT && ed.unitKind == a.unitKind && ed.unitStrength == a.unitStrength })
            }
            else -> listOf(
                tool(assets.chest, EditorTool.TREASURE), tool(assets.lighthouse, EditorTool.LIGHTHOUSE),
                tool(assets.ruin, EditorTool.RUIN), tool(assets.fish, EditorTool.FISHING),
            )
        }
    }

    private fun buildEditorHud(ed: MapEditor) {
        editorButtons.clear()
        val w = screenW
        val h = screenH
        hud.solidRect(w, topBarH, RGBA(0, 0, 0, 0x90))
        hud.text(Str.EDITOR_TITLE, 24 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_LEFT) { xy(16 * ui, topBarH * 0.36) }
        hud.text(Str.mapSummary(LevelSize.ALL.indexOf(game.config.levelSize), game.fractionsQuantity, game.config.archipelago), 15 * ui,
            RGBA(255, 255, 255, 0xA8), font, TextAlignment.MIDDLE_LEFT) { xy(16 * ui, topBarH * 0.74) }
        val menuW = 96 * ui
        hud.uiButton(menuW, topBarH * 0.8, font, Str.MENU, textSize = 20 * ui).apply {
            xy(w - menuW - 8 * ui, topBarH * 0.1)
            onTap { showEditorMenu(ed) }
        }
        infoText = hud.text("", 18 * ui, RGBA(255, 255, 255, 0xD0), font, TextAlignment.MIDDLE_CENTER) {
            xy(w / 2, topBarH + 20 * ui)
        }
        val zb = 56 * ui
        hud.uiButton(zb, zb, font, "+", textSize = 34 * ui).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui)
            onTap { zoomAt(1.25, screenW / 2, playCenterY()) }
        }
        hud.uiButton(zb, zb, font, "−", textSize = 34 * ui).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 1.15)
            onTap { zoomAt(0.8, screenW / 2, playCenterY()) }
        }
        editorUndo = hud.uiButton(zb, zb, font, "", assets.undo).apply {
            xy(w - zb - 10 * ui, topBarH + 40 * ui + zb * 2.3)
            onTap {
                if (ed.undo()) app.saveEditor(ed)
                editorNote = null
                refreshEditorHud(ed)
            }
        }

        // bottom: group tabs, then that group's tools (7 a row on phones)
        val groups = Str.EDITOR_GROUPS.take(if (game.config.archipelago) 4 else 3)
        if (editorGroup >= groups.size) editorGroup = 0
        val tools = editorTools(ed)
        val gap = 6 * ui
        val perRow = if (cssWidth() < 700) 7 else 12
        val rows = (tools.size + perRow - 1) / perRow
        val tabH = 46 * ui
        val rowH = 72 * ui
        bottomBarH = tabH + rows * rowH + (rows + 2) * gap
        val barY = h - bottomBarH
        hud.solidRect(w, bottomBarH, RGBA(0, 0, 0, 0x90)) { y = barY }
        val tabW = (w - gap * (groups.size + 1)) / groups.size
        for ((i, name) in groups.withIndex()) {
            hud.uiButton(tabW, tabH, font, name, textSize = 17 * ui).apply {
                xy(gap + i * (tabW + gap), barY + gap)
                highlighted = i == editorGroup
                onTap {
                    editorGroup = i
                    buildHud()
                    clampCamera()
                }
            }
        }
        val bw = (w - gap * (perRow + 1)) / perRow
        for ((k, t) in tools.withIndex()) {
            val row = k / perRow
            val col = k % perRow
            val b = hud.uiButton(bw, rowH, font, "", t.icon).apply {
                xy(gap + col * (bw + gap), barY + 2 * gap + tabH + row * (rowH + gap))
                onTap {
                    t.select()
                    editorNote = null
                    refreshEditorHud(ed)
                }
            }
            editorButtons.add(b to t.selected)
        }
        refreshEditorHud(ed)
    }

    private fun refreshEditorHud(ed: MapEditor) {
        if (!::infoText.isInitialized) return
        for ((b, selected) in editorButtons) b.highlighted = selected()
        editorUndo?.enabled = ed.canUndo
        infoText.text = editorNote ?: Str.editorHint(ed.tool)
    }

    private fun editorTap(ed: MapEditor, hex: Hex?) {
        val changed = ed.apply(hex)
        editorNote = when {
            changed || hex == null -> null
            !game.isEditable(hex) -> Str.ED_OUTSIDE
            ed.tool == EditorTool.PORT || (ed.tool == EditorTool.UNIT && ed.unitKind == UnitKind.BOAT) ->
                if (hex.active && !hex.isNeutral && !hex.isCoastal()) Str.ED_NEEDS_COAST else if (!hex.active || hex.isNeutral) Str.ED_NEEDS_KINGDOM else null
            ed.tool in OWNER_TOOLS && (!hex.active || hex.isNeutral) -> Str.ED_NEEDS_KINGDOM
            ed.tool in LAND_TOOLS && !hex.active -> Str.ED_NEEDS_LAND
            else -> null
        }
        if (changed) {
            assets.play("build")
            app.saveEditor(ed)
        }
        refreshEditorHud(ed)
    }

    /** Editor menu: play the map, start over, leave. */
    private fun showEditorMenu(ed: MapEditor, missing: List<Int> = emptyList()) {
        overlay?.removeFromParent()
        overlayRebuild = { showEditorMenu(ed, missing) }
        val c = Container()
        c.solidRect(screenW, screenH, RGBA(0, 0, 0, 0xA0))
        val cw = minOf(screenW * 0.9, 560 * ui)
        val bh = 64 * ui
        val quiet = RGBA(255, 255, 255, 0x99)
        val chip = 34 * ui
        val ch = 60 * ui + 5 * bh * 1.2 + 70 * ui + (if (missing.isNotEmpty()) 40 * ui + chip + 16 * ui else 0.0)
        val cx = (screenW - cw) / 2
        val cy = ((screenH - ch) / 2).coerceAtLeast(topBarH)
        c.roundRect(Size(cw, ch), RectCorners(24 * ui), fill = RGBA(0x24, 0x2a, 0x36, 0xF6)) { xy(cx, cy) }
        var y = cy + 20 * ui
        c.text(Str.EDITOR, 30 * ui, Colors.WHITE, font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y) }
        y += 50 * ui
        val bw = cw - 48 * ui
        fun close() {
            c.removeFromParent()
            overlay = null
            overlayRebuild = null
        }
        fun button(text: String, bg: RGBA = RGBA(0x30, 0x30, 0x38, 0xE0), action: () -> Unit) {
            c.uiButton(bw, bh, font, text, textSize = 22 * ui, bg = bg).apply {
                xy(cx + 24 * ui, y)
                onTap(priority = 11) { action() }
            }
            y += bh * 1.2
        }
        button(Str.ED_PLAY, RGBA(0x3c, 0x9a, 0x4a, 0xF0)) {
            val problems = ed.problems()
            if (problems.isEmpty()) {
                close()
                app.saveEditor(ed)
                app.playEditedMap(ed)
            } else {
                val colors = problems.filterIsInstance<MapProblem.MissingColors>().flatMap { it.colors }
                showEditorMenu(ed, colors)
            }
        }
        if (missing.isNotEmpty()) {
            c.text(Str.ED_MISSING, 17 * ui, RGBA(0xff, 0xb0, 0xa0), font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y) }
            y += 30 * ui
            val total = missing.size * (chip + 8 * ui)
            for ((i, f) in missing.withIndex()) c.image(assets.hexFor(f)) {
                size(Size(chip, chip * assets.hexAspect))
                xy(screenW / 2 - total / 2 + i * (chip + 8 * ui), y)
            }
            y += chip + 26 * ui
        }
        button(Str.ED_RANDOM) { close(); app.newEditorMap(random = true) }
        button(Str.ED_BLANK) { close(); app.newEditorMap(random = false) }
        button(Str.ED_EXIT) { close(); app.showMenu() }
        button(Str.ED_BACK) { close() }
        c.text(Str.ED_FROM_MENU, 15 * ui, quiet, font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y + 4 * ui) }
        c.text(Str.ED_PLAY_FROM_MENU, 15 * ui, quiet, font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y + 28 * ui) }
        PointerInput.register(TapArea(c, 10) { close() })
        overlay = c
        hud.addChild(c)
    }

    // ================================================================ camera

    private var userMovedCamera = false
    private var mapMinX = 0.0
    private var mapMaxX = 0.0
    private var mapMinY = 0.0
    private var mapMaxY = 0.0

    private fun playCenterY() = topBarH + (screenH - topBarH - bottomBarH) / 2

    private fun computeMapBounds() {
        val hexes = if (editor != null) editableHexes else game.field.activeHexes
        mapMinX = hexes.minOf { it.x }.toDouble() - hvs
        mapMaxX = hexes.maxOf { it.x }.toDouble() + hvs
        mapMinY = hexes.minOf { toWorldY(it.y) } - 1.2 * hvs
        mapMaxY = hexes.maxOf { toWorldY(it.y) } + hvs
    }

    private fun fitZoom(): Double {
        val availH = screenH - topBarH - bottomBarH
        return minOf(screenW / (mapMaxX - mapMinX), availH / (mapMaxY - mapMinY)) * 0.95
    }

    /** Zoom at which a hex is [cssDiameter] CSS pixels wide. */
    private fun zoomForHex(cssDiameter: Double) = cssDiameter * PointerInput.devicePixelRatio / (2 * game.field.hexSize)

    private fun minZoom() = minOf(fitZoom() * 0.7, zoomForHex(18.0))
    private fun maxZoom() = maxOf(zoomForHex(130.0), fitZoom())

    /**
     * Fits the whole map, but never so small that hexes are hard to hit with a finger:
     * on phones the map then starts zoomed in on the human player's capital.
     */
    private fun startCamera() {
        if (game.field.activeHexes.isEmpty()) return
        computeMapBounds()
        val fit = fitZoom()
        val minTouch = zoomForHex(if (cssWidth() < 700) 46.0 else 30.0)
        zoom = maxOf(fit, minTouch)
        val human = if (game.playersNumber > 0) game.provinces.firstOrNull { it.fraction == 0 } else null
        val capital = human?.getCapital()
        val availH = screenH - topBarH - bottomBarH
        // per axis: centre the map when it fits, otherwise centre the player's capital
        val cx = if ((mapMaxX - mapMinX) * zoom <= screenW || capital == null) (mapMinX + mapMaxX) / 2 else capital.x.toDouble()
        val cy = if ((mapMaxY - mapMinY) * zoom <= availH || capital == null) (mapMinY + mapMaxY) / 2 else toWorldY(capital.y)
        camX = screenW / 2 - cx * zoom
        camY = playCenterY() - cy * zoom
        clampCamera()
    }

    /** Keeps at least a third of the play area covered by the map, so it can't be lost off screen. */
    private fun clampCamera() {
        if (game.field.activeHexes.isEmpty()) return
        if (mapMaxX == mapMinX) computeMapBounds()
        val top = topBarH
        val bottom = screenH - bottomBarH
        val keepX = minOf(screenW / 3, (mapMaxX - mapMinX) * zoom / 2)
        val keepY = minOf((bottom - top) / 3, (mapMaxY - mapMinY) * zoom / 2)
        // right edge of map must stay right of keepX, left edge left of screenW - keepX
        camX = camX.coerceIn(keepX - mapMaxX * zoom, screenW - keepX - mapMinX * zoom)
        camY = camY.coerceIn(top + keepY - mapMaxY * zoom, bottom - keepY - mapMinY * zoom)
        applyCamera()
    }

    private fun applyCamera() {
        world.scale = zoom
        world.xy(camX, camY)
    }

    private fun zoomAt(factor: Double, sx: Double, sy: Double) {
        userMovedCamera = true
        val newZoom = (zoom * factor).coerceIn(minZoom(), maxZoom())
        val f = newZoom / zoom
        camX = sx - (sx - camX) * f
        camY = sy - (sy - camY) * f
        zoom = newZoom
        clampCamera()
    }

    private fun screenToField(sx: Double, sy: Double): Pair<Float, Float> {
        val wx = (sx - camX) / zoom
        val wy = (sy - camY) / zoom
        return wx.toFloat() to (-wy).toFloat()
    }

    // ================================================================ input (see PointerInput)

    override fun onTap(x: Double, y: Double) = onTapAt(x, y)

    override fun onPan(dx: Double, dy: Double) {
        if (overlay != null) return
        userMovedCamera = true
        camX += dx
        camY += dy
        clampCamera()
    }

    override fun onZoom(factor: Double, cx: Double, cy: Double) {
        if (overlay != null) return
        zoomAt(factor, cx, cy)
    }

    private fun onTapAt(sx: Double, sy: Double) {
        if (overlay != null) return
        if (sy < topBarH || sy > screenH - bottomBarH) return
        val (fx, fy) = screenToField(sx, sy)
        val hex = game.field.hexAtPoint(fx, fy)
        if (editor != null) {
            editorTap(editor, hex)
            return
        }
        val hadUnit = controller.selectedUnit
        controller.tap(hex)
        boatNote = hex?.unit?.takeIf { it.kind == UnitKind.BOAT && game.isPlayerTurn() && game.isCurrentTurn(it.fraction) }?.let { b ->
            when {
                b.anchored -> Str.BOAT_ANCHORED
                game.isWinter -> Str.BOAT_FROZEN
                !b.isReadyToMove -> Str.BOAT_USED
                !b.hasCargo -> Str.BOAT_EMPTY
                game.boatTargets(b).isEmpty() -> Str.BOAT_NOWHERE
                else -> Str.BOAT_SAIL
            }
        }
        refreshHud()
        if (controller.selectedUnit != null && controller.selectedUnit !== hadUnit) assets.play("select_unit")
    }

    // ================================================================ turn flow

    private fun startTurnIfNeeded() {
        if (game.isPlayerTurn() && game.playersNumber > 1 && !game.isGameOver) showHandover()
    }

    private fun update(dt: Double) {
        timeSec += dt
        if (editor == null) runMatch(dt)
        if (drawnGameVersion != game.version) {
            drawnGameVersion = game.version
            refreshField()
            refreshOverlay()
            refreshHud()
        }
        if (drawnSelectionVersion != controller.version) {
            drawnSelectionVersion = controller.version
            refreshOverlay()
            refreshHud()
        }
        for (v in unitViews.values) v.update()
    }

    /** AI turns, eliminations, the end screen and autosave: everything that moves a match on. */
    private fun runMatch(dt: Double) {
        if (!game.isGameOver && overlay == null) {
            if (!game.isPlayerTurn()) {
                aiTimer += dt
                if (aiTimer >= AI_DELAY) {
                    aiTimer = 0.0
                    game.performAiTurn()
                    game.endTurn()
                    onTurnChanged()
                }
            } else if (game.currentHumanIsEliminated()) {
                if (allHumansEliminated()) showEnd() else {
                    game.endTurn()
                    onTurnChanged()
                }
            }
        }
        if (game.isGameOver && overlay == null) showEnd()
        autosave()

        if (drawnTurn != game.turn) {
            drawnTurn = game.turn
            if (game.isPlayerTurn()) controller.onTurnStarted()
        }
    }

    private var savedVersion = -1

    /** Keeps the match in storage during human turns, so closing the page loses nothing; cleared when it ends. */
    private fun autosave() {
        if (game.playersNumber == 0) return
        if (game.isGameOver || allHumansEliminated()) {
            if (savedVersion != -2) {
                app.clearSave()
                savedVersion = -2
            }
            return
        }
        if (!game.isPlayerTurn() || savedVersion == game.version) return
        savedVersion = game.version
        app.saveGame(game)
    }

    /** Consolidated attack, defense and money of every kingdom; opened by the chart button. */
    private fun showStats() {
        if (overlay != null) return
        overlayRebuild = { showStats() }
        // largest first; under fog, turn order instead, so the ranking doesn't give hidden kingdoms away
        val all = game.allKingdomStats().sortedWith(
            if (seenHexes != null) compareBy<KingdomStats> { !it.alive }.thenBy { it.fraction }
            else compareBy<KingdomStats> { !it.alive }.thenByDescending { it.hexes }
        )
        val c = Container()
        c.solidRect(screenW, screenH, RGBA(0, 0, 0, 0xA0))
        val cw = minOf(screenW * 0.94, 760 * ui)
        val rowH = 66 * ui
        val headH = 120 * ui
        val legendH = 86 * ui
        val ch = headH + all.size * rowH + legendH
        val cx = (screenW - cw) / 2
        val cy = ((screenH - ch) / 2).coerceAtLeast(topBarH + 8 * ui)
        c.roundRect(Size(cw, ch), RectCorners(24 * ui), fill = RGBA(0x24, 0x2a, 0x36, 0xF6)) { xy(cx, cy) }
        val pad = 18 * ui
        val nameW = (cw - 2 * pad) * 0.36
        val colW = (cw - 2 * pad - nameW) / 4
        fun colX(i: Int) = cx + pad + nameW + colW * i + colW / 2
        val quiet = RGBA(255, 255, 255, 0x99)
        c.text(Str.STATS_TITLE, 30 * ui, Colors.WHITE, font, TextAlignment.TOP_LEFT) { xy(cx + pad, cy + 16 * ui) }
        c.text("${Str.TURN} ${game.turnsMade + 1}", 18 * ui, quiet, font, TextAlignment.TOP_RIGHT) { xy(cx + cw - pad, cy + 24 * ui) }
        // column headers: icon + word
        val hy = cy + 66 * ui
        val icons = listOf(assets.attackBadges[0], assets.defenseBadges[0], assets.coin, null)
        val words = listOf(Str.STATS_ATTACK, Str.STATS_DEFENSE, Str.STATS_MONEY, Str.STATS_PROFIT)
        for (i in 0 until 4) {
            icons[i]?.let { ic -> c.image(ic) { size(Size(26 * ui, 26 * ui)); xy(colX(i) - 13 * ui, hy - 4 * ui) } }
            c.text(words[i], 15 * ui, quiet, font, TextAlignment.TOP_CENTER) { xy(colX(i), hy + 24 * ui) }
        }
        var y = cy + headH
        for (s in all) {
            val dim = if (s.alive) 1.0 else 0.4
            val mine = game.isPlayerTurn(s.fraction) && game.playersNumber > 0
            if (mine && s.alive) c.roundRect(Size(cw - 2 * pad + 12 * ui, rowH - 6 * ui), RectCorners(12 * ui), fill = RGBA(255, 255, 255, 0x14)) { xy(cx + pad - 6 * ui, y) }
            c.image(assets.hexFor(s.fraction)) { size(Size(36 * ui, 36 * ui * assets.hexAspect)); xy(cx + pad, y + 10 * ui); alpha = dim }
            val nx = cx + pad + 46 * ui
            c.text(Str.player(s.fraction, game.playersNumber), 21 * ui, Colors.WHITE, font, TextAlignment.TOP_LEFT) { xy(nx, y + 8 * ui); alpha = dim }
            // under fog, other kingdoms keep their numbers to themselves
            val secret = seenHexes != null && s.fraction != fogViewer && s.alive
            val sub = when {
                !s.alive -> Str.STATS_OUT
                secret -> Str.STATS_FOGGED
                else -> "${s.hexes} casas · ${s.units} un."
            }
            c.text(sub, 14 * ui, quiet, font, TextAlignment.TOP_LEFT) { xy(nx, y + 36 * ui); alpha = dim }
            if (s.alive && secret) {
                for (i in 0 until 4) c.text("?", 22 * ui, quiet, font, TextAlignment.TOP_CENTER) { xy(colX(i), y + 6 * ui) }
            } else if (s.alive) {
                val values = listOf(
                    "${s.attack}" to "máx. ${s.strongestAttacker}",
                    Str.decimal(s.averageDefense) to "${s.fortifications} fort.",
                    "$${s.money}" to "renda ${s.income}",
                    (if (s.profit >= 0) "+${s.profit}" else "${s.profit}") to "manut. ${s.upkeep}",
                )
                for ((i, v) in values.withIndex()) {
                    val color = when {
                        i == 3 && s.profit < 0 -> RGBA(0xff, 0x8a, 0x80)
                        i == 3 -> RGBA(0x9d, 0xe0, 0x8a)
                        else -> Colors.WHITE
                    }
                    c.text(v.first, 22 * ui, color, font, TextAlignment.TOP_CENTER) { xy(colX(i), y + 6 * ui) }
                    c.text(v.second, 13 * ui, quiet, font, TextAlignment.TOP_CENTER) { xy(colX(i), y + 36 * ui) }
                }
            }
            y += rowH
        }
        var ly = y + 10 * ui
        for (line in listOf(Str.STATS_LEGEND_1, Str.STATS_LEGEND_2, Str.STATS_LEGEND_3)) {
            c.text(line, 13 * ui, quiet, font, TextAlignment.TOP_LEFT) { xy(cx + pad, ly) }
            ly += 20 * ui
        }
        PointerInput.register(TapArea(c, 10) {
            c.removeFromParent()
            overlay = null
            overlayRebuild = null
        })
        overlay = c
        hud.addChild(c)
    }

    /** What a build button does; opened by holding the button (or right click). */
    private fun showPieceInfo(a: BuildAction) {
        if (overlay != null) return
        overlayRebuild = { showPieceInfo(a) }
        val (name, text) = Str.piece(a)
        val c = Container()
        c.solidRect(screenW, screenH, RGBA(0, 0, 0, 0xA0))
        val cw = minOf(screenW * 0.9, 560 * ui)
        val ts = 24 * ui
        val lines = Str.wrap(text, ((cw - 48 * ui) / (ts * 0.5)).toInt().coerceAtLeast(12))
        val iconH = 120 * ui
        val tagH = if (a.isNewPiece) 34 * ui else 0.0
        val ch = 40 * ui + iconH + 60 * ui + 44 * ui + tagH + lines.size * ts * 1.3 + 70 * ui
        val cx = (screenW - cw) / 2
        val cy = ((screenH - ch) / 2).coerceAtLeast(topBarH)
        c.roundRect(Size(cw, ch), RectCorners(24 * ui), fill = RGBA(0x24, 0x2a, 0x36, 0xF4)) { xy(cx, cy) }
        val icon = iconFor(a)
        var y = cy + 30 * ui
        val iw = iconH * icon.width / icon.height
        c.image(icon) { size(Size(iw, iconH)); xy(screenW / 2 - iw / 2, y) }
        y += iconH + 14 * ui
        c.text(name, 38 * ui, Colors.WHITE, font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y) }
        y += 52 * ui
        val upkeep = controller.upkeep(a)
        val stats = "${Str.PRICE} $${controller.price(a)} · ${Str.UPKEEP} " + (if (upkeep == 0) "0" else "$upkeep ${Str.PER_TURN}")
        c.text(stats, 22 * ui, RGBA(0xf5, 0xd0, 0x60), font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y) }
        y += 44 * ui
        if (a.isNewPiece) {
            c.text(Str.NEW_PIECE, 18 * ui, RGBA(0x9f, 0xd8, 0xff), font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y - 8 * ui) }
            y += tagH
        }
        for (line in lines) {
            c.text(line, ts, Colors.WHITE, font, TextAlignment.TOP_LEFT) { xy(cx + 24 * ui, y) }
            y += ts * 1.3
        }
        c.text(Str.TAP_TO_CLOSE, 20 * ui, RGBA(255, 255, 255, 0x99), font, TextAlignment.TOP_CENTER) { xy(screenW / 2, y + 16 * ui) }
        PointerInput.register(TapArea(c, 10) {
            c.removeFromParent()
            overlay = null
            overlayRebuild = null
        })
        overlay = c
        hud.addChild(c)
    }

    private fun allHumansEliminated() = game.playersNumber > 0 && (0 until game.playersNumber).none { game.isFractionAlive(it) }

    private var lastHumanTurn = -1

    private fun onTurnChanged() {
        if (game.isPlayerTurn() && !game.isGameOver && !game.currentHumanIsEliminated()) {
            if (game.playersNumber > 1 && lastHumanTurn != game.turn) showHandover()
            lastHumanTurn = game.turn
        }
    }

    private fun showHandover() {
        overlayRebuild = { showHandover() }
        val c = Container()
        c.solidRect(screenW, screenH, RGBA(0, 0, 0, 0xA0))
        c.image(assets.hexFor(game.turn)) {
            size(Size(140 * ui, 140 * ui * assets.hexAspect))
            xy(screenW / 2 - 70 * ui, screenH * 0.35)
        }
        c.text("${Str.PLAYER_TURN} ${game.turn + 1}", 40 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_CENTER) {
            xy(screenW / 2, screenH * 0.35 + 190 * ui)
        }
        c.text(Str.TAP_TO_START, 26 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_CENTER) {
            xy(screenW / 2, screenH * 0.35 + 250 * ui)
        }
        PointerInput.register(TapArea(c, 10) {
            c.removeFromParent()
            overlay = null
            overlayRebuild = null
        })
        overlay = c
        hud.addChild(c)
    }

    private fun showEnd() {
        overlayRebuild = { showEnd() }
        val c = Container()
        c.solidRect(screenW, screenH, RGBA(0, 0, 0, 0xA0))
        PointerInput.register(TapArea(c, 10) {})
        val winner = game.winner
        val title = when {
            winner < 0 -> Str.DEFEAT
            game.playersNumber == 1 -> if (winner == 0) Str.VICTORY else Str.DEFEAT
            else -> Str.WINNER
        }
        c.text(title, 64 * ui, Colors.WHITE, font, TextAlignment.MIDDLE_CENTER) { xy(screenW / 2, screenH * 0.33) }
        if (winner >= 0) {
            c.image(assets.hexFor(winner)) {
                size(Size(120 * ui, 120 * ui * assets.hexAspect))
                xy(screenW / 2 - 60 * ui, screenH * 0.33 + 60 * ui)
            }
        }
        val bw = 320 * ui
        val bh = 80 * ui
        c.uiButton(bw, bh, font, Str.NEW_GAME, textSize = 32 * ui, bg = RGBA(0x3c, 0x9a, 0x4a, 0xF0)).apply {
            xy((screenW - bw) / 2, screenH * 0.6)
            onTap(priority = 11) { app.startGame(app.settings) }
        }
        c.uiButton(bw, bh, font, Str.MENU, textSize = 32 * ui).apply {
            xy((screenW - bw) / 2, screenH * 0.6 + bh * 1.25)
            onTap(priority = 11) { app.showMenu() }
        }
        overlay = c
        hud.addChild(c)
        if (winner >= 0 && winner < game.playersNumber && !endSoundPlayed) assets.play("coin")
        endSoundPlayed = true
    }

    companion object {
        const val MOVE_TIME = 0.22
        const val JUMP_PERIOD = 0.5
        const val AI_DELAY = 0.12
        val HALF_SQRT3 = kotlin.math.sqrt(3.0) / 2

        /** Fraction of the sprite box above a hex centre (sprites stand at 80% of their 100x100 viewBox). */
        const val SPRITE_FOOT = 0.8

        private val OWNER_TOOLS = setOf(EditorTool.TOWN, EditorTool.TOWER, EditorTool.STRONG_TOWER, EditorTool.FARM, EditorTool.WALL, EditorTool.UNIT)
        private val LAND_TOOLS = setOf(EditorTool.TREE, EditorTool.GRAVE, EditorTool.TREASURE, EditorTool.LIGHTHOUSE, EditorTool.RUIN, EditorTool.FISHING, EditorTool.ERASE)

        /** Attack badge diameter, in hex sizes. */
        const val ATTACK_BADGE = 0.9
        const val TIMER_BADGE = 0.75
    }
}
