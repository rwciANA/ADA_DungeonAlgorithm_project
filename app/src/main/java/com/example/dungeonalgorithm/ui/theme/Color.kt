package com.example.dungeonalgorithm.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta única de la app (tema mazmorra: fondo oscuro y acentos dorados).
 * Ningún archivo de pantalla define colores sueltos: todo sale de aquí.
 * Contraste del texto sobre Background/Surface ≥ 4.5:1.
 */
object DungeonColors {
    // Superficies
    val Background = Color(0xFF13111B)
    val Surface = Color(0xFF1F1B2B)
    val SurfaceHigh = Color(0xFF2B2540)
    val Outline = Color(0xFF4A4163)

    // Texto
    val Text = Color(0xFFF3EDE0)
    val TextMuted = Color(0xFFBDB5CC)
    val TextDisabled = Color(0xFF7D7590)

    // Acentos
    val Gold = Color(0xFFE8C170)
    val GoldDark = Color(0xFF8A6A2A)
    val OnGold = Color(0xFF1E1606)
    val Success = Color(0xFF7CD992)
    val Danger = Color(0xFFFF7A7A)
    val DangerDark = Color(0xFF6B2E35)
    val Button = Color(0xFF3B3357)

    // Comparación de la mochila: tú, óptimo (DP) y voraz
    val You = Color(0xFF5FD3EA)
    val Optimal = Color(0xFF7CD992)
    val Greedy = Color(0xFFFFAE5C)
    val DpTrace = Color(0xFF2F6B3D)
    val DpHeader = Color(0xFF2B2540)

    // Mapa (los mismos en el canvas, la leyenda y el modo algoritmo)
    val Wall = Color(0xFF262445)
    val Floor = Color(0xFFC2B48E)
    val Mud = Color(0xFF7A5230)
    val Water = Color(0xFF2F6FB0)
    val Player = Color(0xFF30C0E0)
    val Exit = Color(0xFFFF8A1F)
    val Monster = Color(0xFFE53935)
    val MonsterAwake = Color(0xFFFFEB3B)
    val MonsterIdle = Color(0xFF9E9E9E)
    val Treasure = Color(0xFFFFD54F)
    val Path = Color(0xFF9CFF57)
    val Cut = Color(0xFFFFFFFF)
    val Reject = Color(0xFFFF3B3B)
    val Extra = Color(0xFFFF40FF)
    val RoomCenter = Color(0xFF000000)
    // Expansión de Dijkstra: cerca (amarillo) → lejos (rojo)
    val HeatNear = Color(0xFFFFFF33)
    val HeatFar = Color(0xFFFF4D33)

    /** Un color por componente de Union-Find en el modo algoritmo. */
    val Components = listOf(
        Color(0xFFE57373), Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFFFD54F),
        Color(0xFFBA68C8), Color(0xFF4DD0E1), Color(0xFFFF8A65), Color(0xFFA1887F),
        Color(0xFFF06292), Color(0xFF9575CD), Color(0xFFAED581), Color(0xFF90A4AE)
    )
}
