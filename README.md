# 🏰 DungeonAlgorithm — Proyecto Final de Análisis y Diseño de Algoritmos

Juego Android (Kotlin + Jetpack Compose) de escapar de una mazmorra. Cada técnica del curso
tiene un **rol real** en el juego: si se quita el algoritmo, el juego deja de funcionar o se
vuelve injusto.

| Técnica | Algoritmo | Qué hace en el juego | Archivo |
|---|---|---|---|
| Divide y vencerás | **BSP** (Binary Space Partitioning) | Parte el mapa y pone una sala por zona | `BSP.kt` |
| Voraz | **Kruskal + Union-Find** (aristas ordenadas con **Merge Sort**) | Conecta las salas con pasillos (MST + unos ciclos) | `Kruskal.kt`, `MergeSort.kt` |
| Grafos | **Dijkstra** con terreno | IA del monstruo, "Ver ruta", ubicar salida y monstruo | `Dijkstra.kt` |
| Programación dinámica | **Mochila 0/1** | Elegir qué tesoros sacar de la mazmorra | `Knapsack.kt` |

## 👥 Asignación de algoritmos por integrante

| Algoritmo | Técnica | Integrante |
|---|---|---|
| BSP | Divide y vencerás | **Gael Huamani** |
| Kruskal + Union-Find + Merge Sort | Voraz | **rwciANA** |
| Dijkstra con terreno | Grafos | **Johan Vilca** |
| Mochila 0/1 | Programación dinámica | **Elkin Ramos** |

---

## 🎮 Cómo se juega

1. Empiezas en una sala de un extremo del mapa (la sala con menos pasillos).
2. La **salida** (naranja) está en la celda más lejana a ti **por el camino real**.
3. Un **monstruo** (rojo) te persigue por la ruta de menor costo. Al empezar puede estar
   dormido unos turnos (💤, ver *Balance*).
4. El suelo tiene **costo**: suelo = 1 turno, **lodo = 3**, **agua = 5**. La regla es la misma
   para los dos:
   - si **tú** entras al lodo, el monstruo hace 3 movimientos; al agua, 5;
   - si **el monstruo** entra al lodo, queda atascado 2 turnos más; al agua, 4 (punto gris).
   Úsalo a tu favor: si el monstruo tiene que cruzar agua para alcanzarte, te regala turnos.
5. Hay **tesoros** (rombos dorados) con peso y valor, uno por sala. Desviarte por ellos cuesta
   turnos.
6. **💡 Ver ruta**: 3 usos por partida; cada uso muestra durante 5 movimientos la ruta más
   barata a la salida.
7. Al escapar, la mochila solo aguanta **W**: eliges con casillas qué tesoros llevarte y el
   juego compara tu elección con el **óptimo (DP)** y con el **voraz**, y muestra la tabla.
8. **🎬 Modo algoritmo**: anima cómo se generó el mapa (cortes del BSP, Kruskal con los colores
   de Union-Find, aristas extra y la expansión de Dijkstra).

---

## 1. BSP — Divide y vencerás (`BSP.kt`)

**Rol:** generar las salas sin que se solapen.

- **Dividir:** si la zona cabe en dos hojas de al menos 8×6, se corta. Vertical si es más ancha
  que alta (≥ 1.25×), horizontal si es más alta, al azar si es casi cuadrada. La posición del
  corte es aleatoria (con la semilla del mapa).
- **Caso base:** una zona que ya no se puede cortar es una **hoja**.
- **Combinar:** en cada hoja se pone una sala dejando 1 celda de margen, así que dos salas
  **nunca** se solapan ni se tocan, y ninguna toca el borde.

En un mapa de 35×22 salen entre 6 y 12 salas. **Complejidad:** el árbol de cortes es binario
con *h* hojas → 2h − 1 nodos con trabajo O(1) cada uno: **O(h)** tiempo, profundidad
O(log(área)).

**Alternativa descartada:** poner salas al azar y reintentar si chocan (lo que hacía la
primera versión). No garantiza cuántas salas salen (podían salir 0 o 1) y desperdicia
intentos.

## 2. Kruskal + Union-Find + Merge Sort — Voraz (`Kruskal.kt`, `MergeSort.kt`)

**Rol:** decidir qué salas se conectan con pasillos.

1. Todas las aristas posibles entre salas, con peso = **distancia Manhattan** entre centros.
   Es lo que mide el pasillo en **L** que se talla (primero horizontal, luego vertical).
2. Se ordenan con nuestro **Merge Sort** (estable, O(E log E)).
3. **Elección voraz:** se toma la arista más corta que no forme ciclo. El ciclo se detecta con
   **Union-Find** (path compression + union by rank, O(α(n)) por operación). Resultado:
   **MST** con n − 1 pasillos.
4. **Ciclos a propósito:** se agregan las descartadas más cortas (15 %, mínimo 2). Con un
   árbol puro hay un solo camino entre dos salas y el monstruo siempre te cierra el paso. MST
   y extras se guardan por separado (`KruskalResult.mst` / `.extras`).

**Complejidad:** E = n(n−1)/2 → **O(E log E) = O(n² log n)** (con n ≤ 12, a lo más 66 aristas).

**Por qué Kruskal:** el grafo es completo y pequeño. Prim con heap daría lo mismo, pero Kruskal
muestra mejor la idea voraz (ordenar y elegir) y usa Union-Find, que el modo algoritmo dibuja
con colores.

**Merge Sort:** antes también ordenaba las salas por área, pero ese orden no se usaba para nada
(solo para poner al jugador en "la sala más grande"). Se quitó; Merge Sort quedó solo donde
importa: ordenar las aristas de Kruskal y los tesoros del voraz de la mochila.

## 3. Dijkstra con terreno — Grafos (`Dijkstra.kt`)

**Grafo:** cada celda transitable es un nodo con hasta 4 vecinos; la arista u → v pesa el
**costo de entrar a v** (1, 3 o 5). Con min-heap (`PriorityQueue`) y early exit:
**O((V + E) log V) = O(V log V)** en el grid (E ≤ 4V, V = 770).

**Usos:**
1. **IA del monstruo:** cada turno libre calcula la ruta más barata hasta el jugador y avanza
   una celda.
2. **Ver ruta:** la ruta más barata (en turnos) del jugador a la salida.
3. **Salida:** Dijkstra desde el jugador a *todas* las celdas; la salida va en la celda de
   suelo con mayor costo.
4. **Balance del monstruo** (abajo).

**Por qué Dijkstra y no BFS:** BFS encuentra el camino con **menos pasos**, y eso solo es lo
mismo que el más barato cuando todos los pesos son iguales. Con lodo y agua, el camino barato
puede ser más largo (hay una prueba de eso). Con pesos no negativos Dijkstra es el algoritmo
correcto. Bellman-Ford también serviría, pero es O(V·E); lo usamos solo en las pruebas, como
referencia.

### Balance (medible)

Si el jugador sigue su ruta más barata, está en la celda *c* hasta el turno dP(c). El monstruo,
desde *e*, llega a *c* como pronto en el turno dE(c) − costo(c) + 1 (+ los turnos que duerme,
H). La **holgura** es

```
holgura(e) = min sobre c de la ruta ( dE(c) − costo(c) − dP(c) )
```

Si holgura + H ≥ 0, el monstruo nunca pisa una celda de la ruta antes que el jugador y, como
van a la misma velocidad, tampoco lo alcanza por detrás. El generador:

1. toma como candidatos las celdas fuera de la ruta y a ≥ 40 % de la distancia de la salida
   (el monstruo empieza **lejos**);
2. elige el de mayor holgura (un Dijkstra por candidato);
3. lo hace dormir H = max(0, 4 − holgura) turnos.

Así en el punto más ajustado el jugador tiene **exactamente 4 turnos de ventaja**, que puede
gastar en tesoros o en atajos por el lodo. Hace falta que duerma porque la salida es la celda
más lejana: la ruta cruza casi todo el mapa y casi cualquier sala lejana queda "adelante".

**Medición** (`balance_elEnemigoEmpiezaLejosYElJuegoEsGanable`, 500 semillas): un jugador que
sigue su ruta gana **500/500**. En 73 mapas el monstruo no necesita dormir; en promedio duerme
13 turnos, y la salida está a unos 55. Si el jugador se queda quieto, lo atrapan siempre.

## 4. Mochila 0/1 — Programación dinámica (`Knapsack.kt`)

**Rol:** al escapar, elegir qué tesoros llevar con capacidad W. W se fija al llegar a la
salida, entre el 30 % y el 70 % del peso **recogido** (así nunca cabe todo y hay que elegir), y
dentro de ese rango se prefiere una W donde el voraz no llegue al óptimo, para mostrar por qué
hace falta la DP (`Knapsack.chooseCapacity`).

```
dp[0][w] = 0
dp[i][w] = dp[i−1][w]                                    si peso_i > w
dp[i][w] = max(dp[i−1][w], dp[i−1][w − peso_i] + valor_i)  si no
```

**Reconstrucción:** desde (n, W) hacia arriba; si dp[i][w] ≠ dp[i−1][w], el ítem i se tomó y se
resta su peso. **Complejidad: O(n·W)** tiempo y espacio (es pseudo-polinomial: depende del
valor de W). En el juego n ≤ 11 y W ≤ 34 (11 tesoros de peso ≤ 7).

**Alternativas descartadas:**
- **Fuerza bruta** O(2ⁿ·n): correcta pero exponencial. Se usa en las pruebas para validar la DP.
- **Voraz por valor/peso** O(n log n): óptimo solo en la mochila *fraccionaria*. En la 0/1
  falla: con W = 10, Corona (6, 30) y dos Gemas (5, 20), el voraz toma la Corona (30) y el
  óptimo son las dos Gemas (40). El juego muestra los tres resultados.

---

## 🗂️ Archivos

```
app/src/main/java/com/example/dungeonalgorithm/
├── Room.kt              Sala (centro, Manhattan, contains, overlaps)
├── BSP.kt               Divide y vencerás: zonas, cortes y salas
├── MergeSort.kt         Merge Sort genérico y estable
├── Kruskal.kt           Union-Find + Kruskal (MST + aristas extra)
├── Dijkstra.kt          Dijkstra con costos por celda (dist, prev, orden de visita)
├── Knapsack.kt          Mochila 0/1: tabla, reconstrucción y voraz
├── DungeonGenerator.kt  Motor: genera el mapa y aplica las reglas de turno
├── MainActivity.kt      Pantalla del juego (Compose)
├── KnapsackDialogs.kt   Elegir tesoros y comparar con DP/voraz (con la tabla)
└── AlgorithmMode.kt     Modo algoritmo (animación paso a paso)
app/src/test/.../AlgoritmosTest.kt   Pruebas unitarias JVM
```

## ▶️ Compilar y probar

```bash
./gradlew testDebugUnitTest   # pruebas
./gradlew assembleDebug       # APK de depuración
```

Si no hay Java en el PATH, se puede usar el JDK de Android Studio:
`export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` (macOS).

## 📊 Resumen de complejidades

| Algoritmo | Cuándo corre | Complejidad |
|---|---|---|
| BSP | 1 vez por mapa | O(h), h = salas |
| Merge Sort (aristas) | 1 vez por mapa | O(E log E) |
| Kruskal + Union-Find | 1 vez por mapa | O(E log E), α(n) por find/union |
| Dijkstra | cada turno del monstruo, Ver ruta, generación | O(V log V) |
| Ubicar al monstruo | 1 vez por mapa | O(K · V log V), K = candidatos |
| Mochila 0/1 | al ganar | O(n·W) |
