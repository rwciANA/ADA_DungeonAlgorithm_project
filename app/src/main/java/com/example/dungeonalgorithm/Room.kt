package com.example.dungeonalgorithm

import kotlin.math.abs

/** Representa una habitación rectangular en el mapa de la mazmorra */
data class Room(
    val id: Int,
    val x: Int,       // columna del extremo superior izquierdo
    val y: Int,       // fila del extremo superior izquierdo
    val width: Int,
    val height: Int
) {
    fun area() = width * height

    /** Centro de la habitación */
    fun centerX() = x + width / 2
    fun centerY() = y + height / 2

    /**
     * Distancia Manhattan entre centros: |dx| + |dy|.
     * Es exactamente lo que mide (en celdas) el pasillo en L que las une,
     * por eso es el peso correcto para Kruskal (la Euclidiana subestimaba las diagonales).
     */
    fun manhattanTo(other: Room): Int =
        abs(centerX() - other.centerX()) + abs(centerY() - other.centerY())

    /** ¿La celda está dentro de la habitación? */
    fun contains(cell: Cell) =
        cell.col in x until x + width && cell.row in y until y + height

    /** Verifica si dos habitaciones se solapan (con margen de 1 celda) */
    fun overlaps(other: Room): Boolean {
        return x - 1 < other.x + other.width &&
               x + width + 1 > other.x &&
               y - 1 < other.y + other.height &&
               y + height + 1 > other.y
    }
}
