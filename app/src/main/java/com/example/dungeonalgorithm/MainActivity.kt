package com.example.dungeonalgorithm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dungeonalgorithm.ui.theme.Dimens
import com.example.dungeonalgorithm.ui.theme.DungeonAlgorithmTheme
import com.example.dungeonalgorithm.ui.theme.DungeonColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barras del sistema con iconos claros sobre el fondo oscuro
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            DungeonAlgorithmTheme {
                DungeonGameScreen()
            }
        }
    }
}

@Composable
fun DungeonGameScreen() {
    // Estado del juego. El mapa se genera dentro de remember (antes se generaba en un
    // LaunchedEffect DESPUÉS del primer dibujo y el canvas podía quedarse todo en pared).
    var dungeon by remember { mutableStateOf(newDungeon()) }
    // El mapa (terrain) y las posiciones de DungeonGenerator NO son estado de Compose: si solo
    // cambian ellos, nada se vuelve a dibujar. Este contador sí es estado de Compose;
    // se incrementa en cada cambio del mapa y el canvas lo lee, así se redibuja siempre.
    var version by remember { mutableIntStateOf(0) }
    var gameState by remember { mutableStateOf("playing") } // "playing", "won", "lost"
    // "Ver ruta": 3 usos por partida; cada uso muestra la ruta durante HINT_TURNS movimientos
    var hintsLeft by remember { mutableIntStateOf(MAX_HINTS) }
    var hintTurns by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf(startMessage(dungeon)) }
    var highlightPath by remember { mutableStateOf(listOf<Cell>()) }
    // Mochila: "none", "swap" (llevar o soltar, durante la partida) o "result" (al escapar)
    var knapsackStage by remember { mutableStateOf("none") }
    var playerSelection by remember { mutableStateOf<KnapsackSelection?>(null) }
    var algoMode by remember { mutableStateOf(false) }

    fun resetGame() {
        dungeon = newDungeon()
        version++
        statusMsg = startMessage(dungeon)
        gameState = "playing"
        hintsLeft = MAX_HINTS
        hintTurns = 0
        highlightPath = emptyList()
        knapsackStage = "none"
        playerSelection = null
    }

    fun onPlayerMove(dRow: Int, dCol: Int) {
        // Mientras el diálogo de llevar o soltar está abierto el turno no avanza
        if (gameState != "playing" || knapsackStage == "swap") return
        val turn = dungeon.playTurn(dRow, dCol)
        if (turn.result == DungeonGenerator.MoveResult.BLOCKED) return  // chocar con una pared no gasta el turno
        version++  // algo cambió: hay que redibujar
        when (turn.result) {
            DungeonGenerator.MoveResult.WON -> {
                gameState = "won"
                statusMsg = "¡Escapaste de la mazmorra!"
                // La DP en retrospectiva sobre todo lo que vio, con la misma W
                if (dungeon.seen.isNotEmpty()) {
                    val sel = Knapsack.selectionOf(dungeon.seen, dungeon.backpack.map { dungeon.seen.indexOf(it) }.sorted())
                    playerSelection = sel
                    val best = Knapsack.solve(dungeon.seen, dungeon.capacity).best.totalValue
                    statusMsg = "¡Escapaste! Valor ${sel.totalValue} de un óptimo de $best"
                    knapsackStage = "result"
                }
            }
            DungeonGenerator.MoveResult.CAUGHT -> {
                gameState = "lost"
                statusMsg = "El monstruo te atrapó"
            }
            else -> statusMsg = when {
                turn.mustDecide -> "${dungeon.pending.joinToString { it.item.name }} no cabe: decide qué llevar"
                turn.pickedUp.isNotEmpty() -> "Recogiste " +
                    turn.pickedUp.joinToString(", ") { "${it.name} (peso ${it.weight}, valor ${it.value})" }
                turn.turnsSpent == DungeonGenerator.WATER -> "Agua: perdiste ${turn.turnsSpent} turnos"
                turn.turnsSpent == DungeonGenerator.MUD -> "Lodo: perdiste ${turn.turnsSpent} turnos"
                dungeon.enemySleep > 0 -> "El monstruo despierta en ${dungeon.enemySleep} turnos"
                dungeon.enemyStuck > 0 -> "El monstruo está atascado ${dungeon.enemyStuck} turnos"
                else -> "Llega a la salida"
            }
        }
        if (turn.mustDecide && gameState == "playing") knapsackStage = "swap"
        // La pista dura HINT_TURNS movimientos (se recalcula en cada uno) y luego se apaga
        if (hintTurns > 0) {
            hintTurns--
            highlightPath = if (hintTurns > 0 && gameState == "playing") dungeon.getPathToExit() else emptyList()
        }
    }

    val weight = dungeon.backpack.sumOf { it.weight }
    val value = dungeon.backpack.sumOf { it.value }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DungeonColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Dimens.M, vertical = Dimens.S),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // === ENCABEZADO: título y estado siempre a la vista ===
        Text(
            "DUNGEON ALGORITHM",
            color = DungeonColors.Gold,
            style = MaterialTheme.typography.titleLarge,
            letterSpacing = MaterialTheme.typography.titleLarge.fontSize * 0.08f
        )
        Spacer(Modifier.height(Dimens.S))

        if (!algoMode) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.S)) {
                // Etiqueta y valor del monstruo: cuántos turnos faltan para que se mueva
                val (monsterLabel, monsterText, monsterColor) = when {
                    gameState == "lost" -> Triple("Monstruo", "te atrapó", DungeonColors.Danger)
                    gameState == "won" -> Triple("Monstruo", "quedó atrás", DungeonColors.Success)
                    dungeon.enemySleep > 0 -> Triple("Despierta en", "${dungeon.enemySleep} turnos", DungeonColors.Success)
                    dungeon.enemyStuck > 0 -> Triple("Atascado", "${dungeon.enemyStuck} turnos", DungeonColors.Gold)
                    else -> Triple("Monstruo", "despierto", DungeonColors.Danger)
                }
                StatBox(monsterLabel, monsterText, monsterColor, Modifier.weight(1.3f))
                StatBox("Peso / W", "$weight / ${dungeon.capacity}", DungeonColors.Gold, Modifier.weight(1f))
                StatBox("Valor", "$value", DungeonColors.Gold, Modifier.weight(0.8f))
            }
            Spacer(Modifier.height(Dimens.S))
        }

        // Mensaje del último turno (alto fijo de 2 líneas: el mapa no salta)
        if (!algoMode) Text(
            statusMsg,
            color = when (gameState) {
                "won" -> DungeonColors.Success
                "lost" -> DungeonColors.Danger
                else -> DungeonColors.Text
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (gameState == "playing") FontWeight.Normal else FontWeight.Bold,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(Dimens.XS))

        if (algoMode) {
            AlgorithmModeView(
                dungeon = dungeon,
                onClose = { algoMode = false },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            // === CANVAS DEL MAPA ===
            DungeonCanvas(
                dungeon = dungeon,
                version = version,
                highlightPath = highlightPath,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(Dimens.RadiusSmall))
                    .border(Dimens.MapBorder, DungeonColors.Outline, RoundedCornerShape(Dimens.RadiusSmall))
                    .padding(Dimens.MapBorder)  // el borde no tapa la orilla del mapa
            )

            Spacer(Modifier.height(Dimens.S))

            // === LEYENDA === (el número es el costo en turnos de entrar a la celda)
            MapLegend()

            Spacer(Modifier.height(Dimens.S))

            // === CONTROLES: D-pad a la izquierda, acciones a la derecha (alto fijo) ===
            Row(
                Modifier.fillMaxWidth().height(Dimens.DPadButton * 3 + Dimens.XS * 2),
                horizontalArrangement = Arrangement.spacedBy(Dimens.M),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (gameState == "playing") {
                    DPad(onMove = { dr, dc -> onPlayerMove(dr, dc) })
                } else {
                    EndBanner(won = gameState == "won", modifier = Modifier.width(Dimens.DPadButton * 3 + Dimens.XS * 2).fillMaxHeight())
                }

                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.S, Alignment.CenterVertically)
                ) {
                    if (gameState != "playing") {
                        if (playerSelection != null) DungeonButton(
                            "Ver mochila", { knapsackStage = "result" },
                            Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY
                        )
                        DungeonButton("Nuevo juego", { resetGame() }, Modifier.fillMaxWidth(),
                            kind = if (playerSelection == null) ButtonKind.PRIMARY else ButtonKind.SECONDARY)
                    } else {
                        // Botón ayuda (Dijkstra visual), limitado a MAX_HINTS usos por partida
                        DungeonButton(
                            if (hintTurns > 0) "Ruta: $hintTurns pasos" else "Ver ruta $hintsLeft/$MAX_HINTS",
                            {
                                hintsLeft--
                                hintTurns = HINT_TURNS
                                highlightPath = dungeon.getPathToExit()
                            },
                            Modifier.fillMaxWidth(),
                            kind = ButtonKind.PRIMARY,
                            enabled = hintsLeft > 0 && hintTurns == 0
                        )
                        DungeonButton("Nuevo juego", { resetGame() }, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
                    }
                    // Modo algoritmo: repite paso a paso cómo se generó este mapa
                    DungeonOutlinedButton("Modo algoritmo", { algoMode = true }, Modifier.fillMaxWidth())
                }
            }

            // === MOCHILA: llevar o soltar (en la partida) y resultado (al escapar) ===
            when (knapsackStage) {
                "swap" -> KnapsackSwapDialog(
                    backpack = dungeon.backpack,
                    here = dungeon.treasuresHere(),
                    capacity = dungeon.capacity,
                    onConfirm = { keep ->
                        val dropped = (dungeon.backpack + dungeon.treasuresHere()).filter { it !in keep }
                        if (dungeon.rearrange(keep)) {
                            version++
                            statusMsg = if (dropped.isEmpty()) "Llevas todo lo que había"
                                else "Soltaste ${dropped.joinToString { it.name }}: queda en el suelo"
                            knapsackStage = "none"
                        }
                    },
                    onLeave = {
                        dungeon.rearrange(dungeon.backpack)  // lo nuevo se queda en el suelo
                        version++
                        statusMsg = "Lo nuevo queda en el suelo"
                        knapsackStage = "none"
                    }
                )
                "result" -> playerSelection?.let { sel ->
                    KnapsackResultDialog(dungeon.seen, dungeon.capacity, sel) { knapsackStage = "none" }
                }
            }
        }
    }
}

// Colores del mapa: alias de los tokens del tema (los mismos en el canvas y en la leyenda)
val WALL_COLOR = DungeonColors.Wall
val FLOOR_COLOR = DungeonColors.Floor
val MUD_COLOR = DungeonColors.Mud
val WATER_COLOR = DungeonColors.Water
val PLAYER_COLOR = DungeonColors.Player
val EXIT_COLOR = DungeonColors.Exit
val ENEMY_COLOR = DungeonColors.Monster
val TREASURE_COLOR = DungeonColors.Treasure
val PATH_COLOR = DungeonColors.Path.copy(alpha = 0.55f)

/** Usos de "Ver ruta" por partida y cuántos movimientos dura visible cada uso */
const val MAX_HINTS = 3
const val HINT_TURNS = 5

private fun startMessage(d: DungeonGenerator) =
    if (d.enemySleep > 0) "Llega a la salida antes de que despierte el monstruo"
    else "Llega a la salida: el monstruo ya está despierto"

private fun newDungeon() = DungeonGenerator(cols = 35, rows = 22).apply { generate() }

@Composable
fun DungeonCanvas(
    dungeon: DungeonGenerator,
    version: Int,
    highlightPath: List<Cell>,
    modifier: Modifier = Modifier
) {
    val pathSet = remember(highlightPath) { highlightPath.toSet() }

    Canvas(modifier = modifier) {
        // Leer la versión dentro del bloque de dibujo: cuando cambia, Compose vuelve a dibujar
        @Suppress("UNUSED_VARIABLE") val v = version
        val cellW = size.width / dungeon.cols
        val cellH = size.height / dungeon.rows

        // 1) Terreno
        for (r in 0 until dungeon.rows) {
            for (c in 0 until dungeon.cols) {
                val color = when (dungeon.terrain[r][c]) {
                    DungeonGenerator.WALL -> WALL_COLOR
                    DungeonGenerator.MUD -> MUD_COLOR
                    DungeonGenerator.WATER -> WATER_COLOR
                    else -> FLOOR_COLOR
                }
                drawRect(
                    color = color,
                    topLeft = Offset(c * cellW, r * cellH),
                    size = Size(cellW - 1f, cellH - 1f)
                )
                if (Cell(r, c) in pathSet) drawRect(  // Camino Dijkstra encima del terreno
                    color = PATH_COLOR,
                    topLeft = Offset(c * cellW, r * cellH),
                    size = Size(cellW - 1f, cellH - 1f)
                )
            }
        }

        // 2) Salida, jugador y enemigo (se guardan como posiciones, encima del terreno)
        fun drawEntity(cell: Cell, fill: Color, dot: Color?) {
            drawRect(fill, Offset(cell.col * cellW, cell.row * cellH), Size(cellW - 1f, cellH - 1f))
            if (dot != null) drawCircle(
                dot,
                radius = minOf(cellW, cellH) * 0.3f,
                center = Offset(cell.col * cellW + cellW / 2, cell.row * cellH + cellH / 2)
            )
        }
        // Tesoros: rombo dorado
        for (t in dungeon.treasures) {
            val cx = t.cell.col * cellW + cellW / 2; val cy = t.cell.row * cellH + cellH / 2
            val rr = minOf(cellW, cellH) * 0.38f
            drawPath(Path().apply {
                moveTo(cx, cy - rr); lineTo(cx + rr, cy); lineTo(cx, cy + rr); lineTo(cx - rr, cy); close()
            }, TREASURE_COLOR)
        }
        drawEntity(dungeon.exitPos, EXIT_COLOR, null)
        drawEntity(dungeon.playerPos, PLAYER_COLOR, DungeonColors.Text)
        // Anillo dorado alrededor del jugador: se encuentra de un vistazo
        drawCircle(
            DungeonColors.Gold, radius = minOf(cellW, cellH) * 0.95f,
            center = Offset(dungeon.playerPos.col * cellW + cellW / 2, dungeon.playerPos.row * cellH + cellH / 2),
            style = Stroke(width = 3f)
        )
        // Monstruo dormido o atascado: punto gris en vez de amarillo
        val idle = dungeon.enemySleep > 0 || dungeon.enemyStuck > 0
        drawEntity(dungeon.enemyPos, ENEMY_COLOR, if (idle) DungeonColors.MonsterIdle else DungeonColors.MonsterAwake)
    }
}

enum class Arrow(val dRow: Int, val dCol: Int, val label: String) {
    UP(-1, 0, "Arriba"), LEFT(0, -1, "Izquierda"), RIGHT(0, 1, "Derecha"), DOWN(1, 0, "Abajo")
}

/** Cruceta 3×3 con botones de 56 dp; las flechas se dibujan (no dependen de la fuente). */
@Composable
fun DPad(onMove: (Int, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.XS)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.XS)) {
            Spacer(Modifier.size(Dimens.DPadButton)); DPadButton(Arrow.UP, onMove); Spacer(Modifier.size(Dimens.DPadButton))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.XS)) {
            DPadButton(Arrow.LEFT, onMove)
            Box(Modifier.size(Dimens.DPadButton).background(DungeonColors.Surface, RoundedCornerShape(Dimens.Radius)))
            DPadButton(Arrow.RIGHT, onMove)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.XS)) {
            Spacer(Modifier.size(Dimens.DPadButton)); DPadButton(Arrow.DOWN, onMove); Spacer(Modifier.size(Dimens.DPadButton))
        }
    }
}

@Composable
fun DPadButton(arrow: Arrow, onMove: (Int, Int) -> Unit) {
    Button(
        onClick = { onMove(arrow.dRow, arrow.dCol) },
        modifier = Modifier.size(Dimens.DPadButton).semantics { contentDescription = arrow.label },
        shape = RoundedCornerShape(Dimens.Radius),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = DungeonColors.Button, contentColor = DungeonColors.Gold)
    ) {
        Canvas(Modifier.size(Dimens.L)) {
            val w = size.width; val h = size.height
            val p = Path().apply {
                when (arrow) {
                    Arrow.UP -> { moveTo(w / 2, 0f); lineTo(w, h); lineTo(0f, h) }
                    Arrow.DOWN -> { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w / 2, h) }
                    Arrow.LEFT -> { moveTo(0f, h / 2); lineTo(w, 0f); lineTo(w, h) }
                    Arrow.RIGHT -> { moveTo(0f, 0f); lineTo(w, h / 2); lineTo(0f, h) }
                }
                close()
            }
            drawPath(p, DungeonColors.Gold)
        }
    }
}

/** Ocupa el lugar del D-pad al terminar: el resultado queda grande y a la vista. */
@Composable
fun EndBanner(won: Boolean, modifier: Modifier = Modifier) {
    val color = if (won) DungeonColors.Success else DungeonColors.Danger
    Column(
        modifier
            .background(DungeonColors.Surface, RoundedCornerShape(Dimens.Radius))
            .border(Dimens.MapBorder, color, RoundedCornerShape(Dimens.Radius))
            .padding(Dimens.M),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(if (won) "VICTORIA" else "DERROTA", color = color, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(Dimens.XS))
        Text(
            if (won) "Escapaste de la mazmorra" else "El monstruo te atrapó",
            color = DungeonColors.TextMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
        )
    }
}

/** Leyenda compacta en FlowRow: se acomoda sola en pantallas angostas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapLegend() {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.M, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Dimens.XS)
    ) {
        LegendItem(WALL_COLOR, "Pared")
        LegendItem(FLOOR_COLOR, "Suelo 1")
        LegendItem(MUD_COLOR, "Lodo 3")
        LegendItem(WATER_COLOR, "Agua 5")
        LegendItem(PLAYER_COLOR, "Jugador")
        LegendItem(ENEMY_COLOR, "Monstruo")
        LegendItem(TREASURE_COLOR, "Tesoro")
        LegendItem(EXIT_COLOR, "Salida")
        LegendItem(PATH_COLOR, "Ruta")
    }
    Text(
        "El número es lo que cuesta entrar, en turnos",
        color = DungeonColors.TextMuted, fontSize = Dimens.TextSmall, textAlign = TextAlign.Center
    )
}
