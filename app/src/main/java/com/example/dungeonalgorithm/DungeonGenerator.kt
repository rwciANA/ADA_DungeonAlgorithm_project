package com.example.dungeonalgorithm

import kotlin.random.Random

/**
 * Motor principal de generación de mazmorras.
 * Coordina los algoritmos en orden:
 *   1. BSP        → parte el mapa (divide y vencerás) y pone una habitación por zona
 *   2. KRUSKAL    → conecta habitaciones con pasillos (ordena las aristas con Merge Sort)
 *                   y agrega unas aristas extra para formar ciclos
 *   3. Coloca jugador, salida y enemigos
 *   4. DIJKSTRA   → lo usa el enemigo cada turno
 */
class DungeonGenerator(
    val cols: Int = 40,
    val rows: Int = 25,
    val seed: Long = System.currentTimeMillis()
) {
    // Valores del grid
    companion object {
        const val WALL = 1
        const val FLOOR = 0
        const val PLAYER = 2
        const val EXIT = 3
        const val ENEMY = 4
        const val PATH = 5   // Para visualizar camino de Dijkstra
    }

    var grid = Array(rows) { IntArray(cols) { WALL } }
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

    private val rng = Random(seed)

    /** Genera el mapa completo */
    fun generate() {
        // Resetear grid
        grid = Array(rows) { IntArray(cols) { WALL } }

        // 1. BSP: partir el mapa recursivamente y poner una habitación en cada hoja.
        //    Las hojas no se solapan, así que las habitaciones tampoco (sin reintentos).
        bsp = BSP.generate(cols, rows, rng)

        rooms = bsp.rooms

        // 2. Tallar las habitaciones en el grid
        for (room in rooms) carveRoom(room)

        // 3. KRUSKAL: conectar habitaciones con pasillos mínimos (MST)
        //    + unas pocas aristas extra para que haya ciclos (rutas alternativas)
        kruskal = Kruskal.build(rooms)
        corridors = kruskal.all
        for (corridor in corridors) carveCorridor(corridor)

        // 4. Colocar al jugador en una habitación "callejón" (la de menos pasillos)
        val startRoom = chooseStartRoom()
        playerPos = Cell(startRoom.centerY(), startRoom.centerX())
        grid[playerPos.row][playerPos.col] = PLAYER

        // 5. Colocar salida en la habitación más lejana al jugador
        val farthestRoom = rooms.maxByOrNull { r ->
            val dr = (r.centerY() - playerPos.row)
            val dc = (r.centerX() - playerPos.col)
            dr * dr + dc * dc
        } ?: rooms.last()
        exitPos = Cell(farthestRoom.centerY(), farthestRoom.centerX())
        grid[exitPos.row][exitPos.col] = EXIT

        // 6. Colocar enemigo en una habitación intermedia, distinta a la del jugador y la salida
        //    (con pocas habitaciones rooms[size/2] podía ser la de la salida y la tapaba)
        val intermedias = rooms.filter { it != startRoom && it != farthestRoom }
        val enemyRoom = intermedias.getOrNull(intermedias.size / 2)
        enemyPos = if (enemyRoom != null) {
            Cell(enemyRoom.centerY(), enemyRoom.centerX())
        } else {
            // Solo hay 1 o 2 habitaciones: el enemigo va a una esquina de la sala de salida
            Cell(farthestRoom.y, farthestRoom.x)
        }
        grid[enemyPos.row][enemyPos.col] = ENEMY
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

    /** Dibuja una habitación (pone FLOORs) en el grid */
    private fun carveRoom(room: Room) {
        for (r in room.y until room.y + room.height)
            for (c in room.x until room.x + room.width)
                if (r in 0 until rows && c in 0 until cols)
                    grid[r][c] = FLOOR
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
            if (r1 in 0 until rows && c in 0 until cols) grid[r1][c] = FLOOR

        val minR = minOf(r1, r2); val maxR = maxOf(r1, r2)
        for (r in minR..maxR)
            if (r in 0 until rows && c2 in 0 until cols) grid[r][c2] = FLOOR
    }

    // ================================================================
    // MECÁNICAS DE JUEGO (usan Dijkstra)
    // ================================================================

    /** Resultado de intentar mover al jugador una celda. */
    enum class MoveResult { BLOCKED, MOVED, WON, CAUGHT }

    /** Mueve al jugador si la celda destino es transitable. */
    fun movePlayer(dRow: Int, dCol: Int): MoveResult {
        val nr = playerPos.row + dRow
        val nc = playerPos.col + dCol
        if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) return MoveResult.BLOCKED
        if (grid[nr][nc] == WALL) return MoveResult.BLOCKED

        // Caminar hacia el monstruo también es perder (antes se podía atravesar)
        if (Cell(nr, nc) == enemyPos) return MoveResult.CAUGHT

        val won = grid[nr][nc] == EXIT

        // Limpiar posición anterior
        grid[playerPos.row][playerPos.col] = FLOOR
        playerPos = Cell(nr, nc)
        grid[playerPos.row][playerPos.col] = PLAYER

        return if (won) MoveResult.WON else MoveResult.MOVED
    }

    /**
     * Mueve al enemigo UN PASO hacia el jugador usando DIJKSTRA.
     * Devuelve true si el enemigo alcanzó al jugador (game over).
     */
    fun moveEnemy(): Boolean {
        // Preparar grid sin jugador/enemigo para que Dijkstra funcione
        val pathGrid = Array(rows) { r -> IntArray(cols) { c ->
            when (grid[r][c]) {
                WALL -> 1
                else -> 0
            }
        }}

        // DIJKSTRA (una sola vez por turno): el camino completo sirve para visualizarlo
        // y su segunda celda es el siguiente paso del enemigo
        currentPath = Dijkstra.findPath(pathGrid, enemyPos, playerPos)
        val next = currentPath.getOrNull(1) ?: return false

        // Mover el enemigo (si estaba parado sobre la salida, la salida se restaura)
        grid[enemyPos.row][enemyPos.col] = if (enemyPos == exitPos) EXIT else FLOOR
        enemyPos = next

        return if (enemyPos == playerPos) {
            true  // ¡El enemigo atrapó al jugador! GAME OVER
        } else {
            grid[enemyPos.row][enemyPos.col] = ENEMY
            false
        }
    }

    /**
     * Calcula y devuelve el camino óptimo del jugador a la salida (modo ayuda).
     */
    fun getPathToExit(): List<Cell> {
        val pathGrid = Array(rows) { r -> IntArray(cols) { c ->
            if (grid[r][c] == WALL) 1 else 0
        }}
        return Dijkstra.findPath(pathGrid, playerPos, exitPos)
    }
}
