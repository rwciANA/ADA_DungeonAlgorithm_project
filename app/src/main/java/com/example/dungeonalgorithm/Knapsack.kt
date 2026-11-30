package com.example.dungeonalgorithm

/**
 * ======================================================
 * ALGORITMO 4: MOCHILA 0/1 — PROGRAMACIÓN DINÁMICA
 * ======================================================
 * Propósito en el juego:
 *   La mochila aguanta W de peso desde el inicio (W fija, ver [Knapsack.capacityFor]).
 *   Durante la partida el jugador va decidiendo qué llevar y qué soltar SIN conocer los
 *   tesoros que vienen después. Al escapar, el juego compara lo que se llevó con:
 *     - el ÓPTIMO EN RETROSPECTIVA de la programación dinámica (tabla clásica O(n·W))
 *       sobre todos los tesoros que el jugador vio o tocó, con la misma W, y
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
 *   (n ≤ ~12 tesoros vistos, W ≈ 6–21) son a lo más unas 300 celdas. La fuerza bruta sería O(2^n · n).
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
     * Capacidad W de la mochila, FIJA desde el inicio de la partida y visible.
     *
     * Se calcula con los pesos de todos los tesoros del mapa para que quepan "unos 3":
     *   W = 3 · (peso mediano)
     * La mediana se saca ordenando los pesos con nuestro Merge Sort. Se usa la mediana y no
     * el promedio para que un tesoro muy pesado no infle W. Además W >= el peso más grande,
     * así cualquier tesoro cabe solo (siempre se puede elegir llevarlo).
     *
     * Costo: O(n log n) por el ordenamiento.
     */
    fun capacityFor(items: List<KnapsackItem>): Int {
        if (items.isEmpty()) return 0
        val weights = MergeSort.sort(items.map { it.weight }, naturalOrder())
        val median = weights[weights.size / 2]
        return maxOf(3 * median, weights.last())
    }

    fun selectionOf(items: List<KnapsackItem>, indices: List<Int>) = KnapsackSelection(
        indices,
        indices.sumOf { items[it].weight },
        indices.sumOf { items[it].value }
    )
}
