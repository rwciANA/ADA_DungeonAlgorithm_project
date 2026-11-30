package com.example.dungeonalgorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Pruebas de los algoritmos (BSP, Merge Sort, Kruskal, Dijkstra) y del generador de mazmorras. */
class AlgoritmosTest {

    // ---------------- MERGE SORT ----------------

    @Test
    fun mergeSort_esEstable() {
        // Mismo peso: deben conservar su orden original (b antes que c)
        val datos = listOf("a" to 3, "b" to 1, "c" to 1, "d" to 0)
        assertEquals(listOf("d", "b", "c", "a"), MergeSort.sort(datos, compareBy { it.second }).map { it.first })
    }

    @Test
    fun mergeSort_genericoIgualAlSortDeKotlin() {
        val rng = Random(42)
        val numeros = List(1000) { rng.nextInt(-500, 500) }
        assertEquals(numeros.sorted(), MergeSort.sort(numeros, naturalOrder()))
        assertEquals(emptyList<Int>(), MergeSort.sort(emptyList<Int>(), naturalOrder()))
    }

    // ---------------- BSP ----------------

    @Test
    fun bsp_salasSinSolapesDentroDelMapaYCantidadRazonable() {
        for (seed in 1..300) {
            val r = BSP.generate(35, 22, Random(seed))
            val rooms = r.rooms
            assertTrue("semilla $seed: ${rooms.size} salas", rooms.size in 4..16)
            assertEquals(r.leaves.size, rooms.size)
            assertEquals(r.leaves.size - 1, r.cuts.size)  // árbol binario: hojas - 1 cortes
            for ((k, a) in rooms.withIndex()) {
                assertTrue("semilla $seed: sala fuera del mapa",
                    a.x >= 1 && a.y >= 1 && a.x + a.width <= 34 && a.y + a.height <= 21)
                assertTrue(a.width >= 3 && a.height >= 3)
                // la sala está dentro de su hoja
                val leaf = r.leaves[k]
                assertTrue(a.x > leaf.x && a.y > leaf.y &&
                    a.x + a.width < leaf.x + leaf.width && a.y + a.height < leaf.y + leaf.height)
                for (b in rooms.drop(k + 1)) assertTrue("semilla $seed: salas solapadas", !a.overlaps(b))
            }
        }
    }

    @Test
    fun bsp_mismaSemillaMismoMapa() {
        assertEquals(BSP.generate(35, 22, Random(9)), BSP.generate(35, 22, Random(9)))
    }

    @Test
    fun bsp_lasHojasCubrenElMapaSinSolaparse() {
        val r = BSP.generate(35, 22, Random(3))
        val cubierta = Array(22) { IntArray(35) }
        for (z in r.leaves) for (y in z.y until z.y + z.height) for (x in z.x until z.x + z.width) cubierta[y][x]++
        assertTrue(cubierta.all { fila -> fila.all { it == 1 } })
    }

    // ---------------- KRUSKAL ----------------

    private fun salas(n: Int, seed: Int): List<Room> {
        val rng = Random(seed)
        return List(n) { Room(it, rng.nextInt(0, 100), rng.nextInt(0, 100), 4, 3) }
    }

    @Test
    fun kruskal_tieneNMenos1AristasYConectaTodo() {
        for (n in listOf(2, 5, 12)) {
            val rooms = salas(n, n)
            val mst = Kruskal.buildCorridors(rooms)
            assertEquals(n - 1, mst.size)
            val uf = UnionFind(n)
            for (c in mst) uf.union(c.roomA.id, c.roomB.id)
            assertTrue("el árbol no conecta todas las salas", rooms.all { uf.find(it.id) == uf.find(0) })
        }
    }

    @Test
    fun kruskal_pesoMinimoIgualAFuerzaBruta() {
        // Con 5 salas hay 5^3 = 125 árboles posibles (Cayley): se prueban todos los subconjuntos de 4 aristas
        val rooms = salas(5, 3)
        val aristas = rooms.indices.flatMap { i -> (i + 1 until rooms.size).map { j -> i to j } }
        var mejor = Int.MAX_VALUE
        for (mask in 0 until (1 shl aristas.size)) {
            if (Integer.bitCount(mask) != rooms.size - 1) continue
            val uf = UnionFind(rooms.size)
            var peso = 0
            var ok = true
            for (k in aristas.indices) if (mask shr k and 1 == 1) {
                val (a, b) = aristas[k]
                if (!uf.union(a, b)) { ok = false; break }
                peso += rooms[a].manhattanTo(rooms[b])
            }
            if (ok) mejor = minOf(mejor, peso)
        }
        assertEquals(mejor, Kruskal.buildCorridors(rooms).sumOf { it.weight })
    }

    @Test
    fun kruskal_pesoEsElLargoDelPasilloEnL() {
        val a = Room(0, 2, 2, 3, 3)   // centro (3, 3)
        val b = Room(1, 10, 7, 3, 3)  // centro (11, 8)
        assertEquals(8 + 5, a.manhattanTo(b))
        assertEquals(13, Kruskal.buildCorridors(listOf(a, b)).single().weight)
    }

    @Test
    fun kruskal_conExtrasSigueConectadoYHayCiclo() {
        for (seed in 1..100) {
            val rooms = BSP.generate(35, 22, Random(seed)).rooms
            val r = Kruskal.build(rooms)
            val n = rooms.size
            assertEquals(n - 1, r.mst.size)
            val descartadas = n * (n - 1) / 2 - (n - 1)
            assertTrue("semilla $seed: ${r.extras.size} extras", r.extras.size >= minOf(2, descartadas))
            assertTrue(r.extras.size <= maxOf(2, Math.round(descartadas * 0.15).toInt()))
            assertTrue("una arista extra repite una del MST", r.extras.none { it in r.mst })
            // Las extras son las descartadas más cortas
            val maxExtra = r.extras.maxOf { it.weight }
            val descartadasNoUsadas = r.sortedEdges.filter { it !in r.mst && it !in r.extras }
            assertTrue(descartadasNoUsadas.all { it.weight >= maxExtra })

            val uf = UnionFind(n)
            var hayCiclo = false
            for (c in r.all) if (!uf.union(c.roomA.id, c.roomB.id)) hayCiclo = true
            assertTrue("semilla $seed: no hay ciclo", hayCiclo)
            assertTrue("semilla $seed: no conecta todo", rooms.all { uf.find(it.id) == uf.find(0) })
        }
    }

    // ---------------- DIJKSTRA ----------------

    @Test
    fun dijkstra_encuentraElCaminoMasCorto() {
        // 0 = libre, 1 = pared. El camino más corto de (0,0) a (0,4) rodea la pared: 10 pasos
        val grid = arrayOf(
            intArrayOf(0, 1, 0, 1, 0),
            intArrayOf(0, 1, 0, 1, 0),
            intArrayOf(0, 0, 0, 1, 0),
            intArrayOf(1, 1, 0, 0, 0),
        )
        val path = Dijkstra.findPath(grid, Cell(0, 0), Cell(0, 4))
        assertEquals(11, path.size)  // 10 pasos = 11 celdas
        assertEquals(Cell(0, 0), path.first())
        assertEquals(Cell(0, 4), path.last())
        // Cada paso es a una celda vecina y libre
        for ((a, b) in path.zipWithNext()) {
            assertEquals(1, Math.abs(a.row - b.row) + Math.abs(a.col - b.col))
            assertEquals(0, grid[b.row][b.col])
        }
    }

    @Test
    fun dijkstra_sinCaminoDevuelveListaVacia() {
        val grid = arrayOf(intArrayOf(0, 1, 0))
        assertTrue(Dijkstra.findPath(grid, Cell(0, 0), Cell(0, 2)).isEmpty())
    }

    // ---------------- GENERADOR ----------------

    @Test
    fun generador_laSalidaSiempreEsAlcanzable() {
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            assertTrue("semilla $seed: salida inalcanzable", d.getPathToExit().isNotEmpty())
            assertTrue("semilla $seed: enemigo sobre jugador o salida",
                d.enemyPos != d.playerPos && d.enemyPos != d.exitPos)
        }
    }

    @Test
    fun generador_elEnemigoNoBorraLaSalida() {
        // El jugador se queda quieto y el enemigo avanza hasta atraparlo; la salida debe seguir en el mapa
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            var turnos = 0
            while (!d.moveEnemy() && turnos++ < 500) {
                val celda = d.grid[d.exitPos.row][d.exitPos.col]
                assertTrue("semilla $seed: la salida desapareció",
                    celda == DungeonGenerator.EXIT || celda == DungeonGenerator.ENEMY)
            }
        }
    }

    @Test
    fun generador_caminarHaciaElEnemigoEsPerder() {
        // El enemigo avanza hasta quedar pegado al jugador y luego el jugador camina hacia él
        val d = DungeonGenerator(cols = 35, rows = 22, seed = 5)
        d.generate()
        fun pegados() = Math.abs(d.enemyPos.row - d.playerPos.row) + Math.abs(d.enemyPos.col - d.playerPos.col) == 1
        var turnos = 0
        while (!pegados() && turnos++ < 500) assertTrue("el enemigo atrapó antes de quedar pegado", !d.moveEnemy())
        assertTrue(pegados())
        assertEquals(DungeonGenerator.MoveResult.CAUGHT,
            d.movePlayer(d.enemyPos.row - d.playerPos.row, d.enemyPos.col - d.playerPos.col))
    }
}
