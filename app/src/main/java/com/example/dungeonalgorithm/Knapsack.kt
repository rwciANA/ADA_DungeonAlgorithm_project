package com.example.dungeonalgorithm

/**
 * ======================================================
 * ALGORITMO 4: MOCHILA 0/1 — PROGRAMACIÓN DINÁMICA
 * ======================================================
 * Propósito en el juego:
 *   Durante la partida el jugador recoge tesoros (cada uno con peso y valor).
 *   Al escapar, la mochila solo aguanta W de peso: hay que elegir qué llevarse.
 *   El juego compara la elección del jugador con:
 *     - el ÓPTIMO de la programación dinámica (tabla clásica O(n·W)), y
 *     - el VORAZ por valor/peso, que parece razonable pero puede fallar.
 *
 * Recurrencia (i = cuántos ítems se consideran, w = capacidad disponible):
 *   dp[0][w] = 0
 *   dp[i][w] = dp[i-1][w]                                   si peso_i > w   (no cabe)
 *   dp[i][w] = max(dp[i-1][w], dp[i-1][w - peso_i] + valor_i)  si cabe     (no tomar / tomar)
 *   Respuesta: dp[n][W]
 *
 * Reconstrucción: desde (n, W) hacia atrás; si dp[i][w] != dp[i-1][w] el ítem i se tomó
 * y se resta su peso.
 *
 * Complejidad:
 *   Tiempo O(n·W), espacio O(n·W) (se guarda la tabla completa para reconstruir y mostrarla).
 *   Es pseudo-polinomial: depende del VALOR de W, no de su tamaño en bits. Para el juego
 *   (n ≤ 12, W ≤ 40) son unas 500 celdas. La fuerza bruta sería O(2^n · n).
 */

/** Un objeto para la mochila. */
data class KnapsackItem(val name: String, val weight: Int, val value: Int) {
    init { require(weight > 0 && value >= 0) }
}

/** Una selección de ítems (índices en la lista original) con su peso y valor totales. */
data class KnapsackSelection(val indices: List<Int>, val totalWeight: Int, val totalValue: Int)

/** Resultado de la DP: la tabla completa y la selección óptima reconstruida. */
class KnapsackResult(val table: Array<IntArray>, val best: KnapsackSelection)

object Knapsack {

    /** Llena la tabla dp[i][w] de tamaño (n+1) x (W+1). */
    fun buildTable(items: List<KnapsackItem>, capacity: Int): Array<IntArray> {
        require(capacity >= 0)
        val n = items.size
        val dp = Array(n + 1) { IntArray(capacity + 1) }  // fila 0 = sin ítems = 0
        for (i in 1..n) {
            val (_, weight, value) = items[i - 1]
            for (w in 0..capacity) {
                dp[i][w] = dp[i - 1][w]                        // opción 1: NO tomar el ítem i
                if (weight <= w) {
                    val take = dp[i - 1][w - weight] + value   // opción 2: tomarlo
                    if (take > dp[i][w]) dp[i][w] = take
                }
            }
        }
        return dp
    }

    /** Recorre la tabla desde (n, W) hacia atrás para saber QUÉ ítems se tomaron. */
    fun reconstruct(items: List<KnapsackItem>, table: Array<IntArray>, capacity: Int): KnapsackSelection {
        val chosen = ArrayList<Int>()
        var w = capacity
        for (i in items.size downTo 1) {
            if (table[i][w] != table[i - 1][w]) {  // el valor cambió → el ítem i se tomó
                chosen.add(i - 1)
                w -= items[i - 1].weight
            }
        }
        chosen.reverse()
        return selectionOf(items, chosen)
    }

    /** Programación dinámica completa: tabla + selección óptima. */
    fun solve(items: List<KnapsackItem>, capacity: Int): KnapsackResult {
        val table = buildTable(items, capacity)
        return KnapsackResult(table, reconstruct(items, table, capacity))
    }

    /**
     * VORAZ: ordenar por valor/peso de mayor a menor (con nuestro Merge Sort) y meter
     * cada ítem si todavía cabe. O(n log n), pero NO siempre es óptimo en la versión 0/1
     * (sí lo es en la mochila fraccionaria, donde se puede partir un ítem).
     */
    fun greedy(items: List<KnapsackItem>, capacity: Int): KnapsackSelection {
        // comparar v1/w1 > v2/w2 sin decimales: v1*w2 > v2*w1
        val order = MergeSort.sort(items.indices.toList(), Comparator { a, b ->
            (items[b].value * items[a].weight).compareTo(items[a].value * items[b].weight)
        })
        val chosen = ArrayList<Int>()
        var free = capacity
        for (i in order) {
            if (items[i].weight <= free) {
                chosen.add(i)
                free -= items[i].weight
            }
        }
        chosen.sort()
        return selectionOf(items, chosen)
    }

    /**
     * Capacidad W de la mochila al escapar, según lo que el jugador recogió.
     *
     * Si W fuera mayor o igual al peso recogido, todo cabría y no habría nada que elegir
     * (el voraz y la DP darían lo mismo siempre). Por eso W va entre el 30 % y el 70 % del
     * peso recogido, y dentro de ese rango se prefiere una W donde el voraz NO llegue al
     * óptimo, para que la comparación muestre por qué hace falta la DP. Si no existe
     * ninguna (pasa con pocos tesoros), se usa la mitad.
     *
     * Costo: a lo más ~0,4·P valores de W, cada uno con una DP O(n·W): instantáneo.
     */
    fun chooseCapacity(items: List<KnapsackItem>): Int {
        val total = items.sumOf { it.weight }
        if (items.size < 2) return total  // con 0 o 1 tesoro no hay decisión posible
        val lightest = items.minOf { it.weight }
        val low = maxOf(lightest, total * 30 / 100)
        val high = maxOf(low, minOf(total - 1, total * 70 / 100))
        val half = maxOf(low, minOf(high, total / 2))
        val greedyFails = (low..high).filter { w ->
            greedy(items, w).totalValue < solve(items, w).best.totalValue
        }
        // la W donde falla el voraz más cercana a la mitad; si no hay, la mitad
        return greedyFails.minByOrNull { kotlin.math.abs(it - half) } ?: half
    }

    fun selectionOf(items: List<KnapsackItem>, indices: List<Int>) = KnapsackSelection(
        indices,
        indices.sumOf { items[it].weight },
        indices.sumOf { items[it].value }
    )
}
