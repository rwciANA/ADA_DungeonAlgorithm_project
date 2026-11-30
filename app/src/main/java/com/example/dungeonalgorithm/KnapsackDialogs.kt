package com.example.dungeonalgorithm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import com.example.dungeonalgorithm.ui.theme.DungeonColors
import com.example.dungeonalgorithm.ui.theme.Dimens

/**
 * Pantallas de la MOCHILA 0/1:
 *  1. [KnapsackSwapDialog]: al pisar un tesoro que NO cabe, el jugador decide qué soltar
 *     para que entre, o deja el nuevo en el suelo. Se abre durante la partida.
 *  2. [KnapsackResultDialog]: al escapar, lo que te llevaste vs. el óptimo en retrospectiva
 *     de la DP (sobre todo lo que viste) vs. el voraz, y la tabla dp.
 */

/**
 * LLEVAR O SOLTAR. Muestra lo que llevas y lo que hay en esta celda (marcado "nuevo"),
 * con casillas. Empiezan marcadas las cosas que ya llevas; no deja marcar algo que haría
 * pasar W. Lo que quede sin marcar se queda en el suelo de esta celda.
 */
@Composable
fun KnapsackSwapDialog(
    backpack: List<KnapsackItem>,
    here: List<KnapsackItem>,
    capacity: Int,
    onConfirm: (List<KnapsackItem>) -> Unit,
    onLeave: () -> Unit
) {
    val pool = backpack + here
    var selected by remember(backpack, here) { mutableStateOf(backpack.toSet()) }
    val weight = selected.sumOf { it.weight }
    val value = selected.sumOf { it.value }

    AlertDialog(
        onDismissRequest = onLeave,  // tocar fuera = dejar lo nuevo en el suelo
        containerColor = DungeonColors.Surface,
        title = { Text("No cabe: ¿llevar o soltar?", color = DungeonColors.Gold, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Marca lo que llevas. Lo que sueltes queda aquí, en el suelo.",
                    color = DungeonColors.TextMuted, style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(Dimens.M))
                CapacityBar(weight, capacity, value)
                Spacer(Modifier.height(Dimens.M))
                pool.forEach { item ->
                    val checked = item in selected
                    val isNew = item in here
                    val fits = checked || weight + item.weight <= capacity
                    // Toda la fila se puede tocar (no solo la casilla): blanco de 48 dp o más
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.XS / 2)
                            .clip(RoundedCornerShape(Dimens.RadiusSmall))
                            .background(if (checked) DungeonColors.SurfaceHigh else DungeonColors.Background)
                            .border(
                                Dimens.MapBorder / 2,
                                if (isNew) DungeonColors.Gold else DungeonColors.Outline,
                                RoundedCornerShape(Dimens.RadiusSmall)
                            )
                            .toggleable(
                                value = checked,
                                enabled = fits,
                                role = Role.Checkbox,
                                onValueChange = { selected = if (it) selected + item else selected - item }
                            )
                            .heightIn(min = Dimens.TouchMin)
                            .padding(end = Dimens.M),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked, onCheckedChange = null, enabled = fits,
                            modifier = Modifier.padding(horizontal = Dimens.M),
                            colors = CheckboxDefaults.colors(
                                checkedColor = DungeonColors.Gold, checkmarkColor = DungeonColors.OnGold,
                                uncheckedColor = DungeonColors.TextMuted
                            )
                        )
                        Column(Modifier.weight(1f).padding(vertical = Dimens.S)) {
                            Text(
                                item.name,
                                color = if (fits) DungeonColors.Text else DungeonColors.TextDisabled,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "peso ${item.weight} · valor ${item.value}",
                                color = if (fits) DungeonColors.TextMuted else DungeonColors.TextDisabled,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        when {
                            !fits -> Tag("no cabe", DungeonColors.Danger)
                            isNew -> Tag("nuevo", DungeonColors.Gold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            DungeonButton("Llevar lo marcado", { onConfirm(pool.filter { it in selected }) },
                kind = ButtonKind.PRIMARY, enabled = weight <= capacity)
        },
        dismissButton = {
            DungeonButton("Dejar lo nuevo", onLeave)
        }
    )
}

/** Barra de la mochila: cuánto de W está ocupado. */
@Composable
private fun CapacityBar(weight: Int, capacity: Int, value: Int) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text("Peso $weight / $capacity", color = DungeonColors.Text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("Valor $value", color = DungeonColors.Gold, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(Dimens.XS))
        LinearProgressIndicator(
            progress = { if (capacity == 0) 0f else weight.toFloat() / capacity },
            modifier = Modifier.fillMaxWidth().height(Dimens.S).clip(RoundedCornerShape(Dimens.XS)),
            color = DungeonColors.Gold,
            trackColor = DungeonColors.Background,
            drawStopIndicator = {}
        )
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text.uppercase(),
        color = color,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .border(Dimens.MapBorder / 2, color, RoundedCornerShape(Dimens.XS))
            .padding(horizontal = Dimens.S - Dimens.XS / 2, vertical = Dimens.XS / 2)
    )
}

/**
 * Al escapar: [items] son TODOS los tesoros que el jugador vio o tocó y [player] es lo que
 * se llevó (índices en [items]). La DP calcula el óptimo en retrospectiva con la misma W.
 */
@Composable
fun KnapsackResultDialog(
    items: List<KnapsackItem>,
    capacity: Int,
    player: KnapsackSelection,
    onClose: () -> Unit
) {
    val dp = remember(items, capacity) { Knapsack.solve(items, capacity) }
    val greedy = remember(items, capacity) { Knapsack.greedy(items, capacity) }

    fun names(sel: KnapsackSelection) =
        if (sel.indices.isEmpty()) "nada" else sel.indices.joinToString(", ") { items[it].name }

    val best = dp.best.totalValue
    AlertDialog(
        onDismissRequest = onClose,
        // Más ancho que un diálogo normal: la tabla dp necesita espacio
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.L),
        containerColor = DungeonColors.Surface,
        title = { Text("Mochila 0/1", color = DungeonColors.Gold, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Viste ${items.size} tesoros y la mochila aguanta W = $capacity. Tú decidiste " +
                        "sin ver el futuro; la DP mira hacia atrás y encuentra el óptimo.",
                    color = DungeonColors.TextMuted, style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(Dimens.M))
                ResultLine("Tú", player, names(player), DungeonColors.You, best)
                ResultLine("Óptimo (DP)", dp.best, names(dp.best), DungeonColors.Optimal, best)
                ResultLine("Voraz (valor/peso)", greedy, names(greedy), DungeonColors.Greedy, best)
                Spacer(Modifier.height(Dimens.M))
                val gotBest = player.totalValue == best
                Text(
                    if (gotBest) "¡Te llevaste el óptimo!"
                    else if (best - player.totalValue == 1) "Te faltó 1 de valor para el óptimo."
                    else "Te faltaron ${best - player.totalValue} de valor para el óptimo.",
                    color = if (gotBest) DungeonColors.Success else DungeonColors.Gold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(Dimens.XS))
                Text(
                    if (greedy.totalValue < best)
                        "Aquí el voraz falla: toma primero lo de mejor valor/peso y luego ya no " +
                            "cabe la mejor combinación (${greedy.totalValue} < $best)."
                    else
                        "Esta vez el voraz acierta, pero no siempre: en la mochila 0/1 no se " +
                            "pueden partir los tesoros y por eso hace falta la DP.",
                    color = DungeonColors.Text, style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(Dimens.L))
                Text("Tabla dp[i][w] · O(n·W)", color = DungeonColors.Gold, style = MaterialTheme.typography.titleMedium)
                Text(
                    "En verde, el camino de la reconstrucción. Desliza para ver toda la tabla.",
                    color = DungeonColors.TextMuted, style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(Dimens.S))
                DpTable(items, capacity, dp)
            }
        },
        confirmButton = { DungeonButton("Cerrar", onClose, kind = ButtonKind.PRIMARY) }
    )
}

/** Una estrategia: nombre, valor grande, barra contra el óptimo y lo que eligió. */
@Composable
private fun ResultLine(label: String, sel: KnapsackSelection, names: String, color: Color, best: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.XS)
            .clip(RoundedCornerShape(Dimens.RadiusSmall))
            .background(DungeonColors.Background)
            .height(IntrinsicSize.Min)
    ) {
        Box(Modifier.width(Dimens.XS).fillMaxHeight().background(color))
        Column(Modifier.weight(1f).padding(horizontal = Dimens.M, vertical = Dimens.S)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = color, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${sel.totalValue}", color = color, fontSize = Dimens.TextNumber, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(
                progress = { if (best == 0) 0f else sel.totalValue.toFloat() / best },
                modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.XS).height(Dimens.XS)
                    .clip(RoundedCornerShape(Dimens.XS)),
                color = color, trackColor = DungeonColors.SurfaceHigh, drawStopIndicator = {}
            )
            Text("peso ${sel.totalWeight} · $names", color = DungeonColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** La tabla clásica con scroll horizontal. Resalta las celdas (i, w) que recorre la reconstrucción. */
@Composable
private fun DpTable(items: List<KnapsackItem>, capacity: Int, dp: KnapsackResult) {
    // Celdas visitadas al reconstruir: desde (n, W) hacia arriba
    val trace = remember(dp) {
        val cells = HashSet<Pair<Int, Int>>()
        var w = capacity
        for (i in items.size downTo 0) {
            cells.add(i to w)
            if (i > 0 && dp.table[i][w] != dp.table[i - 1][w]) w -= items[i - 1].weight
        }
        cells
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(Dimens.RadiusSmall))
            .border(Dimens.MapBorder / 2, DungeonColors.Outline, RoundedCornerShape(Dimens.RadiusSmall))
            .horizontalScroll(rememberScrollState())
    ) {
        Row {
            TableCell("i \\ w", Dimens.DpLabelW, header = true)
            for (w in 0..capacity) TableCell("$w", Dimens.DpCellW, header = true)
        }
        for (i in 0..items.size) {
            Row {
                TableCell(if (i == 0) "0: —" else "$i: ${items[i - 1].name.take(9)}", Dimens.DpLabelW, header = true)
                for (w in 0..capacity) {
                    TableCell("${dp.table[i][w]}", Dimens.DpCellW, highlight = (i to w) in trace)
                }
            }
        }
    }
}

@Composable
private fun TableCell(text: String, width: Dp, header: Boolean = false, highlight: Boolean = false) {
    Box(
        modifier = Modifier
            .width(width)
            .height(Dimens.DpCellH)
            .background(
                when {
                    highlight -> DungeonColors.DpTrace
                    header -> DungeonColors.DpHeader
                    else -> DungeonColors.Background
                }
            )
            .border(Dimens.MapBorder / 4, DungeonColors.Surface),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = Dimens.TextSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (header || highlight) FontWeight.Bold else FontWeight.Normal,
            color = when {
                highlight -> DungeonColors.Text
                header -> DungeonColors.Gold
                else -> DungeonColors.TextMuted
            },
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
