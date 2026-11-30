package com.example.dungeonalgorithm

import kotlin.random.Random

/**
 * Motor principal de generación de mazmorras.
 * Coordina los algoritmos en orden:
 *   1. BSP        → parte el mapa (divide y vencerás) y pone una habitación por zona
 *   2. KRUSKAL    → conecta habitaciones con pasillos (ordena las aristas con Merge Sort)
 *                   y agrega unas aristas extra para formar ciclos
 *   3. Reparte manchas de lodo y agua (terreno con costo)
 *   4. Coloca jugador, salida y enemigos
 *   5. DIJKSTRA   → lo usa el enemigo cada turno (ruta de menor costo)
 *
 * El mapa (terrain) guarda SOLO el terreno, y cada número es el costo de entrar a la
 * celda: 0 = pared, 1 = suelo, 3 = lodo, 5 = agua. El jugador, el enemigo y la
 * salida se guardan aparte como posiciones.
 *
 * REGLA DE TIEMPO (igual para el jugador y el enemigo):
 *   entrar a una celda de costo k gasta k turnos.
 *   - El enemigo que entra al lodo queda atascado 2 turnos más (agua: 4 más).
 *   - El jugador que entra al lodo le regala 3 movimientos al enemigo (agua: 5).
 *   Así el costo de Dijkstra es exactamente el TIEMPO que tarda cada uno, y el
 *   jugador puede usar el terreno: si el monstruo tiene que cruzar agua para
 *   alcanzarte, pierde turnos que tú puedes aprovechar.
 */
class DungeonGenerator(
    val cols: Int = 40,
    val rows: Int = 25,
    val seed: Long = System.currentTimeMillis()
) {
    // Valores del terreno = costo de entrar a la celda
    companion object {
        const val WALL = 0
        const val FLOOR = 1
        const val MUD = 3
        const val WATER = 5
    }

    var terrain = Array(rows) { IntArray(cols) { WALL } }
        private set
    var rooms = listOf<Room>()
        private set
    /** Todos los pasillos tallados: los del MST + los extra */
    var corridors = listOf<Corridor>()
        private set
    /** Resultado de Kruskal (MST y extras por separado, para explicarlo y dibujarlo) */
    var kruskal = KruskalResult(emptyList(), emptyList(), emptyList())
        private set
    /** Resultado del BSP (zonas y cortes), se guarda para poder dibujarlo */
    var bsp = BspResult(emptyList(), emptyList(), emptyList())
        private set
    var playerPos = Cell(0, 0)
        private set
    var exitPos = Cell(0, 0)
        private set
    var enemyPos = Cell(0, 0)
        private set
    var currentPath = listOf<Cell>()   // Camino actual del Dijkstra (para visualización)
        private set
    /** Dijkstra desde la posición inicial del jugador (distancia real a cada celda) */
    lateinit var fromPlayer: Dijkstra.Result
        private set
    /** Turnos que el enemigo todavía tiene que esperar (atascado en lodo o agua) */
    var enemyStuck = 0
        private set

    private val rng = Random(seed)

    /** Genera el mapa completo */
    fun generate() {
        // Resetear el mapa: todo pared
        terrain = Array(rows) { IntArray(cols) { WALL } }

        // 1. BSP: partir el mapa recursivamente y poner una habitación en cada hoja.
        //    Las hojas no se solapan, así que las habitaciones tampoco (sin reintentos).
        bsp = BSP.generate(cols, rows, rng)
        rooms = bsp.rooms

        // 2. Tallar las habitaciones en el mapa
        for (room in rooms) carveRoom(room)

        // 3. KRUSKAL: conectar habitaciones con pasillos mínimos (MST)
        //    + unas pocas aristas extra para que haya ciclos (rutas alternativas)
        kruskal = Kruskal.build(rooms)
        corridors = kruskal.all
        for (corridor in corridors) carveCorridor(corridor)

        // 4. Terreno con costo: manchas de lodo y agua (nunca bloquean: solo cuestan más)
        placeTerrain()

        // 5. Colocar al jugador en una habitación "callejón" (la de menos pasillos)
        val startRoom = chooseStartRoom()
        playerPos = Cell(startRoom.centerY(), startRoom.centerX())
        terrain[playerPos.row][playerPos.col] = FLOOR

        // 6. Colocar la salida en la celda MÁS LEJANA al jugador según el CAMINO REAL:
        //    DIJKSTRA desde el jugador da el costo (en turnos) a cada celda.
        //    Antes se medía en línea recta y una sala "lejana" podía estar al otro
        //    lado de una pared, a pocos pasos de verdad.
        fromPlayer = Dijkstra.run(terrain, playerPos)
        exitPos = farthestFloorCell(fromPlayer)
        val farthestRoom = rooms.firstOrNull { it.contains(exitPos) } ?: rooms.last()

        // 7. Colocar enemigo en una habitación intermedia, distinta a la del jugador y la salida
        val intermedias = rooms.filter { it != startRoom && it != farthestRoom }
        val enemyRoom = intermedias.getOrNull(intermedias.size / 2)
        enemyPos = if (enemyRoom != null) {
            Cell(enemyRoom.centerY(), enemyRoom.centerX())
        } else {
            // Solo hay 1 o 2 habitaciones: el enemigo va a una esquina de la sala de salida
            Cell(farthestRoom.y, farthestRoom.x)
        }
        enemyStuck = 0
    }

    /**
     * Celda de SUELO con mayor distancia de Dijkstra desde el jugador
     * (se pide suelo para que la salida no quede dentro del agua).
     */
    private fun farthestFloorCell(res: Dijkstra.Result): Cell {
        var best = playerPos
        for (r in 0 until rows) for (c in 0 until cols) {
            if (terrain[r][c] != FLOOR || res.dist[r][c] == Dijkstra.INF) continue
            if (res.dist[r][c] > res.distTo(best)) best = Cell(r, c)
        }
        return best
    }

    /**
     * Manchas de terreno: elige celdas de suelo al azar (con la semilla) y pinta a su
     * alrededor un rombo de radio 1 o 2 con lodo o agua. Solo cambia celdas que ya eran
     * suelo, así que nunca se tapa un camino: el mapa sigue conectado, solo cuesta más.
     */
    private fun placeTerrain() {
        val floorCells = ArrayList<Cell>()
        for (r in 0 until rows) for (c in 0 until cols) if (terrain[r][c] == FLOOR) floorCells.add(Cell(r, c))
        if (floorCells.isEmpty()) return

        val numPatches = rooms.size + 2
        repeat(numPatches) {
            val center = floorCells[rng.nextInt(floorCells.size)]
            val type = if (rng.nextInt(100) < 35) WATER else MUD
            val radius = rng.nextInt(1, 3)
            for (dr in -radius..radius) for (dc in -radius..radius) {
                val dist = Math.abs(dr) + Math.abs(dc)
                if (dist > radius) continue
                if (dist == radius && rng.nextInt(100) < 30) continue  // borde irregular
                val r = center.row + dr; val c = center.col + dc
                if (r in 0 until rows && c in 0 until cols && terrain[r][c] == FLOOR) terrain[r][c] = type
            }
        }
    }

    /**
     * Habitación inicial: la que tiene MENOS pasillos (un extremo del mapa, como la
     * entrada de una mazmorra), así la salida queda en el fondo. Si hay empate,
     * se elige una al azar con la semilla. Antes era "la más grande" según un Merge Sort
     * por área, que no tenía otro uso.
     */
    private fun chooseStartRoom(): Room {
        val degree = IntArray(rooms.size)
        for (c in corridors) { degree[c.roomA.id]++; degree[c.roomB.id]++ }
        val minDegree = degree.minOrNull() ?: 0
        val candidates = rooms.filter { degree[it.id] == minDegree }
        return candidates[rng.nextInt(candidates.size)]
    }

    /** Dibuja una habitación (pone FLOORs) en el mapa */
    private fun carveRoom(room: Room) {
        for (r in room.y until room.y + room.height)
            for (c in room.x until room.x + room.width)
                if (r in 0 until rows && c in 0 until cols)
                    terrain[r][c] = FLOOR
    }

    /** Dibuja un pasillo en L entre los centros de dos habitaciones */
    private fun carveCorridor(corridor: Corridor) {
        val r1 = corridor.roomA.centerY()
        val c1 = corridor.roomA.centerX()
        val r2 = corridor.roomB.centerY()
        val c2 = corridor.roomB.centerX()

        // Pasillo horizontal primero, luego vertical
        val minC = minOf(c1, c2); val maxC = maxOf(c1, c2)
        for (c in minC..maxC)
            if (r1 in 0 until rows && c in 0 until cols) terrain[r1][c] = FLOOR

        val minR = minOf(r1, r2); val maxR = maxOf(r1, r2)
        for (r in minR..maxR)
            if (r in 0 until rows && c2 in 0 until cols) terrain[r][c2] = FLOOR
    }

    fun isWall(cell: Cell) = terrain[cell.row][cell.col] == WALL

    // ================================================================
    // MECÁNICAS DE JUEGO (usan Dijkstra)
    // ================================================================

    /** Resultado de intentar mover al jugador una celda. */
    enum class MoveResult { BLOCKED, MOVED, WON, CAUGHT }

    /** Resultado de un turno completo: qué pasó y cuántos turnos costó el paso del jugador. */
    data class TurnResult(val result: MoveResult, val turnsSpent: Int = 0)

    /**
     * Un turno completo: el jugador intenta moverse y, si entró a una celda de costo k,
     * el enemigo actúa k veces (el jugador "gastó" k turnos cruzando ese terreno).
     */
    fun playTurn(dRow: Int, dCol: Int): TurnResult {
        val moved = movePlayer(dRow, dCol)
        if (moved != MoveResult.MOVED) return TurnResult(moved, if (moved == MoveResult.WON) 1 else 0)

        val turns = terrain[playerPos.row][playerPos.col]
        repeat(turns) {
            if (moveEnemy()) return TurnResult(MoveResult.CAUGHT, turns)
        }
        return TurnResult(MoveResult.MOVED, turns)
    }

    /** Mueve al jugador si la celda destino es transitable. */
    fun movePlayer(dRow: Int, dCol: Int): MoveResult {
        val target = Cell(playerPos.row + dRow, playerPos.col + dCol)
        if (target.row !in 0 until rows || target.col !in 0 until cols) return MoveResult.BLOCKED
        if (isWall(target)) return MoveResult.BLOCKED

        // Caminar hacia el monstruo también es perder
        if (target == enemyPos) return MoveResult.CAUGHT

        playerPos = target
        return if (playerPos == exitPos) MoveResult.WON else MoveResult.MOVED
    }

    /**
     * UN turno del enemigo. Si está atascado (lodo/agua) solo descuenta un turno.
     * Si no, sigue la ruta de MENOR COSTO de DIJKSTRA hacia el jugador y avanza una celda;
     * si esa celda es lodo o agua queda atascado (costo - 1) turnos.
     * Devuelve true si el enemigo alcanzó al jugador (game over).
     */
    fun moveEnemy(): Boolean {
        if (enemyStuck > 0) {
            enemyStuck--
            return false
        }
        // DIJKSTRA (una sola vez por turno): el camino completo sirve para visualizarlo
        // y su segunda celda es el siguiente paso del enemigo
        currentPath = Dijkstra.findPath(terrain, enemyPos, playerPos)
        val next = currentPath.getOrNull(1) ?: return false
        enemyPos = next
        if (enemyPos == playerPos) return true  // ¡El enemigo atrapó al jugador! GAME OVER
        enemyStuck = terrain[next.row][next.col] - 1
        return false
    }

    /** Solo para pruebas: carga un mapa hecho a mano. */
    internal fun loadForTest(map: Array<IntArray>, player: Cell, enemy: Cell, exit: Cell) {
        terrain = Array(rows) { r -> map[r].copyOf() }
        playerPos = player; enemyPos = enemy; exitPos = exit; enemyStuck = 0
    }

    /**
     * Calcula y devuelve el camino de menor costo (menos turnos) del jugador a la salida.
     */
    fun getPathToExit(): List<Cell> = Dijkstra.findPath(terrain, playerPos, exitPos)
}
