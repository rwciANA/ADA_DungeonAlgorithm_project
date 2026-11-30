package com.example.dungeonalgorithm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.dungeonalgorithm.ui.theme.DungeonColors
import com.example.dungeonalgorithm.ui.theme.Dimens
import kotlinx.coroutines.delay

/**
 * MODO ALGORITMO: repite paso a paso cómo se generó el mapa actual.
 *   1. BSP: los cortes en el orden de la recursión y la sala de cada hoja.
 *   2. Kruskal: cada arista en el orden del Merge Sort; las aceptadas se pintan con el
 *      color de su componente de Union-Find (al unir dos componentes se recolorean),
 *      las rechazadas (formarían ciclo) parpadean en rojo.
 *   3. Aristas extra (ciclos) en otro color, punteadas.
 *   4. Dijkstra desde el jugador hasta la salida: las celdas en el orden en que salen de
 *      la cola de prioridad (más claro = más cerca) y al final el camino.
 */
sealed class AlgoStep(val caption: String) {
    class Cut(val cut: BspCut) :
        AlgoStep("BSP: corte ${if (cut.vertical) "vertical" else "horizontal"} (profundidad ${cut.depth})")
    class PlaceRoom(val room: Room) : AlgoStep("BSP: hoja → sala ${room.id} de ${room.width}x${room.height}")
    class KruskalEdge(val edge: Corridor, val accepted: Boolean, val roots: IntArray) : AlgoStep(
        "Kruskal: sala ${edge.roomA.id}–${edge.roomB.id} (peso ${edge.weight}) " +
            if (accepted) "✔ une dos componentes" else "✘ formaría ciclo"
    )
    class ExtraEdge(val edge: Corridor) :
        AlgoStep("Ciclos: arista extra ${edge.roomA.id}–${edge.roomB.id} (peso ${edge.weight})")
    class DijkstraVisit(val cells: List<Cell>, val maxDist: Int) :
        AlgoStep("Dijkstra: se saca de la cola la celda más barata (costo ${maxDist})")
    class FinalPath(val path: List<Cell>, val cost: Int) :
        AlgoStep("Dijkstra: ruta de menor costo a la salida = $cost turnos")
}

object AlgorithmTrace {

    /** Reconstruye la secuencia de pasos a partir del mapa ya generado. */
    fun build(d: DungeonGenerator, dijkstraBatch: Int = 4): List<AlgoStep> {
        val steps = ArrayList<AlgoStep>()

        // 1. BSP. Los cortes están en preorden; las salas, una por hoja.
        d.bsp.cuts.forEach { steps.add(AlgoStep.Cut(it)) }
        d.bsp.rooms.forEach { steps.add(AlgoStep.PlaceRoom(it)) }

        // 2. Kruskal: se repite el algoritmo sobre las aristas ya ordenadas por Merge Sort
        val uf = UnionFind(d.rooms.size)
        var accepted = 0
        for (edge in d.kruskal.sortedEdges) {
            if (accepted == d.rooms.size - 1) break
            val ok = uf.union(edge.roomA.id, edge.roomB.id)
            if (ok) accepted++
            steps.add(AlgoStep.KruskalEdge(edge, ok, IntArray(d.rooms.size) { uf.find(it) }))
        }

        // 3. Aristas extra
        d.kruskal.extras.forEach { steps.add(AlgoStep.ExtraEdge(it)) }

        // 4. Dijkstra desde el inicio del jugador hasta la salida (con EARLY EXIT)
        val start = d.playerRoute.firstOrNull() ?: d.playerPos
        val res = Dijkstra.run(d.terrain, start, d.exitPos)
        for (chunk in res.visitOrder.chunked(dijkstraBatch)) {
            steps.add(AlgoStep.DijkstraVisit(chunk, res.distTo(chunk.last())))
        }
        val path = res.pathTo(d.exitPos)
        steps.add(AlgoStep.FinalPath(path, Dijkstra.pathCost(d.terrain, path)))
        return steps
    }

    /** Pausa (ms) después de cada paso para que se pueda seguir con la vista. */
    fun delayFor(step: AlgoStep): Long = when (step) {
        is AlgoStep.Cut -> 450
        is AlgoStep.PlaceRoom -> 180
        is AlgoStep.KruskalEdge -> if (step.accepted) 450 else 250
        is AlgoStep.ExtraEdge -> 550
        is AlgoStep.DijkstraVisit -> 25
        is AlgoStep.FinalPath -> 1500
    }
}

private val COMPONENT_COLORS = DungeonColors.Components
private val EXTRA_COLOR = DungeonColors.Extra

/** Las 4 fases que se ven arriba; la actual se resalta en dorado. */
private val PHASES = listOf("BSP", "Kruskal", "Ciclos", "Dijkstra")

private fun phaseOf(step: AlgoStep?): Int = when (step) {
    null, is AlgoStep.Cut, is AlgoStep.PlaceRoom -> 0
    is AlgoStep.KruskalEdge -> 1
    is AlgoStep.ExtraEdge -> 2
    is AlgoStep.DijkstraVisit, is AlgoStep.FinalPath -> 3
}

/** Qué significa cada color en la fase actual (leyenda de una línea). */
private val PHASE_HINT = listOf(
    "Blanco: cortes (más grueso = menos profundo)",
    "Color: componente de Union-Find · Rojo: formaría ciclo",
    "Rosa punteado: arista extra (ciclo) para rodear al monstruo",
    "Amarillo: cerca · Rojo: lejos · Verde: ruta más barata"
)

/** Pantalla del modo algoritmo: anima los pasos y deja cerrar en cualquier momento. */
@Composable
fun AlgorithmModeView(dungeon: DungeonGenerator, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val steps = remember(dungeon) { AlgorithmTrace.build(dungeon) }
    var shown by remember(dungeon) { mutableIntStateOf(0) }  // cuántos pasos se ven
    var run by remember(dungeon) { mutableIntStateOf(0) }    // cambia al pulsar "Repetir"

    LaunchedEffect(steps, run) {
        while (shown < steps.size) {
            delay(AlgorithmTrace.delayFor(steps[shown]))
            shown = minOf(shown + 1, steps.size)  // "Ir al final" pudo adelantarlo durante la pausa
        }
    }

    val current = if (shown == 0) null else steps[shown - 1]
    val phase = phaseOf(current)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Fases: BSP → Kruskal → Ciclos → Dijkstra
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.XS)) {
            PHASES.forEachIndexed { i, name ->
                val active = i == phase
                Text(
                    "${i + 1}. $name",
                    color = when {
                        active -> DungeonColors.OnGold
                        i < phase -> DungeonColors.Gold
                        else -> DungeonColors.TextMuted
                    },
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(Dimens.RadiusSmall))
                        .background(if (active) DungeonColors.Gold else DungeonColors.Surface)
                        .padding(vertical = Dimens.S)
                )
            }
        }
        Spacer(Modifier.height(Dimens.S))
        LinearProgressIndicator(
            progress = { if (steps.isEmpty()) 0f else shown.toFloat() / steps.size },
            modifier = Modifier.fillMaxWidth().height(Dimens.XS).clip(RoundedCornerShape(Dimens.XS)),
            color = DungeonColors.Gold, trackColor = DungeonColors.Surface, drawStopIndicator = {}
        )
        Spacer(Modifier.height(Dimens.S))
        // Qué está pasando ahora (alto fijo de 2 líneas para que el mapa no salte)
        Text(
            current?.caption ?: "Así se generó este mapa, paso a paso",
            color = DungeonColors.Text, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            minLines = 2, maxLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(Dimens.XS))
        Canvas(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(Dimens.RadiusSmall))
                .border(Dimens.MapBorder, DungeonColors.Outline, RoundedCornerShape(Dimens.RadiusSmall))
                .padding(Dimens.MapBorder)
        ) {
            drawTrace(dungeon, steps, shown)
        }
        Spacer(Modifier.height(Dimens.S))
        Text(
            PHASE_HINT[phase], color = DungeonColors.TextMuted, fontSize = Dimens.TextSmall,
            textAlign = TextAlign.Center, minLines = 2, maxLines = 2, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(Dimens.S))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.S)) {
            DungeonButton("Repetir", { shown = 0; run++ }, Modifier.weight(1f))
            DungeonButton("Ir al final", { shown = steps.size }, Modifier.weight(1f), kind = ButtonKind.PRIMARY)
            DungeonButton("Volver", onClose, Modifier.weight(1f), kind = ButtonKind.DANGER)
        }
    }
}

private fun DrawScope.drawTrace(d: DungeonGenerator, steps: List<AlgoStep>, shown: Int) {
    val cellW = size.width / d.cols
    val cellH = size.height / d.rows
    fun topLeft(col: Int, row: Int) = Offset(col * cellW, row * cellH)
    fun center(r: Room) = Offset(r.centerX() * cellW + cellW / 2, r.centerY() * cellH + cellH / 2)

    val visible = steps.subList(0, shown.coerceIn(0, steps.size))
    val dijkstraStarted = visible.any { it is AlgoStep.DijkstraVisit }

    // Fondo: paredes; cuando arranca Dijkstra se muestra el terreno real
    for (r in 0 until d.rows) for (c in 0 until d.cols) {
        val color = if (!dijkstraStarted) WALL_COLOR else when (d.terrain[r][c]) {
            DungeonGenerator.WALL -> WALL_COLOR
            DungeonGenerator.MUD -> MUD_COLOR
            DungeonGenerator.WATER -> WATER_COLOR
            else -> FLOOR_COLOR
        }
        drawRect(color, topLeft(c, r), Size(cellW - 1f, cellH - 1f))
    }

    if (!dijkstraStarted) {
        // Componentes de Union-Find según el último paso de Kruskal visible
        val roots = visible.lastOrNull { it is AlgoStep.KruskalEdge }?.let { (it as AlgoStep.KruskalEdge).roots }
        fun compColor(roomId: Int) = COMPONENT_COLORS[(roots?.get(roomId) ?: roomId) % COMPONENT_COLORS.size]

        // Salas colocadas
        for (s in visible) if (s is AlgoStep.PlaceRoom) {
            val room = s.room
            drawRect(
                if (roots == null) FLOOR_COLOR else compColor(room.id).copy(alpha = 0.75f),
                topLeft(room.x, room.y), Size(room.width * cellW, room.height * cellH)
            )
        }
        // Cortes del BSP (los más profundos, más finos)
        for (s in visible) if (s is AlgoStep.Cut) {
            val z = s.cut.zone
            val width = (6f - s.cut.depth).coerceAtLeast(1.5f)
            if (s.cut.vertical) drawLine(
                DungeonColors.Cut, topLeft(s.cut.position, z.y), topLeft(s.cut.position, z.y + z.height), width
            ) else drawLine(
                DungeonColors.Cut, topLeft(z.x, s.cut.position), topLeft(z.x + z.width, s.cut.position), width
            )
        }
        // Aristas de Kruskal: aceptadas con el color de su componente; la última rechazada en rojo
        visible.forEachIndexed { i, s ->
            if (s is AlgoStep.KruskalEdge) {
                val a = center(s.edge.roomA); val b = center(s.edge.roomB)
                if (s.accepted) drawLine(compColor(s.edge.roomA.id), a, b, 6f)
                else if (i == visible.lastIndex) drawLine(DungeonColors.Reject, a, b, 4f)
            }
            if (s is AlgoStep.ExtraEdge) drawLine(
                EXTRA_COLOR, center(s.edge.roomA), center(s.edge.roomB), 5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            )
        }
        // Centros de las salas
        for (s in visible) if (s is AlgoStep.PlaceRoom) drawCircle(DungeonColors.RoomCenter, minOf(cellW, cellH) * 0.35f, center(s.room))
    } else {
        // Expansión de Dijkstra: más claro = sacada antes de la cola (más barata)
        val visits = visible.filterIsInstance<AlgoStep.DijkstraVisit>()
        val total = steps.filterIsInstance<AlgoStep.DijkstraVisit>().lastOrNull()?.maxDist?.coerceAtLeast(1) ?: 1
        for (v in visits) for (cell in v.cells) {
            val dist = d.fromPlayer.distTo(cell).coerceAtMost(total)
            val t = dist.toFloat() / total
            drawRect(
                lerp(DungeonColors.HeatNear, DungeonColors.HeatFar, t).copy(alpha = 0.55f),
                topLeft(cell.col, cell.row), Size(cellW - 1f, cellH - 1f)
            )
        }
        val final = visible.lastOrNull() as? AlgoStep.FinalPath
        if (final != null) for (cell in final.path) drawRect(
            DungeonColors.Path, topLeft(cell.col, cell.row), Size(cellW - 1f, cellH - 1f),
            style = Stroke(width = 3f)
        )
        drawRect(PLAYER_COLOR, topLeft(d.playerRoute.firstOrNull()?.col ?: 0, d.playerRoute.firstOrNull()?.row ?: 0), Size(cellW - 1f, cellH - 1f))
        drawRect(EXIT_COLOR, topLeft(d.exitPos.col, d.exitPos.row), Size(cellW - 1f, cellH - 1f))
    }
}
