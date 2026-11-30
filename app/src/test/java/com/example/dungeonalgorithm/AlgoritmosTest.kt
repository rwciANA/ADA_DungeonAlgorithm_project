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
        // 1 = suelo, 0 = pared. El camino más corto de (0,0) a (0,4) rodea la pared: 10 pasos
        val grid = arrayOf(
            intArrayOf(1, 0, 1, 0, 1),
            intArrayOf(1, 0, 1, 0, 1),
            intArrayOf(1, 1, 1, 0, 1),
            intArrayOf(0, 0, 1, 1, 1),
        )
        val path = Dijkstra.findPath(grid, Cell(0, 0), Cell(0, 4))
        assertEquals(11, path.size)  // 10 pasos = 11 celdas
        assertEquals(Cell(0, 0), path.first())
        assertEquals(Cell(0, 4), path.last())
        // Cada paso es a una celda vecina y libre
        for ((a, b) in path.zipWithNext()) {
            assertEquals(1, Math.abs(a.row - b.row) + Math.abs(a.col - b.col))
            assertEquals(1, grid[b.row][b.col])
        }
        assertEquals(10, Dijkstra.pathCost(grid, path))
    }

    @Test
    fun dijkstra_sinCaminoDevuelveListaVacia() {
        val grid = arrayOf(intArrayOf(1, 0, 1))
        assertTrue(Dijkstra.findPath(grid, Cell(0, 0), Cell(0, 2)).isEmpty())
    }

    @Test
    fun dijkstra_prefiereElCaminoBaratoAunqueTengaMasPasos() {
        // De (0,0) a (0,2): por el agua son 2 pasos pero cuesta 5+1 = 6;
        // rodeando por abajo son 4 pasos y cuesta 4. Un BFS elegiría el agua.
        val grid = arrayOf(
            intArrayOf(1, 5, 1),
            intArrayOf(1, 1, 1),
        )
        val path = Dijkstra.findPath(grid, Cell(0, 0), Cell(0, 2))
        assertEquals(listOf(Cell(0, 0), Cell(1, 0), Cell(1, 1), Cell(1, 2), Cell(0, 2)), path)
        assertEquals(4, Dijkstra.pathCost(grid, path))
    }

    /** Referencia simple: relajar todas las aristas hasta que nada cambie (Bellman-Ford). */
    private fun distanciasReferencia(grid: Array<IntArray>, start: Cell): Array<IntArray> {
        val inf = Int.MAX_VALUE
        val d = Array(grid.size) { IntArray(grid[0].size) { inf } }
        d[start.row][start.col] = 0
        var cambio = true
        while (cambio) {
            cambio = false
            for (r in grid.indices) for (c in grid[0].indices) {
                if (d[r][c] == inf) continue
                for (dir in Dijkstra.DIRECTIONS) {
                    val nr = r + dir.row; val nc = c + dir.col
                    if (nr !in grid.indices || nc !in grid[0].indices || grid[nr][nc] == 0) continue
                    if (d[r][c] + grid[nr][nc] < d[nr][nc]) { d[nr][nc] = d[r][c] + grid[nr][nc]; cambio = true }
                }
            }
        }
        return d
    }

    @Test
    fun dijkstra_conPesosIgualQueReferencia() {
        val rng = Random(11)
        val costos = intArrayOf(0, 1, 1, 1, 3, 5)  // pared, suelo (más probable), lodo, agua
        repeat(60) {
            val filas = rng.nextInt(3, 12); val columnas = rng.nextInt(3, 12)
            val grid = Array(filas) { IntArray(columnas) { costos[rng.nextInt(costos.size)] } }
            grid[0][0] = 1
            val res = Dijkstra.run(grid, Cell(0, 0))
            val ref = distanciasReferencia(grid, Cell(0, 0))
            for (r in grid.indices) for (c in grid[0].indices) {
                assertEquals(ref[r][c], res.dist[r][c])
                // el camino reconstruido cuesta exactamente la distancia
                if (ref[r][c] != Int.MAX_VALUE) assertEquals(ref[r][c], Dijkstra.pathCost(grid, res.pathTo(Cell(r, c))))
            }
        }
    }

    // ---------------- TERRENO ----------------

    @Test
    fun terreno_elEnemigoPierdeTurnosEnElAgua() {
        // Pasillo: E agua suelo suelo suelo J. El enemigo entra al agua y se queda 4 turnos.
        val map = arrayOf(intArrayOf(1, 5, 1, 1, 1, 1))
        val d = DungeonGenerator(cols = 6, rows = 1, seed = 1)
        d.loadForTest(map, player = Cell(0, 5), enemy = Cell(0, 0), exit = Cell(0, 5))
        assertTrue(!d.moveEnemy())
        assertEquals(Cell(0, 1), d.enemyPos)
        repeat(4) {
            assertTrue(d.enemyStuck > 0)
            d.moveEnemy()
            assertEquals("atascado no se mueve", Cell(0, 1), d.enemyPos)
        }
        d.moveEnemy()
        assertEquals(Cell(0, 2), d.enemyPos)
    }

    @Test
    fun terreno_elJugadorEnElLodoLeDaTresMovimientosAlEnemigo() {
        val map = arrayOf(intArrayOf(1, 1, 1, 1, 1, 1, 3, 1))
        val d = DungeonGenerator(cols = 8, rows = 1, seed = 1)
        d.loadForTest(map, player = Cell(0, 5), enemy = Cell(0, 0), exit = Cell(0, 7))
        val t = d.playTurn(0, 1)  // el jugador entra al lodo
        assertEquals(DungeonGenerator.MoveResult.MOVED, t.result)
        assertEquals(3, t.turnsSpent)
        assertEquals(Cell(0, 3), d.enemyPos)  // el enemigo avanzó 3 celdas de suelo
    }

    @Test
    fun terreno_hayLodoYAguaYElMapaSigueConectado() {
        var conLodo = 0; var conAgua = 0
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val celdas = d.terrain.flatMap { it.toList() }
            if (DungeonGenerator.MUD in celdas) conLodo++
            if (DungeonGenerator.WATER in celdas) conAgua++
            // todas las celdas transitables se alcanzan desde el jugador
            val res = Dijkstra.run(d.terrain, d.playerPos)
            for (r in 0 until d.rows) for (c in 0 until d.cols)
                if (d.terrain[r][c] != DungeonGenerator.WALL)
                    assertTrue("semilla $seed: celda aislada", res.dist[r][c] != Dijkstra.INF)
        }
        assertTrue(conLodo > 180 && conAgua > 150)
    }

    // ---------------- MOCHILA 0/1 ----------------

    @Test
    fun mochila_dpIgualAFuerzaBruta() {
        val rng = Random(21)
        repeat(300) {
            val n = rng.nextInt(0, 11)
            val items = List(n) { KnapsackItem("t$it", rng.nextInt(1, 10), rng.nextInt(0, 20)) }
            val cap = rng.nextInt(0, 30)
            // Fuerza bruta: probar los 2^n subconjuntos
            var mejor = 0
            for (mask in 0 until (1 shl n)) {
                var peso = 0; var valor = 0
                for (i in 0 until n) if (mask shr i and 1 == 1) { peso += items[i].weight; valor += items[i].value }
                if (peso <= cap) mejor = maxOf(mejor, valor)
            }
            val dp = Knapsack.solve(items, cap)
            assertEquals(mejor, dp.table[n][cap])
            // la selección reconstruida es válida y vale el óptimo
            assertEquals(mejor, dp.best.totalValue)
            assertTrue(dp.best.totalWeight <= cap)
            assertEquals(dp.best.indices.size, dp.best.indices.toSet().size)
            // el voraz nunca pasa la capacidad y nunca supera al óptimo
            val g = Knapsack.greedy(items, cap)
            assertTrue(g.totalWeight <= cap && g.totalValue <= mejor)
        }
    }

    @Test
    fun mochila_elVorazFalla() {
        // W = 10. Por valor/peso el voraz toma la corona (5.0) y ya no cabe otra cosa: 30.
        // Lo óptimo son las dos gemas: 20 + 20 = 40.
        val items = listOf(
            KnapsackItem("Corona", 6, 30),
            KnapsackItem("Gema", 5, 20),
            KnapsackItem("Gema", 5, 20),
        )
        val g = Knapsack.greedy(items, 10)
        val dp = Knapsack.solve(items, 10)
        assertEquals(listOf(0), g.indices)
        assertEquals(30, g.totalValue)
        assertEquals(listOf(1, 2), dp.best.indices)
        assertEquals(40, dp.best.totalValue)
    }

    @Test
    fun mochila_tablaClasica() {
        val items = listOf(KnapsackItem("a", 1, 1), KnapsackItem("b", 3, 4), KnapsackItem("c", 4, 5), KnapsackItem("d", 5, 7))
        val t = Knapsack.buildTable(items, 7)
        assertEquals(listOf(0, 1, 1, 4, 5, 5, 5, 5), t[2].toList())
        assertEquals(listOf(0, 1, 1, 4, 5, 6, 6, 9), t[3].toList())
        assertEquals(listOf(0, 1, 1, 4, 5, 7, 8, 9), t[4].toList())
        assertEquals(9, Knapsack.solve(items, 7).best.totalValue)  // b + c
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
    fun generador_laSalidaEstaALaMaximaDistanciaReal() {
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            // Dijkstra propio desde el jugador vs. la referencia simple
            val ref = distanciasReferencia(d.terrain, d.playerPos)
            val maxSuelo = (0 until d.rows).flatMap { r -> (0 until d.cols).map { c -> Cell(r, c) } }
                .filter { d.terrain[it.row][it.col] == DungeonGenerator.FLOOR }
                .maxOf { ref[it.row][it.col] }
            assertEquals("semilla $seed", maxSuelo, ref[d.exitPos.row][d.exitPos.col])
            assertEquals(maxSuelo, Dijkstra.pathCost(d.terrain, d.getPathToExit()))
        }
    }

    @Test
    fun balance_elEnemigoEmpiezaLejosYElJuegoEsGanable() {
        // Simulación: en cada semilla el jugador sigue su ruta más barata (la que muestra
        // "Ver ruta") y el enemigo lo persigue con Dijkstra. Debe ganar siempre.
        val semillas = 1L..500L
        var ganadas = 0
        var sinDormir = 0
        var dormirTotal = 0
        for (seed in semillas) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val dSalida = d.fromPlayer.distTo(d.exitPos)
            assertTrue("semilla $seed: enemigo cerca", d.fromPlayer.distTo(d.enemyPos) >= dSalida * 2 / 5)
            // en el punto más ajustado de la ruta el jugador tiene SAFETY_MARGIN turnos de ventaja
            assertTrue("semilla $seed", d.enemySlack + d.enemySleep >= DungeonGenerator.SAFETY_MARGIN)
            assertTrue("semilla $seed: enemigo sobre la ruta", d.enemyPos !in d.playerRoute)
            if (d.enemySleep == 0) sinDormir++
            dormirTotal += d.enemySleep

            val ruta = d.playerRoute
            var resultado = DungeonGenerator.MoveResult.MOVED
            for ((a, b) in ruta.zipWithNext()) {
                resultado = d.playTurn(b.row - a.row, b.col - a.col).result
                if (resultado != DungeonGenerator.MoveResult.MOVED) break
            }
            assertEquals("semilla $seed", DungeonGenerator.MoveResult.WON, resultado)
            ganadas++
        }
        println("Balance: ganadas $ganadas/${semillas.count()}; el enemigo no duerme en $sinDormir mapas; " +
            "duerme en promedio ${dormirTotal / semillas.count()} turnos")
    }

    @Test
    fun balance_sinMoverseElEnemigoTeAtrapa() {
        // El enemigo no es decorativo: si el jugador se queda quieto, lo atrapa
        for (seed in 1L..100L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            var turnos = 0
            while (!d.moveEnemy() && turnos < 1000) turnos++
            assertTrue("semilla $seed", turnos < 1000)
        }
    }

    @Test
    fun tesoros_cuatroOCincoSobreLaRutaOptimaYMasDeLosQueCaben() {
        val semillas = 1L..200L
        var conCuatroOCinco = 0
        var noCabenTodos = 0
        for (seed in semillas) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val celdas = d.treasures.map { it.cell }
            assertEquals(celdas.size, celdas.toSet().size)
            assertTrue(celdas.none { it == d.exitPos || it == d.enemyPos || it == d.playerPos || d.isWall(it) })
            assertEquals("nombres repetidos", d.treasures.size, d.treasures.map { it.item.name }.toSet().size)
            // reproducible: misma semilla, mismos tesoros
            val otra = DungeonGenerator(cols = 35, rows = 22, seed = seed).apply { generate() }
            assertEquals(d.treasures, otra.treasures)
            // tesoros sobre la ruta óptima o a 1–2 celdas de ella
            val cerca = d.treasures.filter { t ->
                d.playerRoute.any { Math.abs(it.row - t.cell.row) + Math.abs(it.col - t.cell.col) <= 2 }
            }
            if (cerca.size in 4..5) conCuatroOCinco++
            if (cerca.sumOf { it.item.weight } > d.capacity) noCabenTodos++
        }
        println("Tesoros: 4–5 junto a la ruta en $conCuatroOCinco/200; no caben todos en $noCabenTodos/200")
        assertTrue("4–5 tesoros en la ruta en $conCuatroOCinco/200", conCuatroOCinco >= 180)
        assertTrue("caben todos los de la ruta en ${200 - noCabenTodos}/200", noCabenTodos >= 180)
    }

    @Test
    fun tesoros_seRecogenAlPisarlos() {
        // Caso a mano: pisar el tesoro lo pasa a la mochila
        val d = DungeonGenerator(cols = 35, rows = 22, seed = 4)
        d.generate()
        val t = d.treasures.first()
        val vecino = Dijkstra.findPath(d.terrain, d.playerPos, t.cell).let { it[it.size - 2] }
        d.loadForTest(d.terrain, vecino, d.enemyPos, d.exitPos)
        val res = d.playTurn(t.cell.row - vecino.row, t.cell.col - vecino.col)
        assertEquals(listOf(t.item), res.pickedUp)  // cabe (W >= el más pesado): se recoge solo
        assertEquals(listOf(t.item), d.backpack)
        assertTrue(t !in d.treasures)
        assertTrue(t.item in d.seen)
    }

    @Test
    fun tesoros_soltarDejaElTesoroEnElSueloYRespetaW() {
        // Pasillo: E | pared | J . A B C . . . salida. El enemigo está encerrado (no se mueve).
        val map = arrayOf(intArrayOf(1, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1))
        val d = DungeonGenerator(cols = 12, rows = 1, seed = 1)
        d.loadForTest(map, player = Cell(0, 3), enemy = Cell(0, 0), exit = Cell(0, 11))
        val a = KnapsackItem("A", 4, 10); val b = KnapsackItem("B", 5, 12); val c = KnapsackItem("C", 6, 20)
        d.loadTreasuresForTest(listOf(Treasure(a, Cell(0, 4)), Treasure(b, Cell(0, 5)), Treasure(c, Cell(0, 6))), w = 10)

        assertEquals(listOf(a), d.playTurn(0, 1).pickedUp)
        assertEquals(listOf(b), d.playTurn(0, 1).pickedUp)   // 4 + 5 = 9 <= 10
        val t = d.playTurn(0, 1)                               // C (6) ya no cabe: hay que decidir
        assertTrue(t.mustDecide)
        assertEquals(emptyList<KnapsackItem>(), t.pickedUp)
        assertEquals(listOf(Treasure(c, Cell(0, 6))), d.pending)
        assertEquals(listOf(a, b), d.backpack)                // mientras decide no cambia nada

        assertTrue("no se puede pasar W", !d.rearrange(listOf(a, b, c)))
        assertEquals(listOf(a, b), d.backpack)
        assertTrue(d.rearrange(listOf(a, c)))                  // suelta B para llevar C
        assertEquals(listOf(a, c), d.backpack)
        assertTrue(d.backpackWeight() <= d.capacity)
        assertEquals(listOf(Treasure(b, Cell(0, 6))), d.treasures)  // B quedó en el suelo de esa celda
        assertTrue(d.pending.isEmpty())

        // Se aleja y vuelve: B sigue ahí y se puede recoger soltando otra cosa
        d.playTurn(0, 1)
        assertTrue(d.playTurn(0, -1).mustDecide)
        assertEquals(listOf(b), d.treasuresHere())
        assertTrue(d.rearrange(listOf(b, a)))
        assertEquals(listOf(a, b), d.backpack)
        assertEquals(listOf(Treasure(c, Cell(0, 6))), d.treasures)
        // Dejar el nuevo en el suelo = quedarse con lo que se lleva
        d.playTurn(0, 1); d.playTurn(0, -1)
        assertTrue(d.rearrange(d.backpack))
        assertEquals(listOf(a, b), d.backpack)
        assertEquals(setOf(a, b, c), d.seen.toSet())
    }

    @Test
    fun mochila_dpEnRetrospectivaIgualAFuerzaBruta() {
        // Un jugador simulado sigue su ruta; cuando algo no cabe, elige al azar qué llevar.
        // Al salir, la DP sobre lo que VIO debe dar el óptimo de fuerza bruta.
        val azar = Random(3)
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            var res = DungeonGenerator.MoveResult.MOVED
            for ((p, q) in d.playerRoute.zipWithNext()) {
                val turno = d.playTurn(q.row - p.row, q.col - p.col)
                res = turno.result
                if (res != DungeonGenerator.MoveResult.MOVED) break
                if (turno.mustDecide) {
                    val keep = ArrayList<KnapsackItem>()
                    for (it in (d.backpack + d.treasuresHere()).shuffled(azar))
                        if (keep.sumOf { k -> k.weight } + it.weight <= d.capacity) keep.add(it)
                    assertTrue(d.rearrange(keep))
                }
                assertTrue("semilla $seed: pasó W", d.backpackWeight() <= d.capacity)
            }
            assertEquals("semilla $seed", DungeonGenerator.MoveResult.WON, res)

            val items = d.seen
            val w = d.capacity
            assertTrue("semilla $seed: lleva algo que no vio", items.containsAll(d.backpack))
            var mejor = 0
            for (mask in 0 until (1 shl items.size)) {
                var peso = 0; var valor = 0
                for (i in items.indices) if (mask shr i and 1 == 1) { peso += items[i].weight; valor += items[i].value }
                if (peso <= w) mejor = maxOf(mejor, valor)
            }
            val dp = Knapsack.solve(items, w)
            assertEquals("semilla $seed", mejor, dp.best.totalValue)
            assertTrue(dp.best.totalWeight <= w)
            assertTrue(d.backpack.sumOf { it.value } <= mejor)
            assertTrue(Knapsack.greedy(items, w).totalValue <= mejor)
        }
    }

    @Test
    fun modoAlgoritmo_laTrazaRepiteLoQueHizoElGenerador() {
        for (seed in 1L..50L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val pasos = AlgorithmTrace.build(d)
            assertEquals(d.bsp.cuts.size, pasos.count { it is AlgoStep.Cut })
            assertEquals(d.rooms.size, pasos.count { it is AlgoStep.PlaceRoom })
            val aceptadas = pasos.filterIsInstance<AlgoStep.KruskalEdge>().filter { it.accepted }.map { it.edge }
            assertEquals(d.kruskal.mst, aceptadas)
            // al final de Kruskal hay una sola componente
            val ultima = pasos.filterIsInstance<AlgoStep.KruskalEdge>().last().roots
            assertTrue(ultima.all { it == ultima[0] })
            assertEquals(d.kruskal.extras, pasos.filterIsInstance<AlgoStep.ExtraEdge>().map { it.edge })
            val final = pasos.last() as AlgoStep.FinalPath
            assertEquals(d.fromPlayer.distTo(d.exitPos), final.cost)
        }
    }

    @Test
    fun generador_elEnemigoNoBorraLaSalida() {
        // El jugador se queda quieto y el enemigo avanza hasta atraparlo; la salida no cambia
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val salida = d.exitPos
            var turnos = 0
            while (!d.moveEnemy() && turnos++ < 500) {
                assertEquals("semilla $seed: la salida se movió", salida, d.exitPos)
                assertTrue(!d.isWall(d.exitPos))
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

    @Test
    fun mochila_capacidadFijaParaUnosTresTesoros() {
        // W = 3 · peso mediano (y nunca menor que el tesoro más pesado)
        val items = listOf(KnapsackItem("a", 2, 5), KnapsackItem("b", 4, 9), KnapsackItem("c", 5, 12),
            KnapsackItem("d", 3, 7), KnapsackItem("e", 7, 16))
        assertEquals(12, Knapsack.capacityFor(items))  // pesos 2 3 4 5 7 → mediana 4
        assertEquals(7, Knapsack.capacityFor(listOf(KnapsackItem("x", 2, 1), KnapsackItem("y", 2, 1), KnapsackItem("z", 7, 1))))
        assertEquals(0, Knapsack.capacityFor(emptyList()))

        var tesorosQueCaben = 0.0
        for (seed in 1L..200L) {
            val d = DungeonGenerator(cols = 35, rows = 22, seed = seed)
            d.generate()
            val pesos = d.treasures.map { it.item.weight }.sorted()
            assertEquals("semilla $seed", Knapsack.capacityFor(d.treasures.map { it.item }), d.capacity)
            assertTrue("semilla $seed: algún tesoro no cabe solo", pesos.last() <= d.capacity)
            assertTrue("semilla $seed: no caben los 3 más livianos", pesos.take(3).sum() <= d.capacity)
            tesorosQueCaben += d.capacity.toDouble() / pesos.average()
        }
        // en promedio W equivale a unos 3 tesoros de peso típico
        val promedio = tesorosQueCaben / 200
        assertTrue("W ≈ $promedio tesoros", promedio in 2.5..3.6)
    }
}
