import korlibs.image.bitmap.*
import korlibs.image.color.*
import korlibs.image.text.*
import korlibs.korge.view.*
import korlibs.math.geom.*

/** Portuguese UI strings (the original game shipped many languages; we start with pt-BR). */
object Str {
    const val TITLE = "Antiyoy"
    const val PLAY = "Jogar"
    const val SIZE = "Mapa"
    const val COLORS = "Cores"
    const val HUMANS = "Humanos"
    const val DIFFICULTY = "IA"
    val SIZE_NAMES = listOf("Pequeno", "Médio", "Grande", "Enorme")
    val DIFFICULTY_NAMES = listOf("Fácil", "Normal", "Difícil", "Especialista", "Balanceador")
    const val SPECTATE = "só IA"
    const val TAP_PROVINCE = "Toque numa província sua"
    const val BOAT_EMPTY = "Barco vazio: toque num soldado e depois no barco"
    const val BOAT_SAIL = "Toque no mar ou numa costa destacada"
    const val BOAT_USED = "O barco já navegou neste turno"
    const val BOAT_ANCHORED = "Barco ancorado: sustenta o desembarque"
    const val BOAT_FROZEN = "Inverno: o mar congelou, o barco não sai"
    const val BOAT_NOWHERE = "Nenhum mar livre ou costa ao alcance"
    const val TURN = "Turno"
    const val VICTORY = "Vitória!"
    const val DEFEAT = "Derrota"
    const val NEW_GAME = "Novo jogo"
    const val MENU = "Menu"
    const val CONTINUE = "Continuar"
    const val PLAYER_TURN = "Vez do jogador"
    const val TAP_TO_START = "Toque para começar"
    const val WINNER = "Vencedor:"
    const val UNDO = "Desfazer"
    const val END_TURN = "Fim"
    const val SOUND_ON = "Som: sim"
    const val SOUND_OFF = "Som: não"
    const val HINT = "Arraste para mover o mapa · pinça, roda ou +/− para zoom"
    const val NEW_PIECES_ON = "Novidades: sim"
    const val NEW_PIECES_OFF = "Novidades: não (clássico)"
    const val WINTER_NOW = "Inverno: fazendas rendem metade, árvores param"
    const val WINTER_NEXT = "O inverno chega no próximo turno"
    const val PLUNDER = "Saque!"
    const val STATS_TITLE = "Resumo dos reinos"
    const val STATS_ATTACK = "Ataque"
    const val STATS_DEFENSE = "Defesa"
    const val STATS_MONEY = "Dinheiro"
    const val STATS_PROFIT = "Saldo"
    const val STATS_YOU = "Você"
    const val STATS_OUT = "eliminado"
    const val STATS_FOGGED = "escondido pela névoa"
    const val MAP_CONTINENT = "Terreno: continente"
    const val MAP_ARCHIPELAGO = "Terreno: arquipélago"
    const val FOG_ON = "Névoa de guerra: sim"
    const val FOG_OFF = "Névoa de guerra: não"
    const val STATS_LEGEND_1 = "Ataque: força somada das unidades que conquistam"
    const val STATS_LEGEND_2 = "Defesa: média das casas · fort.: torres e muralhas"
    const val STATS_LEGEND_3 = "Saldo: renda menos manutenção, por turno"

    fun player(fraction: Int, humans: Int) = when {
        fraction < humans && humans == 1 -> STATS_YOU
        fraction < humans -> "Jogador ${fraction + 1}"
        else -> "IA ${fraction - humans + 1}"
    }

    /** One decimal with a comma, e.g. 1,4. */
    fun decimal(x: Double): String {
        val t = kotlin.math.round(x * 10).toInt()
        return "${t / 10},${t % 10}"
    }
    const val PRICE = "Custo"
    const val UPKEEP = "Manutenção"
    const val PER_TURN = "por turno"
    const val TAP_TO_CLOSE = "Toque para fechar"
    const val HOLD_FOR_HELP = "Segure um botão para ver o que a peça faz"
    const val TREASURE = "Tesouro"
    const val EMPIRE_NOTE = "Império: terra além de 40% rende metade"

    // map editor
    const val EDITOR = "Editor de mapas"
    const val EDITOR_TITLE = "Editor"
    val EDITOR_GROUPS = listOf("Terreno", "Construções", "Unidades", "Especiais")
    const val ED_PLAY = "Jogar este mapa"
    const val ED_RANDOM = "Novo mapa aleatório"
    const val ED_BLANK = "Mapa vazio"
    const val ED_EXIT = "Sair do editor"
    const val ED_BACK = "Voltar"
    const val ED_FROM_MENU = "Tamanho, cores, terreno e novidades vêm do menu."
    const val ED_PLAY_FROM_MENU = "Humanos, IA e névoa também vêm do menu."
    const val ED_MISSING = "Falta um reino (2+ casas) destas cores:"
    const val ED_NEEDS_KINGDOM = "Só numa casa de um reino (pinte a cor antes)"
    const val ED_NEEDS_COAST = "Só numa casa da costa de um reino"
    const val ED_NEEDS_LAND = "Só numa casa de terra"
    const val ED_OUTSIDE = "Fora da área do mapa"

    fun editorHint(tool: antiyoy.core.EditorTool) = when (tool) {
        antiyoy.core.EditorTool.LAND -> "Terra: toque no mar para criar terra neutra"
        antiyoy.core.EditorTool.WATER -> "Mar: toque numa casa para apagá-la"
        antiyoy.core.EditorTool.SHALLOW -> "Raso: água clara onde se constrói ponte"
        antiyoy.core.EditorTool.COLOR -> "Cor: toque para dar a casa a este reino"
        antiyoy.core.EditorTool.ERASE -> "Borracha: tira peça, construção ou especial"
        antiyoy.core.EditorTool.FISHING -> "Pesca: marca ou desmarca a casa"
        antiyoy.core.EditorTool.TREE, antiyoy.core.EditorTool.GRAVE,
        antiyoy.core.EditorTool.TREASURE, antiyoy.core.EditorTool.LIGHTHOUSE, antiyoy.core.EditorTool.RUIN -> "Toque numa casa de terra"
        else -> "Toque numa casa de um reino"
    }

    fun mapSummary(sizeIndex: Int, colors: Int, archipelago: Boolean) =
        "${SIZE_NAMES[sizeIndex]} · $colors cores · ${if (archipelago) "arquipélago" else "continente"}"
    const val NEW_PIECE = "Peça nova (não existe no jogo original)"

    /** Name and rule summary shown when a build button is held. */
    fun piece(a: antiyoy.core.BuildAction): Pair<String, String> = when (a) {
        antiyoy.core.BuildAction.UNIT_1 -> "Camponês" to "Força 1. Conquista casas sem defesa e corta árvores. Junta-se a outros soldados para formar unidades mais fortes."
        antiyoy.core.BuildAction.UNIT_2 -> "Lanceiro" to "Força 2. Vence defesa 1: camponeses e casas protegidas pelo castelo."
        antiyoy.core.BuildAction.UNIT_3 -> "Barão" to "Força 3. Vence defesa 2: torres, muralhas e lanceiros."
        antiyoy.core.BuildAction.UNIT_4 -> "Cavaleiro" to "Força 4. Vence qualquer defesa, inclusive a torre forte. Caro de manter."
        antiyoy.core.BuildAction.SCOUT -> "Batedor" to "Força 1. Anda até 7 casas (os outros andam 4) e toma só terra neutra: não ataca reinos. Não se junta a outros soldados."
        antiyoy.core.BuildAction.MERCENARY -> "Mercenário" to "Força 3 e sem manutenção. Conquista, não se junta a ninguém e vai embora depois de 3 turnos (o número no boneco)."
        antiyoy.core.BuildAction.ARCHER -> "Arqueiro" to "Força 1. Não conquista. Soma +1 à defesa da casa dele e das vizinhas da mesma cor (não acumula com outro arqueiro)."
        antiyoy.core.BuildAction.MONK -> "Monge" to "Força 0: qualquer inimigo toma a casa dele. Não conquista. Uma vez por turno converte um inimigo vizinho de força 1, que passa para o seu lado junto com a casa."
        antiyoy.core.BuildAction.CATAPULT -> "Catapulta" to "Força 0 e anda só 2 casas. Um turno sim, outro não (o relógio mostra a recarga), em vez de andar, destrói uma unidade (vira túmulo), torre, torre forte ou muralha inimiga a 2 a 4 casas. Não acerta as vizinhas: quem chega perto a toma sem risco."
        antiyoy.core.BuildAction.SHIELD -> "Escudeiro" to "Força 1 e nunca ataca. A casa dele e as vizinhas da mesma cor ficam protegidas de tiros de catapulta (dois escudeiros não ampliam a área). De perto, cai como um camponês."
        antiyoy.core.BuildAction.TOWER -> "Torre" to "Defesa 2 na própria casa e nas vizinhas. Segura camponeses e lanceiros."
        antiyoy.core.BuildAction.STRONG_TOWER -> "Torre forte" to "Defesa 3 na própria casa e nas vizinhas; só o cavaleiro passa. Pode ser erguida sobre uma torre."
        antiyoy.core.BuildAction.WALL -> "Muralha" to "Defesa 2 só na própria casa; não protege as vizinhas. Barata e sem manutenção."
        antiyoy.core.BuildAction.FARM -> "Fazenda" to "Rende +4 por turno (+2 no inverno). Precisa ficar ao lado do castelo ou de outra fazenda; cada nova custa 2 a mais."
        antiyoy.core.BuildAction.TREE -> "Árvore" to "Planta uma árvore."
        antiyoy.core.BuildAction.PORT -> "Porto" to "Constrói-se numa casa da costa. Permite ter barcos ao lado dele, enxerga 3 casas e faz a costa de pesca render +1 por casa."
        antiyoy.core.BuildAction.BRIDGE -> "Ponte" to "Transforma um raso (água clara) vizinho em terra sua. Liga ilhas próximas: soldados passam a pé."
        antiyoy.core.BuildAction.BOAT -> "Barco" to "Fica atracado ao lado de um porto. Com um soldado a bordo, navega até 6 casas de mar por turno e pode parar no mar. Ao chegar em qualquer terra, o soldado desembarca (atacando, ou fundando uma colônia numa ilha livre) e o barco volta ao porto. Não navega no inverno."
    }

    /** Greedy word wrap for a monospace-ish estimate of [maxChars] per line. */
    fun wrap(text: String, maxChars: Int): List<String> {
        val lines = ArrayList<String>()
        var cur = StringBuilder()
        for (word in text.split(' ')) {
            if (cur.isNotEmpty() && cur.length + 1 + word.length > maxChars) {
                lines.add(cur.toString())
                cur = StringBuilder()
            }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(word)
        }
        if (cur.isNotEmpty()) lines.add(cur.toString())
        return lines
    }
}

/** Simple rounded button with optional icon and label. */
class UiButton(
    w: Double,
    h: Double,
    private val font: korlibs.image.font.Font,
    label: String = "",
    icon: BmpSlice? = null,
    textSize: Double = 18.0,
    val bg: RGBA = RGBA(0x30, 0x30, 0x38, 0xE0),
) : Container(), Tappable {
    override val view: View get() = this
    override var priority = 0
    private var handler: () -> Unit = {}
    private var longHandler: (() -> Unit)? = null

    override fun onTap() {
        if (enabled) handler()
    }

    /** Long press works even when the button is disabled (it explains a piece you can't afford yet). */
    override fun onLongPress(): Boolean {
        val h = longHandler ?: return false
        h()
        return true
    }

    fun onLongPress(block: () -> Unit): UiButton {
        longHandler = block
        return this
    }

    private val back = roundRect(Size(w, h), RectCorners(h * 0.18), fill = bg)
    private val border = roundRect(Size(w, h), RectCorners(h * 0.18), fill = Colors.TRANSPARENT, stroke = Colors.WHITE, strokeThickness = 3.0).also { it.visible = false }
    private val iconView: Image? = icon?.let {
        val ih = if (label.isEmpty()) h * 0.78 else h * 0.6
        val iw = ih * it.width / it.height
        image(it) {
            size(Size(iw, ih))
            xy((w - iw) / 2, if (label.isEmpty()) (h - ih) / 2 else h * 0.02)
        }
    }
    private val labelView = text(label, textSize, Colors.WHITE, font, TextAlignment.MIDDLE_CENTER) {
        xy(w / 2, if (icon == null) h / 2 else h * 0.83)
    }

    var label: String
        get() = labelView.text
        set(value) {
            labelView.text = value
        }

    var enabled = true
        set(value) {
            field = value
            alpha = if (value) 1.0 else 0.4
        }

    var highlighted = false
        set(value) {
            field = value
            border.visible = value
        }

    /** Registers the tap handler with [PointerInput] (works the same for touch and mouse). */
    fun onTap(priority: Int = 0, block: () -> Unit): UiButton {
        this.priority = priority
        handler = block
        PointerInput.register(this)
        return this
    }
}

fun Container.uiButton(
    w: Double, h: Double, font: korlibs.image.font.Font, label: String = "", icon: BmpSlice? = null,
    textSize: Double = 18.0, bg: RGBA = RGBA(0x30, 0x30, 0x38, 0xE0),
): UiButton = UiButton(w, h, font, label, icon, textSize, bg).addTo(this)
