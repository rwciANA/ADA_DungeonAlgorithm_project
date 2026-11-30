package com.example.dungeonalgorithm

/**
 * ======================================================
 * MERGE SORT (parte de Kruskal)
 * ======================================================
 * Propósito en el juego:
 *   Kruskal necesita recorrer las aristas (posibles pasillos) de la más corta a
 *   la más larga. En vez del sort de Kotlin usamos nuestro propio Merge Sort.
 *   (Antes también ordenaba las habitaciones por área, pero ese orden no se
 *   usaba para nada: se quitó.)
 *
 * Complejidad:
 *   Tiempo: O(n log n) — siempre, en todos los casos (log n niveles, O(n) por nivel)
 *   Espacio: O(n) — usa listas auxiliares para el merge
 *   Es ESTABLE: dos aristas con el mismo peso conservan su orden original,
 *   así el resultado de Kruskal es determinista.
 */
object MergeSort {

    /**
     * Ordena cualquier lista con el comparador dado (de menor a mayor).
     * DIVIDIR: parte la lista por la mitad. RESOLVER: ordena cada mitad recursivamente.
     * COMBINAR: fusiona (merge) las dos mitades ya ordenadas.
     */
    fun <T> sort(items: List<T>, comparator: Comparator<in T>): List<T> {
        if (items.size <= 1) return items

        val mid = items.size / 2
        val left = sort(items.subList(0, mid), comparator)
        val right = sort(items.subList(mid, items.size), comparator)

        // MERGE: tomar siempre el menor de los dos frentes (<= mantiene la estabilidad)
        val result = ArrayList<T>(items.size)
        var i = 0; var j = 0
        while (i < left.size && j < right.size) {
            if (comparator.compare(left[i], right[j]) <= 0) { result.add(left[i]); i++ }
            else { result.add(right[j]); j++ }
        }
        while (i < left.size) { result.add(left[i]); i++ }
        while (j < right.size) { result.add(right[j]); j++ }
        return result
    }
}
