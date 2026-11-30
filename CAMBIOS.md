# Cambios (rama `mejoras`)

Este es un resumen corto de qué se corrigió y por qué. El detalle de cada algoritmo está en
`README.md` y en `memory.md`.

## Antes → ahora

| # | Antes | Ahora | Por qué |
|---|---|---|---|
| 1 | Salas al azar con reintentos (a veces 0 o 1 sala) | **BSP**: se parte el mapa en dos recursivamente y va una sala por zona | Nunca se solapan, siempre salen entre 6 y 12, y es divide y vencerás de verdad |
| 2 | Merge Sort ordenaba las salas por área (no servía para nada) | Merge Sort solo ordena las **aristas de Kruskal** (y, en la mochila, los pesos para la mediana de W y el orden del voraz) | Un algoritmo tiene que tener un rol real. El jugador ahora empieza en la sala con menos pasillos |
| 3 | Peso de Kruskal = distancia en línea recta | Peso = **Manhattan** \|dx\| + \|dy\| | Los pasillos son en L: eso es lo que miden de verdad |
| 4 | Solo el MST (un árbol: un único camino) | MST + **aristas extra** (15 % de las descartadas más cortas) | Con ciclos hay rutas alternativas para escapar del monstruo |
| 5 | Todas las celdas costaban 1 (Dijkstra = BFS) | **Suelo 1, lodo 3, agua 5**. Entrar a una celda de costo k gasta k turnos (jugador y monstruo) | Ahora Dijkstra sí es necesario, y el terreno se puede usar como estrategia |
| 6 | El monstruo iba a "la sala del medio", a veces encima de tu camino | Empieza **lejos**, fuera de tu ruta, y duerme lo justo para que tengas **al menos** 4 turnos de ventaja | Probado en 500 mapas: siempre se puede ganar |
| 7 | Salida en la sala más lejana **en línea recta** | Salida en la celda más lejana **por el camino real** (Dijkstra) | Una sala "lejana" podía estar a pocos pasos atravesando una pared |
| 8 | "Ver ruta" ilimitado | **3 usos** por partida, 5 movimientos cada uno, con contador | Si no, el juego se jugaba solo |
| 9 | El mapa podía no redibujarse al moverse (bug de Compose) | Contador `version` que Compose sí observa | El grid era un arreglo que Compose no ve |
| 10 | — | **Mochila 0/1 (DP)**: tesoros con peso y valor, y comparación de tu elección con el óptimo y con el voraz. (La primera versión elegía W al ganar; la reemplazó la fila 12) | Cuarta técnica del curso con rol real |
| 11 | — | **Modo algoritmo**: animación de BSP, Kruskal (colores de Union-Find), aristas extra y Dijkstra | Para la exposición |
| 12 | W se elegía **al salir** (30–70 % de lo recogido, buscando una W donde fallara el voraz) y los tesoros se recogían sin límite | **W fija desde el inicio** (3 · peso mediano, caben unos 3) y visible; 4–5 tesoros **sobre la ruta óptima**; si uno no cabe, diálogo **"¿llevar o soltar?"** y lo soltado queda en el suelo; al salir, la DP da el **óptimo en retrospectiva** de lo que viste | La mochila es parte del juego y no un examen aparte; la capacidad ya no la impone el juego a conveniencia |

Otros arreglos: el grid ya no mezcla terreno y personajes (antes el monstruo podía tapar la
salida), y el mapa se genera antes del primer dibujo.

## Pruebas

`./gradlew testDebugUnitTest` corre 32 pruebas (BSP, Merge Sort, Kruskal, Dijkstra con pesos
contra una referencia, terreno, salida, balance en 500 mapas, mochila contra fuerza bruta,
W fija, tesoros en la ruta, soltar tesoros, óptimo en retrospectiva y modo algoritmo).

## Quién explica qué

| Algoritmo | Técnica | Integrante |
|---|---|---|
| BSP | Divide y vencerás | Gael Huamani |
| Kruskal + Union-Find + Merge Sort | Voraz | rwciANA |
| Dijkstra con terreno | Grafos | Johan Vilca |
| Mochila 0/1 | Programación dinámica | Elkin Ramos |
