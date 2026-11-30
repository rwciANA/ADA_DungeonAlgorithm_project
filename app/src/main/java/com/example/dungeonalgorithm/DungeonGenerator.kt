package com.example.dungeonalgorithm

import kotlin.random.Random

/**
 * Motor principal de generación de mazmorras.
 * Coordina los algoritmos en orden:
 *   1. BSP        → parte el mapa (divide y vencerás) y pone una habitación por zona
 *   2. KRUSKAL    → conecta habitaciones con pasillos (ordena las aristas con Merge Sort)
 *                   y agrega unas aristas extra para formar ciclos
 *   3. Reparte manchas de lodo y agua (terreno con costo)
 *   4. Coloca jugador, salida, enemigo y tesoros (para la MOCHILA 0/1)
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
/** Un tesoro en el mapa: un ítem de la mochila en una celda. */
data class Treasure(val item: KnapsackItem, val cell: Cell)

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

        /** Turnos de ventaja mínimos que se le exigen al jugador al ubicar al enemigo */
        const val SAFETY_MARGIN = 4

        /** A cuántos pasos (o menos) tiene que pasar el jugador de un tesoro para "verlo" */
        const val SEEN_RADIUS = 2

        /** Cuántos tesoros van sobre la ruta óptima del jugador (al azar entre los dos) */
        const val ROUTE_TREASURES_MIN = 4
        const val ROUTE_TREASURES_MAX = 5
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
    /** Ruta de menor costo del jugador a la salida al empezar (la que garantiza la victoria) */
    var playerRoute = listOf<Cell>()
        private set
    /**
     * Holgura del enemigo: cuántos turnos de ventaja tiene el jugador en el punto más
     * peligroso de [playerRoute]. Si es >= 0 el enemigo no puede alcanzarlo en esa ruta.
     */
    var enemySlack = 0
        private set
    /** Tesoros en el suelo: los del mapa y los que el jugador soltó (puede haber varios por celda) */
    var treasures = listOf<Treasure>()
        private set
    /** Lo que el jugador lleva en la mochila. Siempre pesa <= [capacity]. */
    var backpack = listOf<KnapsackItem>()
        private set
    /**
     * Tesoros que el jugador VIO o TOCÓ, en el orden en que los encontró. El mapa se ve
     * completo, así que "ver" un tesoro significa pasar a SEEN_RADIUS pasos o menos de él
     * (lo que se podía agarrar con un desvío corto). Sobre esta lista la DP calcula el
     * óptimo en retrospectiva al salir.
     */
    var seen = listOf<KnapsackItem>()
        private set
    /**
     * Tesoros de la celda actual que NO cupieron al pisarla: mientras no esté vacía, la
     * pantalla muestra el diálogo "llevar o soltar" y el turno no avanza.
     */
    var pending = listOf<Treasure>()
        private set
    /** Capacidad W de la mochila: fija desde el inicio (3 · peso mediano, ver Knapsack.capacityFor) */
    var capacity = 0
        private set
    /** Turnos que el enemigo duerme al empezar */
    var enemySleep = 0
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

        // 7. Colocar al enemigo LEJOS del jugador pero sin que pueda cerrarle el paso
        //    en su ruta más barata a la salida (así el juego siempre es ganable)
        playerRoute = fromPlayer.pathTo(exitPos)
        placeEnemy(startRoom)
        enemyStuck = 0

        // 8. Tesoros para la MOCHILA 0/1: 4–5 sobre la ruta óptima y uno en cada sala lejos de
        //    ella. Se ponen después del enemigo y los de la ruta no obligan a desviarse, así
        //    que no cambian el balance; ir por los otros es decisión (y riesgo) del jugador.
        placeTreasures(startRoom)
    }

    /** Nombres de los tesoros (se barajan con la semilla; no se repiten en un mapa) */
    private val TREASURE_NAMES = listOf(
        "Corona", "Cáliz", "Espada", "Gema", "Pergamino", "Amuleto", "Escudo", "Anillo",
        "Cofre", "Grimorio", "Collar", "Daga", "Tiara", "Reliquia", "Orbe", "Báculo",
        "Brazalete", "Llave", "Medallón", "Estatuilla"
    )

    /**
     * TESOROS para la MOCHILA 0/1.
     *
     * 1. En la RUTA ÓPTIMA del jugador a la salida van 4 o 5 tesoros, repartidos a lo largo
     *    de ella: la ruta (sin las 2 primeras celdas ni la salida) se parte en k tramos
     *    iguales y en cada tramo se elige una celda al azar. Así, jugando de forma natural,
     *    el jugador se cruza con más tesoros de los que caben en W y tiene que decidir.
     *    Como están SOBRE la ruta, recogerlos no cuesta turnos extra: el balance del
     *    enemigo (calculado sobre esa misma ruta) no cambia.
     * 2. Cada sala que la ruta no toca (menos la inicial) tiene un tesoro, como antes, en una
     *    celda a más de 2 pasos de la ruta: ir por él es un desvío (y un riesgo) a propósito.
     *
     * Peso 2–7 y valor = 2·peso + (0..8). Los livianos suelen rendir más por kilo y los
     *    pesados valen más en total: así el más valioso no es siempre el obvio y el voraz
     *    por valor/peso a veces falla.
     * W se calcula al final con todos los pesos del mapa (Knapsack.capacityFor).
     * Todo con la semilla rng: misma semilla, mismos tesoros.
     */
    private fun placeTreasures(startRoom: Room) {
        val names = TREASURE_NAMES.shuffled(rng)
        val placed = ArrayList<Treasure>()
        fun newItem(): KnapsackItem {
            val k = placed.size
            val name = names[k % names.size] + if (k >= names.size) " ${k / names.size + 1}" else ""
            val weight = rng.nextInt(2, 8)
            return KnapsackItem(name, weight, 2 * weight + rng.nextInt(0, 9))
        }

        // 1. Sobre la ruta óptima
        val usable = playerRoute.drop(2).dropLast(1).filter { it != enemyPos && it != playerPos }
        val k = minOf(ROUTE_TREASURES_MIN + rng.nextInt(ROUTE_TREASURES_MAX - ROUTE_TREASURES_MIN + 1), usable.size)
        for (s in 0 until k) {
            val from = usable.size * s / k
            val to = usable.size * (s + 1) / k
            placed.add(Treasure(newItem(), usable[rng.nextInt(from, to)]))
        }

        // 2. Uno en cada sala lejos de la ruta (a más de 2 celdas de cualquier celda de la ruta)
        val nearRoute = HashSet<Cell>()
        for (c in playerRoute) for (dr in -2..2) for (dc in -2..2)
            if (Math.abs(dr) + Math.abs(dc) <= 2) nearRoute.add(Cell(c.row + dr, c.col + dc))
        for (room in rooms) {
            if (room == startRoom) continue
            val free = ArrayList<Cell>()
            for (r in room.y until room.y + room.height) for (c in room.x until room.x + room.width) {
                val cell = Cell(r, c)
                if (terrain[r][c] != WALL && cell !in nearRoute && cell != exitPos && cell != enemyPos) free.add(cell)
            }
            if (free.isEmpty()) continue  // la ruta pasa por esta sala: ya tiene los de la ruta
            placed.add(Treasure(newItem(), free[rng.nextInt(free.size)]))
        }
        treasures = placed
        backpack = emptyList()
        pending = emptyList()
        seen = emptyList()
        markSeen()  // los que ya están al lado del jugador al empezar
        // W fija desde el inicio: que quepan unos 3 tesoros típicos del mapa
        capacity = Knapsack.capacityFor(placed.map { it.item })
    }

    /**
     * BALANCE: ubica al enemigo y calcula cuántos turnos duerme al empezar.
     *
     * Si el jugador sigue su ruta más barata, está en la celda c hasta el turno dP(c)
     * (costo de Dijkstra desde el jugador). El enemigo, saliendo de e, puede llegar a c
     * como pronto en el turno dE(c) - costo(c) + 1 (+ los turnos que duerma, H).
     * Definimos la HOLGURA de e:
     *        holgura(e) = min sobre c de la ruta ( dE(c) - costo(c) - dP(c) )
     * Si holgura(e) + H >= 0, el enemigo nunca pisa una celda de la ruta antes de que
     * el jugador la deje; como los dos van a la misma velocidad, tampoco lo alcanza
     * por detrás: siguiendo esa ruta el jugador SIEMPRE gana.
     *
     * 1. Candidatos: celdas de suelo de salas distintas a la inicial, fuera de la ruta y a
     *    una distancia real de al menos el 40 % de la de la salida (empieza LEJOS).
     * 2. Se elige el de mayor holgura (empates al azar con la semilla).
     * 3. H = max(0, SAFETY_MARGIN - holgura): el enemigo duerme lo justo para que, en el
     *    punto más ajustado de la ruta, el jugador tenga SAFETY_MARGIN turnos de ventaja.
     *    Esa ventaja es todo lo que puede "gastar" en tesoros o en meterse al lodo.
     *
     * Por qué dormir: la salida es la celda más lejana, así que la ruta cruza casi todo el
     * mapa y en la mayoría de mapas cualquier sala lejana queda "adelante" del jugador.
     * Sin ventaja inicial el juego sería imposible en esos mapas.
     *
     * Costo: un Dijkstra por candidato → O(K · V log V), K = celdas candidatas.
     */
    private fun placeEnemy(startRoom: Room) {
        val minDist = fromPlayer.distTo(exitPos) * 2 / 5
        val onRoute = playerRoute.toHashSet()
        val candidates = ArrayList<Cell>()
        for (room in rooms) {
            if (room == startRoom) continue
            for (r in room.y until room.y + room.height) for (c in room.x until room.x + room.width) {
                val cell = Cell(r, c)
                // fuera de la ruta: si el enemigo duerme SOBRE la ruta, el jugador choca con él
                if (terrain[r][c] == FLOOR && cell !in onRoute && fromPlayer.distTo(cell) >= minDist) candidates.add(cell)
            }
        }
        if (candidates.isEmpty()) {
            // Mapa mínimo sin celdas lejanas fuera de la ruta: cualquier suelo fuera de la ruta
            for (r in 0 until rows) for (c in 0 until cols)
                if (terrain[r][c] == FLOOR && Cell(r, c) !in onRoute) candidates.add(Cell(r, c))
        }
        val slacks = candidates.associateWith { slackFrom(it) }
        val best = slacks.values.max()
        val ties = candidates.filter { slacks.getValue(it) == best }
        enemyPos = ties[rng.nextInt(ties.size)]
        enemySlack = best
        enemySleep = maxOf(0, SAFETY_MARGIN - best)
    }

    /** holgura(e) = min sobre la ruta del jugador de dE(c) - costo(c) - dP(c) (ver placeEnemy). */
    private fun slackFrom(enemy: Cell): Int {
        val fromEnemy = Dijkstra.run(terrain, enemy)
        var slack = Int.MAX_VALUE
        for (c in playerRoute) {
            val dE = fromEnemy.distTo(c)
            if (dE == Dijkstra.INF) continue
            slack = minOf(slack, dE - terrain[c.row][c.col] - fromPlayer.distTo(c))
        }
        return slack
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

    /**
     * Resultado de un turno completo: qué pasó, cuántos turnos costó el paso del jugador,
     * qué tesoros se recogieron solos (cabían) y si hay tesoros que no cupieron ([pending]).
     */
    data class TurnResult(
        val result: MoveResult,
        val turnsSpent: Int = 0,
        val pickedUp: List<KnapsackItem> = emptyList(),
        val mustDecide: Boolean = false
    )

    /**
     * Un turno completo: el jugador intenta moverse y, si entró a una celda de costo k,
     * el enemigo actúa k veces (el jugador "gastó" k turnos cruzando ese terreno).
     */
    fun playTurn(dRow: Int, dCol: Int): TurnResult {
        pending = emptyList()  // si había un diálogo sin responder, lo que no cupo queda en el suelo
        val moved = movePlayer(dRow, dCol)
        if (moved != MoveResult.MOVED) return TurnResult(moved, if (moved == MoveResult.WON) 1 else 0)
        val picked = pickUpTreasures()

        // El paso cuesta lo mismo con o sin tesoro: el diálogo de llevar o soltar se abre
        // DESPUÉS y no gasta turnos (el monstruo no se mueve mientras el jugador decide).
        val turns = terrain[playerPos.row][playerPos.col]
        repeat(turns) {
            if (moveEnemy()) {
                pending = emptyList()
                return TurnResult(MoveResult.CAUGHT, turns, picked)
            }
        }
        return TurnResult(MoveResult.MOVED, turns, picked, pending.isNotEmpty())
    }

    /** Peso que lleva el jugador ahora. */
    fun backpackWeight() = backpack.sumOf { it.weight }

    /**
     * Al pisar una celda con tesoros: si TODOS caben en lo que queda de W se recogen solos
     * (no hay nada que decidir); si no, quedan en [pending] para el diálogo.
     */
    private fun pickUpTreasures(): List<KnapsackItem> {
        val here = treasures.filter { it.cell == playerPos }
        if (here.isEmpty()) return emptyList()
        if (backpackWeight() + here.sumOf { it.item.weight } <= capacity) {
            treasures = treasures - here.toSet()
            backpack = backpack + here.map { it.item }
            return here.map { it.item }
        }
        pending = here
        return emptyList()
    }

    /**
     * LLEVAR O SOLTAR: el jugador eligió [keep] entre lo que lleva y los tesoros de la celda
     * donde está. Lo elegido queda en la mochila y TODO lo demás queda en el suelo de esta
     * celda (se puede volver a recoger después). Si [keep] pesa más que W no cambia nada y
     * devuelve false.
     */
    fun rearrange(keep: List<KnapsackItem>): Boolean {
        val here = treasures.filter { it.cell == playerPos }
        val pool = backpack + here.map { it.item }
        require(keep.all { it in pool }) { "solo se puede llevar lo que se tiene o lo que hay aquí" }
        if (keep.sumOf { it.weight } > capacity) return false
        val keepSet = keep.toSet()
        treasures = treasures - here.toSet() + pool.filter { it !in keepSet }.map { Treasure(it, playerPos) }
        backpack = pool.filter { it in keepSet }
        pending = emptyList()
        return true
    }

    /** Tesoros a la mano: los de la celda del jugador (para el diálogo de llevar o soltar). */
    fun treasuresHere(): List<KnapsackItem> = treasures.filter { it.cell == playerPos }.map { it.item }

    /**
     * Marca como vistos los tesoros a SEEN_RADIUS pasos o menos del jugador (BFS corto que
     * no atraviesa paredes: un tesoro al otro lado de un muro no cuenta).
     */
    private fun markSeen() {
        val reach = HashSet<Cell>()
        var frontier = listOf(playerPos)
        reach.add(playerPos)
        repeat(SEEN_RADIUS) {
            val next = ArrayList<Cell>()
            for (c in frontier) for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                val n = Cell(c.row + dr, c.col + dc)
                if (n.row in 0 until rows && n.col in 0 until cols && !isWall(n) && reach.add(n)) next.add(n)
            }
            frontier = next
        }
        val nuevos = treasures.filter { it.cell in reach && it.item !in seen }.map { it.item }
        if (nuevos.isNotEmpty()) seen = seen + nuevos
    }

    /** Mueve al jugador si la celda destino es transitable. */
    fun movePlayer(dRow: Int, dCol: Int): MoveResult {
        val target = Cell(playerPos.row + dRow, playerPos.col + dCol)
        if (target.row !in 0 until rows || target.col !in 0 until cols) return MoveResult.BLOCKED
        if (isWall(target)) return MoveResult.BLOCKED

        // Caminar hacia el monstruo también es perder
        if (target == enemyPos) return MoveResult.CAUGHT

        playerPos = target
        markSeen()
        if (playerPos == exitPos) return MoveResult.WON
        return MoveResult.MOVED
    }

    /**
     * UN turno del enemigo. Si está atascado (lodo/agua) solo descuenta un turno.
     * Si no, sigue la ruta de MENOR COSTO de DIJKSTRA hacia el jugador y avanza una celda;
     * si esa celda es lodo o agua queda atascado (costo - 1) turnos.
     * Devuelve true si el enemigo alcanzó al jugador (game over).
     */
    fun moveEnemy(): Boolean {
        if (enemySleep > 0) {
            enemySleep--
            return false
        }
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
        playerPos = player; enemyPos = enemy; exitPos = exit; enemyStuck = 0; enemySleep = 0
    }

    /** Solo para pruebas: pone tesoros a mano, con la mochila vacía y capacidad [w]. */
    internal fun loadTreasuresForTest(list: List<Treasure>, w: Int) {
        treasures = list; capacity = w; backpack = emptyList(); seen = emptyList(); pending = emptyList()
        markSeen()
    }

    /**
     * Calcula y devuelve el camino de menor costo (menos turnos) del jugador a la salida.
     */
    fun getPathToExit(): List<Cell> = Dijkstra.findPath(terrain, playerPos, exitPos)
}
