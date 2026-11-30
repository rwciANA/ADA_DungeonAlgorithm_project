package com.example.dungeonalgorithm

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pantallas de la MOCHILA 0/1 al escapar:
 *  1. [KnapsackChoiceDialog]: el jugador marca qué tesoros se lleva (sin pasar W).
 *  2. [KnapsackResultDialog]: su valor vs. el óptimo de la DP vs. el voraz, y la tabla dp.
 */

/** Paso 1: elegir con checkboxes. No deja marcar un tesoro que haría pasar la capacidad. */
@Composable
fun KnapsackChoiceDialog(
    items: List<KnapsackItem>,
    capacity: Int,
    onConfirm: (List<Int>) -> Unit
) {
    var selected by remember(items) { mutableStateOf(setOf<Int>()) }
    val weight = selected.sumOf { items[it].weight }
    val value = selected.sumOf { items[it].value }

    AlertDialog(
        onDismissRequest = {},  // hay que elegir
        title = { Text("🎒 ¿Qué te llevas?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("La mochila aguanta W = $capacity. Elige los tesoros que más valen sin pasarte.")
                Spacer(Modifier.height(8.dp))
                items.forEachIndexed { i, item ->
                    val checked = i in selected
                    val fits = checked || weight + item.weight <= capacity
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            enabled = fits,
                            onCheckedChange = { selected = if (it) selected + i else selected - i }
                        )
                        Text(
                            "${item.name}  ·  peso ${item.weight}  ·  valor ${item.value}",
                            color = if (fits) Color.Unspecified else Color.Gray
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Peso: $weight / $capacity   Valor: $value", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected.sorted()) }, enabled = weight <= capacity) {
                Text("Llevar")
            }
        }
    )
}

/** Paso 2: comparar la elección del jugador con la DP (óptimo) y con el voraz. */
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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("📊 Mochila 0/1") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ResultLine("Tú", player, names(player), Color(0xFF30C0E0))
                ResultLine("Óptimo (DP)", dp.best, names(dp.best), Color(0xFF4CAF50))
                ResultLine("Voraz (valor/peso)", greedy, names(greedy), Color(0xFFFF9800))
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        player.totalValue == dp.best.totalValue -> "🏆 ¡Elegiste el óptimo!"
                        else -> "Te faltaron ${dp.best.totalValue - player.totalValue} de valor para el óptimo."
                    },
                    fontWeight = FontWeight.Bold
                )
                if (greedy.totalValue < dp.best.totalValue) {
                    Text(
                        "Aquí el voraz FALLA: toma primero lo de mejor valor/peso y luego ya no " +
                            "cabe la mejor combinación (${greedy.totalValue} < ${dp.best.totalValue}).",
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        "Esta vez el voraz acierta, pero no siempre: en la mochila 0/1 no se " +
                            "pueden partir los tesoros y por eso hace falta la DP.",
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Tabla dp[i][w] (O(n·W)); en verde, el camino de la reconstrucción:", fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                DpTable(items, capacity, dp)
            }
        },
        confirmButton = { Button(onClick = onClose) { Text("Cerrar") } }
    )
}

@Composable
private fun ResultLine(label: String, sel: KnapsackSelection, names: String, color: Color) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Text("$label: valor ${sel.totalValue} (peso ${sel.totalWeight})", color = color, fontWeight = FontWeight.Bold)
        Text(names, fontSize = 12.sp)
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
    val cellW = 26.dp
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row {
            TableCell("i \\ w", 70.dp, header = true)
            for (w in 0..capacity) TableCell("$w", cellW, header = true)
        }
        for (i in 0..items.size) {
            Row {
                TableCell(if (i == 0) "0: —" else "$i: ${items[i - 1].name.take(6)}", 70.dp, header = true)
                for (w in 0..capacity) {
                    TableCell("${dp.table[i][w]}", cellW, highlight = (i to w) in trace)
                }
            }
        }
    }
}

@Composable
private fun TableCell(text: String, width: androidx.compose.ui.unit.Dp, header: Boolean = false, highlight: Boolean = false) {
    Box(
        modifier = Modifier
            .width(width)
            .height(20.dp)
            .background(
                when {
                    highlight -> Color(0xFF4CAF50).copy(alpha = 0.6f)
                    header -> Color(0x22888888)
                    else -> Color.Transparent
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
