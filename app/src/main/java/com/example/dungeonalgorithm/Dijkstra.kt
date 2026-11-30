package com.example.dungeonalgorithm

import java.util.PriorityQueue

/**
 * ======================================================
 * ALGORITMO 3: DIJKSTRA — CAMINO DE MENOR COSTO
 * ======================================================
 * Propósito en el juego:
 *   1. IA del ENEMIGO: el monstruo sigue la ruta de menor costo hacia el jugador.
 *   2. AYUDA al jugador ("Ver ruta"): la ruta de menor costo hacia la salida.
 *   3. Generación: distancias reales desde el jugador para ubicar la salida y al enemigo.
 *
 * El grafo: cada celda transitable es un nodo y tiene hasta 4 vecinos.
 * El peso de la arista u → v es el COSTO de entrar a v (lo que dice la celda):
 *   0 = pared (no se puede entrar), 1 = suelo, 3 = lodo, 5 = agua.
 *
 * Complejidad:
 *   Con PriorityQueue (min-heap): O((V + E) log V)
 *   En un grid 2D con 4 vecinos: E ≤ 4V  →  O(V log V)
 *
 * Optimización incluida: EARLY EXIT (parar al sacar el destino de la cola)
 */

/** Celda del grid: fila (row) y columna (col) */
data class Cell(val row: Int, val col: Int)

/** Nodo en la cola de prioridad: (distancia acumulada, celda) */
private data class DijkstraNode(val dist: Int, val cell: Cell) : Comparable<DijkstraNode> {
    override fun compareTo(other: DijkstraNode) = this.dist.compareTo(other.dist)
}

object Dijkstra {

    /** Costo de una pared: no se puede entrar */
    const val BLOCKED = 0
    /** Distancia de una celda que no se alcanzó */
    const val INF = Int.MAX_VALUE

    // Las 4 direcciones posibles: arriba, abajo, izquierda, derecha
    val DIRECTIONS = listOf(
        Cell(-1, 0), // arriba
        Cell(1, 0),  // abajo
        Cell(0, -1), // izquierda
        Cell(0, 1)   // derecha
    )

    /**
     * Resultado de una ejecución de Dijkstra desde [start].
     * @property dist       costo mínimo desde start a cada celda (INF si no se alcanza)
     * @property prev       predecesor de cada celda en el camino de menor costo
     * @property visitOrder celdas en el orden en que se sacaron de la cola (para animarlo)
     */
    class Result(
        val start: Cell,
        val dist: Array<IntArray>,
        val prev: Array<Array<Cell?>>,
        val visitOrder: List<Cell>
    ) {
        fun distTo(cell: Cell): Int = dist[cell.row][cell.col]

        /** Recorre prev desde [end] hasta start para armar el camino en orden start→end. */
        fun pathTo(end: Cell): List<Cell> {
            if (dist[end.row][end.col] == INF) return emptyList()
            val path = ArrayList<Cell>()
            var current: Cell? = end
            while (current != null) {
                path.add(current)
                if (current == start) break
                current = prev[current.row][current.col]
            }
            path.reverse()
            return if (path.first() == start) path else emptyList()
        }
    }

    /**
     * Dijkstra desde [start] sobre la matriz de costos [cost].
     * Si se da [target], se detiene al sacarlo de la cola (EARLY EXIT): su distancia
     * ya es definitiva. Si no, calcula la distancia a TODAS las celdas.
     */
    fun run(cost: Array<IntArray>, start: Cell, target: Cell? = null): Result {
        val rows = cost.size
        val cols = cost[0].size

        // Tabla de distancias: infinito al principio
        val dist = Array(rows) { IntArray(cols) { INF } }
        // Tabla de predecesores para reconstruir el camino
        val prev = Array(rows) { arrayOfNulls<Cell>(cols) }
        val visitOrder = ArrayList<Cell>()

        dist[start.row][start.col] = 0

        // Cola de prioridad (min-heap): primero el nodo con menor distancia
        val pq = PriorityQueue<DijkstraNode>()
        pq.add(DijkstraNode(0, start))

        while (pq.isNotEmpty()) {
            val (d, curr) = pq.poll()

            // Si esta entrada en la cola ya está desactualizada, ignorar
            if (d > dist[curr.row][curr.col]) continue
            visitOrder.add(curr)

            // EARLY EXIT: al sacar el destino de la cola su distancia ya es la mínima
            if (curr == target) break

            // Explorar los 4 vecinos
            for (dir in DIRECTIONS) {
                val nr = curr.row + dir.row
                val nc = curr.col + dir.col

                // Verificar límites del grid
                if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) continue
                // Verificar que no sea pared
                val w = cost[nr][nc]
                if (w <= BLOCKED) continue

                val newDist = d + w  // Peso = costo de entrar a la celda vecina

                // RELAJACIÓN: si encontramos una ruta más barata, actualizar
                if (newDist < dist[nr][nc]) {
                    dist[nr][nc] = newDist
                    prev[nr][nc] = curr
                    pq.add(DijkstraNode(newDist, Cell(nr, nc)))
                }
            }
        }

        return Result(start, dist, prev, visitOrder)
    }

    /**
     * Calcula el camino de menor costo desde [start] hasta [end].
     * @return Lista de celdas del camino (incluye start y end), o vacía si no hay camino.
     */
    fun findPath(cost: Array<IntArray>, start: Cell, end: Cell): List<Cell> =
        run(cost, start, end).pathTo(end)

    /** Costo total de un camino: suma del costo de cada celda en la que se entra. */
    fun pathCost(cost: Array<IntArray>, path: List<Cell>): Int =
        path.drop(1).sumOf { cost[it.row][it.col] }
}
