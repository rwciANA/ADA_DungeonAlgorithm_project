# 🏰 memory.md — Todo lo que necesitas saber sobre DungeonAlgorithm

> Explica el juego completo: qué hace, cómo está organizado, dónde vive cada algoritmo y
> cómo defenderlo en la exposición. El README tiene el resumen. Aquí está el detalle.

---

## 👥 Asignación de algoritmos por integrante

| Algoritmo | Técnica | Archivo | Integrante |
|---|---|---|---|
| BSP | Divide y vencerás | `BSP.kt` | **Gael Huamani** |
| Kruskal + Union-Find + Merge Sort | Voraz | `Kruskal.kt`, `MergeSort.kt` | **rwciANA** |
| Dijkstra con terreno | Grafos | `Dijkstra.kt` | **Johan Vilca** |
| Mochila 0/1 | Programación dinámica | `Knapsack.kt`, `KnapsackDialogs.kt` | **Elkin Ramos** |

---

## 📁 Mapa de archivos

```
app/src/main/java/com/example/dungeonalgorithm/
├── Room.kt              Sala: centro, manhattanTo, contains, overlaps
├── BSP.kt               ALGORITMO 1: parte el mapa y pone una sala por hoja
├── MergeSort.kt         Merge Sort genérico (lo usan Kruskal y el voraz de la mochila)
├── Kruskal.kt           ALGORITMO 2: Union-Find + Kruskal (MST + aristas extra)
├── Dijkstra.kt          ALGORITMO 3: camino de menor costo en el grid con terreno
├── Knapsack.kt          ALGORITMO 4: mochila 0/1 (tabla, reconstrucción, voraz)
├── DungeonGenerator.kt  Motor: genera el mapa y aplica las reglas de cada turno
├── MainActivity.kt      Pantalla del juego (Compose): mapa, leyenda, D-pad, botones
├── KnapsackDialogs.kt   "¿Llevar o soltar?" (en la partida) y resultado DP / voraz (al ganar)
└── AlgorithmMode.kt     Modo algoritmo: animación paso a paso de la generación
app/src/test/java/com/example/dungeonalgorithm/AlgoritmosTest.kt   Pruebas
```

---

## 🌊 Flujo de `DungeonGenerator.generate()`

```
1. BSP.generate()            → zonas, cortes y una sala por hoja (sin solapes)
2. carveRoom()               → talla las salas (suelo = 1)
3. Kruskal.build()           → MST (n-1 pasillos) + aristas extra (ciclos)
   carveCorridor()           → talla cada pasillo en L
4. placeTerrain()            → manchas de lodo (3) y agua (5) sobre el suelo
5. chooseStartRoom()         → jugador en la sala con menos pasillos
6. Dijkstra.run(jugador)     → distancia real a todas las celdas (fromPlayer)
   farthestFloorCell()       → salida en la celda de suelo más lejana
7. placeEnemy()              → enemigo lejos y con holgura; calcula cuántos turnos duerme
8. placeTreasures()          → 4–5 tesoros sobre la ruta óptima + uno por sala lejos de ella; W fija
```

Todo usa la misma semilla (`rng`): **misma semilla = mismo mapa**.

### El mapa

`terrain[fila][columna]` guarda **solo el terreno** y cada número es el **costo de entrar** a
la celda:

| Valor | Terreno | Color |
|---|---|---|
| 0 | Pared (no se puede entrar) | azul oscuro |
| 1 | Suelo | arena |
| 3 | Lodo | marrón |
| 5 | Agua | azul |

El jugador, el enemigo, la salida y los tesoros son **posiciones aparte** (`playerPos`,
`enemyPos`, `exitPos`, `treasures`). Antes estaban mezclados en el grid y el enemigo podía
"borrar" la salida.

---

## 1️⃣ BSP — `BSP.kt` (Gael Huamani)

```
split(zona):
  si no caben dos hojas (ancho < 2·8 y alto < 2·6) → HOJA (caso base)
  si es más ancha que alta → corte vertical en una columna al azar
  si es más alta que ancha → corte horizontal
  split(mitad 1); split(mitad 2)
placeRoom(hoja): sala al azar dentro de la hoja, con 1 celda de margen
```

- **Por qué no hay solapes:** las hojas son rectángulos disjuntos que cubren el mapa, y cada
  sala queda estrictamente dentro de su hoja. Entre dos salas hay al menos 2 paredes.
- **Resultado:** `BspResult(leaves, rooms, cuts)`; los cortes se guardan para el modo algoritmo.
- **Complejidad:** O(h) para h hojas (árbol binario con 2h − 1 nodos), profundidad O(log área).
- **Antes:** salas al azar con reintentos. Podía salir con 0 o 1 sala.

## 2️⃣ Kruskal + Union-Find + Merge Sort — `Kruskal.kt`, `MergeSort.kt` (rwciANA)

```
aristas = todos los pares de salas, peso = |dx| + |dy| entre centros (Manhattan)
ordenar aristas con MergeSort.sort (estable)
para cada arista (de la más corta a la más larga):
    si union(a, b) y el MST no está completo → MST
    si no → descartada
extras = las descartadas más cortas (15 %, mínimo 2)
```

- **Por qué Manhattan:** el pasillo se talla en L (horizontal y luego vertical); su largo real
  es |dx| + |dy|. Con la Euclidiana, el MST no minimizaba las celdas de pasillo.
- **Por qué extras:** un árbol tiene un solo camino entre dos salas; con ciclos el jugador puede
  rodear al monstruo. Se guardan separados: `KruskalResult(sortedEdges, mst, extras)`.
- **Union-Find:** `find` con path compression y `union` by rank → O(α(n)) ≈ O(1).
- **Complejidad:** O(E log E) con E = n(n−1)/2.
- **Merge Sort:** O(n log n) siempre. Es estable, así que los empates conservan el orden y el
  MST es determinista. **Ya no ordena salas por área** (ese orden no servía para nada).

## 3️⃣ Dijkstra con terreno — `Dijkstra.kt` (Johan Vilca)

- `Dijkstra.run(cost, start, target?)` → `Result(dist, prev, visitOrder)`. Con `target` hace
  early exit; sin él calcula todas las distancias.
- Arista u → v con peso `cost[v]` (1, 3 o 5); paredes (0) no se exploran.
- `pathTo(end)` reconstruye con `prev`; `pathCost` suma el costo de las celdas.
- **Complejidad:** O((V + E) log V) con min-heap; en el grid E ≤ 4V.
- **Por qué no BFS:** BFS minimiza pasos; con pesos distintos el camino barato puede tener más
  pasos (prueba `dijkstra_prefiereElCaminoBaratoAunqueTengaMasPasos`).

### Regla de tiempo (igual para jugador y enemigo)

> Entrar a una celda de costo k gasta k turnos.

- Enemigo (`moveEnemy`): si duerme o está atascado, solo descuenta un turno. Si no, Dijkstra
  hasta el jugador, avanza una celda y queda atascado `costo − 1` turnos.
- Jugador (`playTurn`): se mueve y luego el enemigo actúa `costo` veces (lodo 3, agua 5).
- Por eso **el costo de Dijkstra es exactamente el tiempo**, y el jugador puede aprovechar el
  terreno: si el monstruo cruza agua, te regala 4 turnos.

### Balance (`placeEnemy`)

```
holgura(e) = min sobre c en la ruta del jugador ( dE(c) − costo(c) − dP(c) )
```

- dP = Dijkstra desde el jugador, dE = Dijkstra desde el candidato e.
- Si holgura + H ≥ 0 (H = turnos dormido), el enemigo nunca llega a una celda de la ruta antes
  de que el jugador la deje; a la misma velocidad tampoco lo alcanza por detrás → **ganable**.
- Candidatos: suelo de salas ≠ inicial, **fuera de la ruta**, a ≥ 40 % de la distancia de la
  salida. Se elige el de mayor holgura y duerme H = max(0, 4 − holgura). El jugador tiene **al
  menos** 4 turnos de ventaja (exactamente 4 en 434 de 500 mapas; hasta 27).
- Hay que excluir la ruta: un enemigo dormido *sobre* la ruta te bloquea (el jugador chocaría
  con él). La prueba lo encontró (semilla 168) y se corrigió.
- Medido en 500 semillas: el jugador que sigue su ruta gana 500/500; duerme 13 turnos en
  promedio; en 73 mapas no duerme.

## 4️⃣ Mochila 0/1 — `Knapsack.kt` (Elkin Ramos)

```
dp[i][w] = dp[i−1][w]                                  si peso_i > w
         = max(dp[i−1][w], dp[i−1][w−peso_i] + valor_i)   si no
reconstruir: desde (n, W); si dp[i][w] ≠ dp[i−1][w] → se tomó i, w −= peso_i
```

- **W fija desde el inicio** (`Knapsack.capacityFor`): W = 3 · peso mediano de los tesoros del
  mapa (mediana con Merge Sort), y W ≥ el más pesado. Caben unos 3 tesoros. Se ve arriba:
  recuadros "Peso / W" (por ejemplo, 7 / 15) y "Valor". Medido en 500 mapas: W de 7 a 21. (En una versión anterior W se
  elegía al llegar a la salida, buscando una W donde fallara el voraz: se sentía forzado y se
  reemplazó por esta W fija.)
- **Tesoros** (`placeTreasures`): la ruta óptima (sin 2 primeras celdas ni salida) se parte en
  k = 4 o 5 tramos y va un tesoro en una celda al azar de cada tramo. Sobre la ruta = no hay
  desvío = el balance del monstruo no cambia (la prueba de 500 semillas sigue en 500/500).
  Además, un tesoro por sala lejos de la ruta (> 2 pasos). Peso 2–7, valor 2·peso + (0..8).
  Nombres únicos. Todo con la semilla.
- **Llevar o soltar:** al pisar una celda con tesoros, si todo cabe se recoge solo (decisión de
  jugabilidad: no se interrumpe cuando no hay nada que decidir). Si no cabe, `pending` se llena y
  `KnapsackSwapDialog` muestra la mochila + lo nuevo con casillas (no deja pasar W). Confirmar
  llama a `rearrange(keep)`: lo no marcado **queda en el suelo** de esa celda (puede haber varios
  tesoros por celda) y se puede volver a recoger. "Dejar lo nuevo" = quedarse como estaba.
  Mientras el diálogo está abierto el D-pad no hace nada: el monstruo no se mueve.
- **Vistos (`seen`):** el mapa se ve entero, así que "vio" = pasó a ≤ 2 pasos (BFS que no cruza
  paredes). Es lo que se podía agarrar con un desvío corto.
- **Al ganar:** `KnapsackResultDialog` con los vistos y la misma W: lo que te llevaste vs. el
  **óptimo en retrospectiva** (DP) vs. el voraz, y la tabla dp con la reconstrucción resaltada.
  Mensaje: "tú decidiste sin conocer el futuro; la DP, mirando hacia atrás, encuentra el óptimo".
  Si tú o el voraz coinciden con el óptimo, se muestra tal cual (no se fuerza que el voraz falle).
- **Voraz** (`Knapsack.greedy`): ordena por valor/peso (Merge Sort, comparando v₁·w₂ con v₂·w₁
  para no usar decimales) y mete lo que quepa. Falla en la 0/1: W = 10, Corona (6, 30) y dos
  Gemas (5, 20) → voraz 30, óptimo 40.
- **Complejidad:** O(n·W) tiempo y espacio (pseudo-polinomial). Siguiendo la ruta n = 4 o 5 y
  W ≤ 21: tabla de 48 a 132 celdas. Fuerza bruta O(2ⁿ·n), que solo se usa en las pruebas.
- **Online y offline:** el jugador resuelve una mochila *online* (decide sin conocer lo que viene);
  la DP resuelve al final la versión *offline*, con todo lo visto. Por eso el jugador nunca supera
  a la DP, y la diferencia mide cuánto le costó no conocer el futuro. Guía corta para estudiar esta
  parte: `docs/GUIA_MOCHILA.md`.

---

## 📱 Pantalla (`MainActivity.kt`)

- **Redibujo:** `terrain` y las posiciones no son estado de Compose. Un contador `version`
  (`mutableIntStateOf`) se incrementa en cada cambio y el Canvas lo lee: así se redibuja.
  Antes, al mover al jugador, el Canvas podía no actualizarse. El mapa se genera dentro de
  `remember` (antes se generaba en un `LaunchedEffect`, después del primer dibujo).
- **Ver ruta:** 3 usos (`MAX_HINTS`); cada uno dura 5 movimientos (`HINT_TURNS`).
- **Mensajes:** turnos perdidos en lodo/agua, tesoro recogido o que no cabe, monstruo
  dormido/atascado. Arriba, siempre: los recuadros "Peso / W" y "Valor".
- **Modo algoritmo** (`AlgorithmMode.kt`): `AlgorithmTrace.build` arma los pasos (cortes del BSP,
  salas, aristas de Kruskal con los componentes de Union-Find, extras y visitas de Dijkstra) y
  `AlgorithmModeView` los anima con un texto que explica cada uno.

---

## 🧪 Pruebas (`AlgoritmosTest.kt`)

| Tema | Qué se comprueba |
|---|---|
| BSP | Sin solapes, dentro del mapa, entre 4 y 16 salas (lo que acepta la prueba; en 500 mapas salen 6–12), hojas − 1 cortes, hojas cubren el mapa, reproducible |
| Merge Sort | Igual al sort de Kotlin, estable |
| Kruskal | n−1 aristas y conecta; peso igual a fuerza bruta; peso = largo del pasillo en L; con extras sigue conectado y hay ciclo |
| Dijkstra | Caso con paredes; sin camino; camino barato con más pasos; igual a Bellman-Ford en 60 grids aleatorios |
| Terreno | El enemigo pierde 4 turnos en el agua; el jugador en lodo da 3 movimientos; hay lodo/agua y el mapa sigue conectado |
| Salida | Está a la máxima distancia real (contra una referencia) |
| Balance | 500 semillas: el enemigo empieza lejos y el jugador gana siguiendo su ruta; quieto, pierde |
| Mochila | DP = fuerza bruta 2ⁿ en 300 casos; tabla a mano; caso donde el voraz falla; W = 3·mediana (≈ 3 tesoros en 200 mapas); DP en retrospectiva = fuerza bruta jugando 200 mapas |
| Tesoros | 4–5 junto a la ruta en ≥ 90 % de 200 semillas (hoy 200/200) y no caben todos (191/200); reproducibles; se recogen al pisarlos; soltar los deja en el suelo y respeta W |
| Modo algoritmo | La traza coincide con el generador (cortes, MST, extras, costo) |

```bash
./gradlew testDebugUnitTest
```

---

## 🗣️ Guion corto para la exposición

1. **Gael (BSP):** "Partimos el mapa en dos, recursivamente, hasta que no cabe otro corte. Cada
   hoja recibe una sala: por construcción nunca se solapan. O(h)."
2. **rwciANA (Kruskal):** "Ordenamos los posibles pasillos con Merge Sort por su largo real en L
   y elegimos el más corto que no forme ciclo, con Union-Find. Después agregamos unos pocos
   pasillos descartados para que haya rutas alternativas. O(E log E)."
3. **Johan (Dijkstra):** "El lodo cuesta 3 turnos y el agua 5. El monstruo sigue la ruta de menor
   costo; BFS no sirve porque minimiza pasos, no costo. También ubicamos la salida y el monstruo
   con Dijkstra y probamos en 500 mapas que siempre se puede ganar."
4. **Elkin (Mochila):** "La mochila aguanta W desde el inicio, unos 3 tesoros, y en tu ruta hay 4 o
   5: tienes que decidir qué soltar sin saber qué viene. Al salir, la DP llena la tabla O(n·W)
   con todo lo que viste y reconstruye el óptimo en retrospectiva; lo comparamos con lo tuyo y
   con el voraz por valor/peso, que puede fallar."
