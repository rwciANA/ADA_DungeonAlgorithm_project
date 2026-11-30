package com.example.dungeonalgorithm

import kotlin.random.Random

/**
 * ======================================================
 * ALGORITMO 1: BSP (Binary Space Partitioning) — DIVIDE Y VENCERÁS
 * ======================================================
 * Propósito en el juego:
 *   Reparte el mapa en zonas que no se tocan y pone una habitación en cada zona.
 *
 *   DIVIDIR:  si el rectángulo es lo bastante grande, se corta en dos
 *             (vertical si es más ancho que alto, horizontal si es más alto que ancho).
 *   RESOLVER: cada mitad se parte de nuevo, recursivamente, hasta que ya no
 *             cabe otro corte sin bajar del tamaño mínimo (caso base = hoja).
 *   COMBINAR: cada hoja recibe una habitación aleatoria dentro de ella; la lista
 *             de habitaciones es la unión de las de ambas mitades.
 *
 *   Como las hojas son rectángulos disjuntos y cada habitación deja 1 celda de
 *   margen dentro de su hoja, dos habitaciones NUNCA se solapan ni se tocan.
 *   Antes se probaban posiciones al azar con reintentos (podía salir con 0 o 1 sala).
 *
 * Complejidad:
 *   El árbol de cortes es binario con h hojas, así que tiene 2h - 1 nodos y cada
 *   nodo hace trabajo O(1): tiempo O(h), donde h = número de habitaciones.
 *   La profundidad de la recursión es O(log(área / área mínima)) porque cada corte
 *   deja dos mitades de tamaño parecido. Espacio O(h).
 */

/** Rectángulo de una zona del BSP (columna, fila, ancho, alto). */
data class Zone(val x: Int, val y: Int, val width: Int, val height: Int)

/** Un corte del BSP: [zone] se partió en la [position] (columna si es vertical, fila si no). */
data class BspCut(val zone: Zone, val vertical: Boolean, val position: Int, val depth: Int)

/** Resultado del BSP: las hojas, una habitación por hoja y los cortes en el orden en que se hicieron. */
data class BspResult(val leaves: List<Zone>, val rooms: List<Room>, val cuts: List<BspCut>)

object BSP {

    /**
     * Parte el rectángulo [0, cols) x [0, rows) y devuelve una habitación por hoja.
     *
     * @param minLeafW ancho mínimo de una hoja (cabe una sala de 3 + 1 de margen a cada lado)
     * @param minLeafH alto mínimo de una hoja
     * @param rng      la semilla del mapa: misma semilla → mismos cortes y mismas habitaciones
     */
    fun generate(
        cols: Int,
        rows: Int,
        rng: Random,
        minLeafW: Int = 8,
        minLeafH: Int = 6
    ): BspResult {
        require(minLeafW >= 5 && minLeafH >= 5) { "La hoja mínima debe permitir una sala de 3x3 con margen" }
        require(cols >= minLeafW && rows >= minLeafH) { "El mapa ${cols}x$rows es más chico que una hoja" }

        val leaves = mutableListOf<Zone>()
        val cuts = mutableListOf<BspCut>()
        split(Zone(0, 0, cols, rows), 0, minLeafW, minLeafH, rng, leaves, cuts)

        val rooms = leaves.mapIndexed { id, leaf -> placeRoom(id, leaf, rng) }
        return BspResult(leaves, rooms, cuts)
    }

    /** Divide y vencerás: corta la zona en dos y sigue con cada mitad. */
    private fun split(
        zone: Zone, depth: Int, minW: Int, minH: Int, rng: Random,
        leaves: MutableList<Zone>, cuts: MutableList<BspCut>
    ) {
        val canVertical = zone.width >= 2 * minW     // caben dos hojas una al lado de la otra
        val canHorizontal = zone.height >= 2 * minH  // caben dos hojas una encima de la otra

        // CASO BASE: ya no se puede cortar sin bajar del tamaño mínimo → es una hoja
        if (!canVertical && !canHorizontal) {
            leaves.add(zone)
            return
        }

        // Elegir la dirección según la proporción: así las zonas no quedan como tiras finas
        val vertical = when {
            !canHorizontal -> true
            !canVertical -> false
            zone.width >= zone.height * 1.25 -> true
            zone.height >= zone.width * 1.25 -> false
            else -> rng.nextBoolean()
        }

        if (vertical) {
            // Corte en una columna: la parte izquierda y la derecha miden al menos minW
            val cut = rng.nextInt(zone.x + minW, zone.x + zone.width - minW + 1)
            cuts.add(BspCut(zone, true, cut, depth))
            split(Zone(zone.x, zone.y, cut - zone.x, zone.height), depth + 1, minW, minH, rng, leaves, cuts)
            split(Zone(cut, zone.y, zone.x + zone.width - cut, zone.height), depth + 1, minW, minH, rng, leaves, cuts)
        } else {
            // Corte en una fila: la parte de arriba y la de abajo miden al menos minH
            val cut = rng.nextInt(zone.y + minH, zone.y + zone.height - minH + 1)
            cuts.add(BspCut(zone, false, cut, depth))
            split(Zone(zone.x, zone.y, zone.width, cut - zone.y), depth + 1, minW, minH, rng, leaves, cuts)
            split(Zone(zone.x, cut, zone.width, zone.y + zone.height - cut), depth + 1, minW, minH, rng, leaves, cuts)
        }
    }

    /**
     * Coloca una habitación aleatoria dentro de la hoja dejando 1 celda de pared
     * en cada borde. Así dos salas de hojas vecinas quedan separadas por 2 paredes
     * y ninguna toca el borde del mapa.
     */
    private fun placeRoom(id: Int, leaf: Zone, rng: Random): Room {
        val maxW = leaf.width - 2
        val maxH = leaf.height - 2
        // Entre la mitad del espacio disponible (mínimo 3) y todo el espacio
        val w = rng.nextInt(maxOf(3, maxW / 2), maxW + 1)
        val h = rng.nextInt(maxOf(3, maxH / 2), maxH + 1)
        val x = rng.nextInt(leaf.x + 1, leaf.x + leaf.width - 1 - w + 1)
        val y = rng.nextInt(leaf.y + 1, leaf.y + leaf.height - 1 - h + 1)
        return Room(id, x, y, w, h)
    }
}
