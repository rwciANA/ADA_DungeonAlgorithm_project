package com.example.dungeonalgorithm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dungeonalgorithm.ui.theme.DungeonAlgorithmTheme
import com.example.dungeonalgorithm.ui.theme.DungeonColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                statusMsg = "¡VICTORIA! 🏆 Escapaste de la mazmorra"
                // La DP en retrospectiva sobre todo lo que vio, con la misma W
                if (dungeon.seen.isNotEmpty()) {
                    val sel = Knapsack.selectionOf(dungeon.seen, dungeon.backpack.map { dungeon.seen.indexOf(it) }.sorted())
                    playerSelection = sel
                    val best = Knapsack.solve(dungeon.seen, dungeon.capacity).best.totalValue
                    statusMsg = "¡VICTORIA! 🏆 Te llevaste valor ${sel.totalValue} (óptimo: $best)"
                    knapsackStage = "result"
                }
            }
            DungeonGenerator.MoveResult.CAUGHT -> {
                gameState = "lost"
                statusMsg = "GAME OVER 💀 El monstruo te atrapó"
            }
            else -> statusMsg = when {
                turn.mustDecide -> "🎒 ${dungeon.pending.joinToString { it.item.name }} no cabe: decide qué llevar"
                turn.pickedUp.isNotEmpty() -> "💰 Recogiste " +
                    turn.pickedUp.joinToString(", ") { "${it.name} (peso ${it.weight}, valor ${it.value})" }
                turn.turnsSpent == DungeonGenerator.WATER -> "🌊 Agua: perdiste ${turn.turnsSpent} turnos"
                turn.turnsSpent == DungeonGenerator.MUD -> "🟫 Lodo: perdiste ${turn.turnsSpent} turnos"
                dungeon.enemySleep > 0 -> "💤 El monstruo despierta en ${dungeon.enemySleep} turnos"
                dungeon.enemyStuck > 0 -> "El monstruo está atascado (${dungeon.enemyStuck} turnos)"
                else -> "¡Encuentra la salida! 🗝️"
            }
        }
        if (turn.mustDecide && gameState == "playing") knapsackStage = "swap"
        // La pista dura HINT_TURNS movimientos (se recalcula en cada uno) y luego se apaga
        if (hintTurns > 0) {
            hintTurns--
            highlightPath = if (hintTurns > 0 && gameState == "playing") dungeon.getPathToExit() else emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A2E))
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Título
        Text(
            "🏰 Dungeon Algorithm",
            color = Color(0xFFE0C080),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(4.dp))

        // Mensaje de estado
        Text(
            statusMsg,
            color = when (gameState) {
                "won" -> Color(0xFF80FF80)
                "lost" -> Color(0xFFFF6060)
                else -> Color(0xFFB0B0D0)
            },
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        // Mochila: tesoros recogidos y capacidad W
        Text(
            "🎒 peso ${dungeon.backpack.sumOf { it.weight }}/${dungeon.capacity} · " +
                "valor ${dungeon.backpack.sumOf { it.value }}",
            color = Color(0xFFE0C080),
            fontSize = 12.sp
        )

        Spacer(Modifier.height(8.dp))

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
                    .padding(horizontal = 4.dp)
            )

            Spacer(Modifier.height(8.dp))

            // === LEYENDA === (el número es el costo en turnos de entrar a la celda)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendItem(WALL_COLOR, "Pared")
                LegendItem(FLOOR_COLOR, "Suelo (1)")
                LegendItem(MUD_COLOR, "Lodo (3)")
                LegendItem(WATER_COLOR, "Agua (5)")
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendItem(PLAYER_COLOR, "Jugador")
                LegendItem(EXIT_COLOR, "Salida")
                LegendItem(ENEMY_COLOR, "Enemigo")
                LegendItem(TREASURE_COLOR, "Tesoro")
                LegendItem(PATH_COLOR, "Ruta")
            }

            Spacer(Modifier.height(10.dp))

            // === CONTROLES DE MOVIMIENTO (D-PAD) ===
            if (gameState == "playing") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DPadButton("▲") { onPlayerMove(-1, 0) }
                    Row {
                        DPadButton("◀") { onPlayerMove(0, -1) }
                        Spacer(Modifier.width(44.dp))
                        DPadButton("▶") { onPlayerMove(0, 1) }
                    }
                    DPadButton("▼") { onPlayerMove(1, 0) }
                }
            }

            Spacer(Modifier.height(8.dp))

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
                            statusMsg = if (dropped.isEmpty()) "🎒 Llevas todo lo que había"
                                else "🎒 Soltaste ${dropped.joinToString { it.name }} (queda en el suelo)"
                            knapsackStage = "none"
                        }
                    },
                    onLeave = {
                        dungeon.rearrange(dungeon.backpack)  // lo nuevo se queda en el suelo
                        version++
                        statusMsg = "🎒 Lo dejaste en el suelo"
                        knapsackStage = "none"
                    }
                )
                "result" -> playerSelection?.let { sel ->
                    KnapsackResultDialog(dungeon.seen, dungeon.capacity, sel) { knapsackStage = "none" }
                }
            }

            // === BOTONES INFERIORES ===
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (gameState != "playing") {
                    if (playerSelection != null) Button(
                        onClick = { knapsackStage = "result" },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5050A0))
                    ) { Text("📊 Mochila") }
                    Button(
                        onClick = { resetGame() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A7C59))
                    ) { Text("🔄 Nuevo Juego") }
                } else {
                    // Botón ayuda (Dijkstra visual), limitado a MAX_HINTS usos por partida
                    Button(
                        onClick = {
                            hintsLeft--
                            hintTurns = HINT_TURNS
                            highlightPath = dungeon.getPathToExit()
                        },
                        enabled = hintsLeft > 0 && hintTurns == 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5050A0))
                    ) {
                        Text(
                            if (hintTurns > 0) "💡 Ruta visible ($hintTurns)"
                            else "💡 Ver ruta ($hintsLeft/$MAX_HINTS)"
                        )
                    }

                    Button(
                        onClick = { resetGame() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5A3A3A))
                    ) { Text("🔄 Nuevo") }
                }
            }

            // Modo algoritmo: repite paso a paso cómo se generó este mapa
            TextButton(onClick = { algoMode = true }) {
                Text("🎬 Modo algoritmo (BSP → Kruskal → Dijkstra)", color = Color(0xFFB0B0D0))
            }
        }

        Spacer(Modifier.height(16.dp))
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
    if (d.enemySleep > 0) "¡Encuentra la salida! 🗝️ El monstruo despierta en ${d.enemySleep} turnos"
    else "¡Encuentra la salida! 🗝️ El monstruo ya está despierto"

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
        drawEntity(dungeon.playerPos, PLAYER_COLOR, Color.White)
        // Enemigo dormido o atascado: punto gris en vez de amarillo
        val idle = dungeon.enemySleep > 0 || dungeon.enemyStuck > 0
        drawEntity(dungeon.enemyPos, ENEMY_COLOR, if (idle) Color.Gray else Color(0xFFFFFF00))
    }
}

@Composable
fun DPadButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A4A6A))
    ) {
        Text(label, fontSize = 18.sp, color = Color.White)
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color)
        )
        Spacer(Modifier.width(3.dp))
        Text(label, color = Color(0xFFB0B0B0), fontSize = 10.sp)
    }
}
