package com.example.dungeonalgorithm

/**
 * ======================================================
 * ALGORITMO 2: KRUSKAL + UNION-FIND
 * ======================================================
 * Propósito en el juego:
 *   Genera el Árbol de Expansión Mínima (MST) que conecta
 *   TODAS las habitaciones con el mínimo de pasillos,
 *   garantizando que el mapa sea completamente navegable.
 *
 *   Después del MST se agregan unas pocas aristas EXTRA (las descartadas más
 *   cortas) para formar ciclos: así hay rutas alternativas y el jugador puede
 *   rodear al monstruo en vez de quedar atrapado en un árbol sin escapatoria.
 *
 * Complejidad:
 *   Ordenamiento de aristas (Merge Sort): O(E log E)  donde E = n*(n-1)/2
 *   Union-Find (con optimizaciones): O(α(n)) ≈ O(1) por operación
 *   Total: O(E log E)
 */

/** Representa un pasillo entre dos habitaciones; weight = largo del pasillo en L (Manhattan) */
data class Corridor(val roomA: Room, val roomB: Room, val weight: Int)

/**
 * Union-Find (Disjoint Set Union) con dos optimizaciones clave:
 *
 * 1. PATH COMPRESSION: Al buscar la raíz de un nodo, apunta directamente
 *    a la raíz todos los nodos en el camino → future finds son O(1)
 *
 * 2. UNION BY RANK: Siempre se une el árbol más pequeño debajo del más grande
 *    → el árbol nunca crece más de O(log n) de altura
 *
 * Juntas hacen que find() y union() sean casi O(1) (técnicamente O(α(n)))
 */
class UnionFind(size: Int) {
    private val parent = IntArray(size) { it }  // Cada nodo es su propio padre
    private val rank = IntArray(size) { 0 }      // Altura aproximada del árbol

    /**
     * Encuentra la raíz del conjunto al que pertenece x.
     * Aplica PATH COMPRESSION: hace que todos los nodos visitados
     * apunten directamente a la raíz.
     */
    fun find(x: Int): Int {
        if (parent[x] != x) {
            parent[x] = find(parent[x]) // Recursión + comprimir ruta
        }
        return parent[x]
    }

    /**
     * Une los conjuntos de x e y.
     * Devuelve TRUE si se unieron (no había ciclo).
     * Devuelve FALSE si ya estaban en el mismo conjunto (habría ciclo).
     * Aplica UNION BY RANK: el árbol de menor rank queda debajo.
     */
    fun union(x: Int, y: Int): Boolean {
        val rootX = find(x)
        val rootY = find(y)

        if (rootX == rootY) return false  // ¡Ya conectados! → ciclo detectado

        // Unir el de menor rank debajo del de mayor rank
        when {
            rank[rootX] < rank[rootY] -> parent[rootX] = rootY
            rank[rootX] > rank[rootY] -> parent[rootY] = rootX
            else -> { parent[rootY] = rootX; rank[rootX]++ }
        }
        return true
    }
}

/**
 * Resultado de Kruskal, separado para poder explicarlo y dibujarlo:
 * @property sortedEdges todas las aristas en el orden en que Kruskal las revisó
 * @property mst         las n-1 aristas del árbol de expansión mínima
 * @property extras      aristas descartadas que se agregan después para formar ciclos
 */
data class KruskalResult(
    val sortedEdges: List<Corridor>,
    val mst: List<Corridor>,
    val extras: List<Corridor>
) {
    val all: List<Corridor> get() = mst + extras
}

/** Implementación del algoritmo de Kruskal */
object Kruskal {

    /** Fracción de las aristas descartadas que se recuperan para formar ciclos */
    const val EXTRA_RATIO = 0.15
    /** Mínimo de aristas extra (si existen descartadas) */
    const val MIN_EXTRA = 2

    /** Solo el MST (n-1 pasillos, sin ciclos). */
    fun buildCorridors(rooms: List<Room>): List<Corridor> = build(rooms).mst

    /**
     * Calcula el MST de las habitaciones y además elige las aristas extra:
     * las ~15 % más cortas de las descartadas (mínimo [MIN_EXTRA] si hay).
     */
    fun build(
        rooms: List<Room>,
        extraRatio: Double = EXTRA_RATIO,
        minExtra: Int = MIN_EXTRA
    ): KruskalResult {
        if (rooms.size < 2) return KruskalResult(emptyList(), emptyList(), emptyList())

        // PASO 1: Generar TODAS las aristas posibles con su peso = distancia Manhattan
        // entre centros (lo que mide el pasillo en L que se tallaría)
        val edges = mutableListOf<Corridor>()
        for (i in rooms.indices) {
            for (j in i + 1 until rooms.size) {
                val weight = rooms[i].manhattanTo(rooms[j])
                edges.add(Corridor(rooms[i], rooms[j], weight))
            }
        }

        // PASO 2: Ordenar las aristas por peso (distancia) de menor a mayor
        // con nuestro propio Merge Sort (divide y vencerás) en vez del sort de Kotlin
        val sortedEdges = MergeSort.sort(edges, compareBy { it.weight })

        // PASO 3: Iterar aristas e ir agregando las que no formen ciclo
        val uf = UnionFind(rooms.size)
        // Map para encontrar índice de habitación por id
        val roomIndex = rooms.mapIndexed { idx, room -> room.id to idx }.toMap()

        val mst = mutableListOf<Corridor>()
        val discarded = mutableListOf<Corridor>()  // ya quedan ordenadas por peso

        for (edge in sortedEdges) {
            val idxA = roomIndex[edge.roomA.id] ?: continue
            val idxB = roomIndex[edge.roomB.id] ?: continue

            if (mst.size < rooms.size - 1 && uf.union(idxA, idxB)) {
                // No forma ciclo → agregar pasillo al MST
                mst.add(edge)
            } else {
                // Formaría ciclo (o el árbol ya está completo) → descartada
                discarded.add(edge)
            }
        }

        // PASO 4: ciclos a propósito. Las descartadas más cortas son pasillos baratos
        // que crean rutas alternativas sin llenar el mapa de túneles.
        val numExtra = maxOf(minExtra, Math.round(discarded.size * extraRatio).toInt())
            .coerceAtMost(discarded.size)
        val extras = discarded.take(numExtra)

        return KruskalResult(sortedEdges, mst, extras)
    }
}
