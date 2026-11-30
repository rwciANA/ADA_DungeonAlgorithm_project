# DungeonAlgorithm: explicación a fondo para la exposición

> Para: Gael (BSP), rwciANA (Kruskal + Union-Find + Merge Sort), Johan (Dijkstra) y Elkin (Mochila 0/1).
> Escrito a partir del **código** de la rama `mejoras` (la mochila, desde el commit `24b078f`, con
> W fija y "llevar o soltar"). Cuando el README, `memory.md` o `CAMBIOS.md` dicen otra cosa, aquí
> manda el código; las diferencias están en la sección 7.
>
> **De dónde salen los números.** Todas las cifras vienen del código o de mediciones que corrimos:
> las 32 pruebas del proyecto (31 en `AlgoritmosTest.kt` + 1 en `ExampleUnitTest.kt`, todas pasan) y
> pruebas de medición que corrimos sobre una **copia** del proyecto, sin tocar el repositorio. Se
> midieron 500 mapas (semillas 1 a 500) de 35×22, que es el tamaño que usa el juego
> (`MainActivity.kt: newDungeon()`). Para la mochila se simularon 500 partidas de un jugador que sigue
> su ruta más barata y decide en cada diálogo de "llevar o soltar". Los tiempos se midieron en una
> laptop con la JVM, no en un celular: sirven como orden de magnitud.

---

## Índice

1. [El juego en 1 minuto](#1-el-juego-en-1-minuto)
2. [BSP: divide y vencerás (Gael)](#2-bsp-divide-y-vencerás-gael)
3. [Kruskal + Union-Find + Merge Sort: voraz (rwciANA)](#3-kruskal--union-find--merge-sort-voraz-rwciana)
4. [Dijkstra con terreno: grafos (Johan)](#4-dijkstra-con-terreno-grafos-johan)
5. [Mochila 0/1: programación dinámica (Elkin)](#5-mochila-01-programación-dinámica-elkin)
6. [Decisiones de diseño que hay que saber defender](#6-decisiones-de-diseño-que-hay-que-saber-defender)
7. [Errores e incoherencias encontrados](#7-errores-e-incoherencias-encontrados)
8. [¿Qué tan natural es cada algoritmo? (y qué hacer con la mochila)](#8-qué-tan-natural-es-cada-algoritmo-y-qué-hacer-con-la-mochila)
9. [Guion de exposición (10 minutos)](#9-guion-de-exposición-10-minutos)
10. [Tabla de números para tener a mano](#10-tabla-de-números-para-tener-a-mano)

---

## 1. El juego en 1 minuto

**Objetivo:** llegar a la **salida** (naranja) antes de que el **monstruo** (rojo) te alcance.

**Reglas y mecánicas** (todas en `DungeonGenerator.kt`):

| Mecánica | Cómo funciona en el código |
|---|---|
| Mapa | Grid de 35 columnas × 22 filas. `terrain[fila][col]` guarda **solo el costo de entrar** a la celda: 0 = pared, 1 = suelo, 3 = lodo, 5 = agua. Jugador, monstruo, salida y tesoros se guardan aparte. |
| Movimiento | D-pad de 4 direcciones (`MainActivity.kt`). Chocar con una pared no gasta turno. |
| **Terreno = tiempo** | Entrar a una celda de costo k gasta k turnos, **para los dos**. Si tú entras al lodo, el monstruo se mueve 3 veces (`playTurn`). Si el monstruo entra al lodo, se queda atascado 2 turnos más; en el agua, 4 más (`moveEnemy`, `enemyStuck = costo − 1`). |
| Monstruo | Cada turno libre corre Dijkstra hasta ti y avanza **una** celda por la ruta más barata (`moveEnemy`). Si pisa tu celda, o tú caminas hacia la suya, pierdes. |
| **Monstruo dormido** | Al empezar duerme H turnos (punto gris). H se calcula con la *holgura* (sección 6.2) para que, si sigues la ruta más barata, tengas al menos 4 turnos de ventaja en el punto más peligroso. |
| Inicio y salida | Empiezas en la sala con **menos pasillos** (`chooseStartRoom`). La salida está en la celda de suelo **más lejana por el camino real** (Dijkstra, `farthestFloorCell`). |
| **Tesoros** | **4 o 5 sobre la ruta más barata** a la salida (no hay que desviarse) y uno en cada sala lejos de ella (ir por ellos cuesta turnos). Peso 2–7 y valor = 2·peso + (0..8) (`placeTreasures`). De 9 a 16 tesoros por mapa. |
| **Mochila** | Capacidad **W fija desde el inicio** y visible (recuadro "Peso / W" arriba): W = 3 · peso mediano, nunca menor que el más pesado (`Knapsack.capacityFor`). Si un tesoro cabe, se recoge solo; si no, el diálogo **"¿llevar o soltar?"** te deja elegir y lo que sueltas queda en el suelo. Mientras decides, el monstruo no se mueve. |
| **Resultado de la mochila** | Al escapar, la **DP** calcula el **óptimo en retrospectiva** sobre los tesoros que viste (a 2 pasos o menos) con la misma W, y lo compara con lo que te llevaste y con el **voraz**; muestra la tabla dp. |
| **"Ver ruta"** | 3 usos por partida (`MAX_HINTS`); cada uso pinta durante 5 movimientos (`HINT_TURNS`) la ruta más barata de tu posición a la salida (Dijkstra). |
| **Modo algoritmo** | Botón "Modo algoritmo": anima cómo se generó **este** mapa: cortes del BSP, salas, Kruskal con los colores de Union-Find (las aristas rechazadas parpadean en rojo), las aristas extra punteadas y la expansión de Dijkstra hasta la salida (`AlgorithmMode.kt`). |

### Flujo de una partida y dónde entra cada algoritmo

```mermaid
flowchart TD
    A[Nuevo juego: semilla = hora actual] --> B["BSP.generate<br/>(DIVIDE Y VENCERÁS)<br/>parte el mapa, 1 sala por hoja"]
    B --> C["Kruskal.build<br/>(VORAZ)<br/>Merge Sort de aristas + Union-Find<br/>MST + aristas extra"]
    C --> D[Tallar pasillos en L<br/>y manchas de lodo/agua]
    D --> E[Jugador en la sala con menos pasillos]
    E --> F["Dijkstra desde el jugador (GRAFOS)<br/>salida = celda de suelo más lejana"]
    F --> G["placeEnemy: un Dijkstra por candidato<br/>holgura → dónde va y cuántos turnos duerme"]
    G --> H["placeTreasures: 4–5 en la ruta + 1 por sala<br/>W = 3 · mediana (Merge Sort)"]
    H --> I{Turno del jugador}
    I -->|se mueve a celda de costo k| J["El monstruo actúa k veces<br/>Dijkstra hasta el jugador, avanza 1"]
    J -->|te alcanza| L[GAME OVER]
    J --> I
    I -->|"Ver ruta"| K["Dijkstra jugador → salida<br/>(visible 5 movimientos)"]
    K --> I
    I -->|pisa un tesoro que no cabe| N["¿Llevar o soltar?<br/>(lo soltado queda en el suelo)"]
    N --> I
    I -->|llega a la salida| M["DP sobre los tesoros vistos, misma W<br/>(PROGRAMACIÓN DINÁMICA)"]
    M --> O["Comparación: tú vs DP vs voraz<br/>+ tabla dp[i][w]"]
```

En texto: **BSP → Kruskal (con Merge Sort y Union-Find) → terreno → Dijkstra para salida y monstruo → partida (Dijkstra en cada turno del monstruo y en "Ver ruta"; "llevar o soltar" con W fija) → óptimo de la mochila en retrospectiva al ganar.**
Todo depende de una sola semilla (`rng = Random(seed)`): la misma semilla da el mismo mapa.

---

## 2. BSP: divide y vencerás (Gael)

### Qué problema resuelve y qué pasaría sin él

Hay que poner **varias salas que no se solapen** dentro de un rectángulo de 35×22, repartidas por
todo el mapa. Sin BSP, la versión anterior ponía salas al azar y reintentaba si chocaban: no se
sabía cuántas salían (según los documentos, a veces 0 o 1) y podían quedar amontonadas en una
esquina.

### Cómo funciona (`BSP.kt`)

```
split(zona):
    puedeVertical   = ancho ≥ 2·8    (caben dos hojas de 8 de ancho, una al lado de la otra)
    puedeHorizontal = alto  ≥ 2·6    (caben dos hojas de 6 de alto, una encima de la otra)
    si no puede ninguna → la zona es una HOJA (caso base)
    dirección: si solo una es posible, esa; si ancho ≥ 1.25·alto, vertical;
               si alto ≥ 1.25·ancho, horizontal; si es casi cuadrada, al azar
    posición del corte: al azar, dejando ≥ 8 (o ≥ 6) a cada lado
    split(mitad 1); split(mitad 2)
placeRoom(hoja): sala de ancho y alto entre la mitad y todo el espacio libre (mínimo 3),
                 dejando 1 celda de pared en cada borde de la hoja
```

- **Dividir:** cortar la zona en dos.
- **Resolver:** cada mitad se resuelve con la misma función (recursión).
- **Caso base:** una zona que ya no admite un corte es una hoja.
- **Combinar:** la lista de salas es la unión de las salas de las dos mitades. En el código esto
  es implícito: las dos llamadas agregan sus hojas a la misma lista `leaves` y después
  `leaves.mapIndexed { placeRoom(...) }` pone una sala por hoja.

### Ejemplo resuelto a mano (semilla 1, mapa 35×22)

Este es el árbol real que produce `BSP.generate(35, 22, Random(1))` (lo imprimimos):

```
(0,0) 35×22   ancho 35 ≥ 1.25·22 = 27.5 → corte VERTICAL en la columna 13
├── (0,0) 13×22     ancho 13 < 16: solo horizontal → corte en la fila 10
│   ├── (0,0) 13×10    13 < 16 y 10 < 12 → HOJA
│   └── (0,10) 13×12   12 ≥ 12 → corte en la fila 16 (la única posición válida: 10+6)
│       ├── (0,10) 13×6   HOJA
│       └── (0,16) 13×6   HOJA
└── (13,0) 22×22    casi cuadrada → al azar: VERTICAL en la columna 25
    ├── (13,0) 12×22   → horizontal en 7 → 12×7 HOJA y 12×15 → horizontal en 16 → 12×9 y 12×6 HOJAS
    └── (25,0) 10×22   → horizontal en 13 → 10×13 → horizontal en 6 → 10×6 y 10×7 HOJAS; y 10×9 HOJA
```

Resultado: **8 cortes y 9 hojas**, es decir, 9 salas. Siempre hay *hojas − 1* cortes porque es
un árbol binario (la prueba `bsp_salasSinSolapesDentroDelMapaYCantidadRazonable` lo comprueba).

**Por qué nunca se solapan:** las hojas son rectángulos disjuntos que cubren todo el mapa (prueba
`bsp_lasHojasCubrenElMapaSinSolaparse`) y cada sala queda **estrictamente dentro** de su hoja,
con 1 celda de margen. Entre dos salas vecinas hay al menos 2 celdas de pared, y ninguna toca el
borde del mapa.

### Dónde está en el código

| Qué | Dónde |
|---|---|
| Punto de entrada | `BSP.kt: BSP.generate(cols, rows, rng, minLeafW = 8, minLeafH = 6)` |
| Recursión | `BSP.kt: split(...)` |
| Sala por hoja | `BSP.kt: placeRoom(...)` |
| Quién lo llama | `DungeonGenerator.kt: generate()`, paso 1 |
| Animación | `AlgorithmMode.kt: AlgoStep.Cut` y `AlgoStep.PlaceRoom` |

### Complejidad

- **Tiempo:** cada llamada a `split` hace trabajo O(1) (comparar, sortear el corte y agregar a la
  lista) y el árbol es binario con *h* hojas, así que tiene 2h − 1 nodos: **T = O(h)**. Poner las
  salas también es O(1) por hoja. Como recurrencia sobre el área A:
  T(A) = T(A₁) + T(A₂) + O(1), con A₁ + A₂ = A, y T(A) = O(1) si A no se puede cortar; el número de
  hojas es a lo más A / (área mínima de hoja).
- **Cota del número de salas:** una hoja mide al menos 8×6 = 48 celdas, así que h ≤ 770/48, es
  decir, **h ≤ 16** (por eso la prueba acepta de 4 a 16). **Medido en 500 mapas: de 6 a 12 salas**
  (promedio 9.8; la más común, 9 salas en 222 mapas).
- **Profundidad de la recursión:** O(log(A / área mínima)); medida: de 3 a 5 niveles de cortes.
- **Espacio:** O(h) para hojas, cortes y salas, más O(profundidad) de pila.
- **Ojo:** "tallar" las salas en el mapa (`carveRoom`) cuesta O(área de las salas) ≤ O(filas·columnas),
  pero eso ya no es el BSP, es dibujar.

### Por qué BSP y no otra cosa

| Alternativa | Qué hace | Comparación honesta |
|---|---|---|
| **Colocación aleatoria con reintentos** (la versión anterior) | Sortea un rectángulo; si choca con otro, lo descarta y prueba de nuevo | Es simple, pero no garantiza cuántas salas salen, puede gastar muchos intentos y deja huecos o amontonamientos. BSP garantiza salas sin solape **por construcción**, en O(h) y sin reintentos. |
| **Autómatas celulares** (cuevas) | Llena el mapa de ruido y aplica reglas tipo "si tienes ≥ 5 vecinos pared, eres pared" durante varias pasadas | Da cuevas orgánicas, no salas. Puede dejar zonas aisladas (hace falta un *flood fill* para unirlas o borrarlas) y no hay "salas" para conectar con Kruskal ni para poner un tesoro en cada una. Cuesta O(k·filas·columnas) para k pasadas. **Si el juego quisiera cuevas, sería mejor opción**; para salas + pasillos, BSP encaja mejor. |
| **Caminata aleatoria** (*drunkard walk*) | Un "borracho" cava celdas al azar | Siempre queda conectado, pero tampoco produce salas rectangulares ni un número controlado de ellas. |

**Cómo defender la elección:** BSP es la técnica clásica de los roguelikes para salas, garantiza
la propiedad que necesitamos (sin solapes, mapa cubierto) sin reintentos y tiene la estructura
exacta de divide y vencerás. Además, el árbol de cortes se puede dibujar (modo algoritmo).

### Preguntas difíciles del docente (con respuesta)

1. **"¿Dónde está el 'combinar'? Eso parece solo recursión."**
   El combinar es la unión de las listas de salas de las dos mitades. Es trivial, igual que en
   Quicksort (donde combinar es poner una partición junto a la otra). Divide y vencerás no exige
   que combinar sea costoso: exige dividir en subproblemas del mismo tipo, resolverlos
   recursivamente y armar la respuesta. Aquí el trabajo fuerte está en dividir, como en Quicksort.

2. **"¿Por qué O(h) y no O(n log n) como Merge Sort?"**
   Porque cada nodo del árbol hace trabajo O(1): no recorre las celdas de la zona, solo sortea un
   número. Merge Sort hace O(n) por nivel porque mezcla n elementos; aquí no hay nada que mezclar.
   Si contáramos el tallado de las celdas sería O(filas·columnas), pero eso es dibujar, no partir.

3. **"¿Qué garantiza que una hoja tenga espacio para una sala?"**
   Una hoja mide al menos 8×6 (el corte deja ≥ 8 o ≥ 6 a cada lado). Restando 1 de margen por
   lado queda ≥ 6×4, y la sala mínima es 3×3. El `require(minLeafW >= 5 && minLeafH >= 5)` asegura
   que siempre quepa al menos una sala de 3×3 con margen.

4. **"¿Por qué la regla del 1.25?"**
   Para que las zonas no queden como tiras finas: si una zona es claramente más ancha que alta, se
   corta verticalmente (y al revés). Si es casi cuadrada, se elige al azar para que los mapas
   varíen. En el ejemplo de la semilla 1, el primer corte es vertical porque 35 ≥ 1.25·22.

5. **"¿Cuántas salas como máximo y como mínimo?"**
   Cota superior por área: 770/48 → 16. Lo que se mide en 500 mapas es de 6 a 12. No calculamos una
   cota inferior exacta; la prueba solo exige al menos 4.

6. **"¿Es determinista? ¿Cómo lo prueban?"**
   Sí, dada la semilla: todo el azar sale de `rng`. La prueba `bsp_mismaSemillaMismoMapa` genera dos
   veces con la semilla 9 y compara.

7. **"¿Esto es realmente un 'problema' de divide y vencerás? No están optimizando nada."**
   Es una partición del espacio, como construir un k-d tree o un quadtree, que también son
   divide y vencerás. El problema es "repartir n regiones disjuntas que cubran el rectángulo" y se
   resuelve partiendo el problema en dos del mismo tipo. Admitirlo con naturalidad funciona mejor
   que inventar una optimización que no existe.

8. **"¿Por qué la recursión no se desborda?"**
   La profundidad es logarítmica en el área (medida: 3 a 5 niveles), muy lejos de cualquier límite
   de pila.

---

## 3. Kruskal + Union-Find + Merge Sort: voraz (rwciANA)

### Qué problema resuelve y qué pasaría sin él

Las salas del BSP están aisladas. Hay que unirlas con pasillos de forma que **todo el mapa sea
alcanzable** y sin llenar el mapa de túneles. Eso es un **árbol de expansión mínima (MST)**: el
conjunto de pasillos de largo total mínimo que conecta todas las salas. Sin Kruskal (o algo
equivalente), unir "cada sala con la siguiente" o "todas con todas" deja salas aisladas o un mapa
lleno de pasillos.

### Cómo funciona (`Kruskal.kt`, `MergeSort.kt`)

1. **Aristas:** todos los pares de salas (grafo completo). Peso = **distancia Manhattan** entre
   centros, |dx| + |dy|, que es exactamente el largo del pasillo en L que se talla (primero
   horizontal y luego vertical, `carveCorridor`).
2. **Ordenar** las aristas de menor a mayor con **nuestro Merge Sort** (`MergeSort.sort`, estable).
3. **Elección voraz:** recorrer en orden; si la arista une dos componentes distintas
   (`uf.union(a, b)` devuelve `true`), entra al MST; si no, formaría un ciclo y se descarta.
   Cuando el MST ya tiene n − 1 aristas, las que quedan se descartan directamente.
4. **Ciclos a propósito:** se recuperan las descartadas **más cortas**: el 15 % de las
   descartadas, mínimo 2 (`EXTRA_RATIO = 0.15`, `MIN_EXTRA = 2`). Como la lista de descartadas ya
   está ordenada, basta con `discarded.take(numExtra)`.

**Union-Find** (`UnionFind`): `parent[]` y `rank[]`.
- `find(x)`: sube hasta la raíz y, de paso, hace que todos los nodos del camino apunten a la raíz
  (**compresión de caminos**).
- `union(x, y)`: si tienen la misma raíz devuelve `false` (habría ciclo); si no, cuelga el árbol de
  menor rango debajo del de mayor rango (**unión por rango**).

### Ejemplo resuelto a mano

Cuatro salas con centros A(2,2), B(8,2), C(2,7) y D(9,8) (en formato columna, fila):

| Arista | Cálculo Manhattan | Peso |
|---|---|---|
| A–C | 0 + 5 | 5 |
| A–B | 6 + 0 | 6 |
| B–D | 1 + 6 | 7 |
| C–D | 7 + 1 | 8 |
| B–C | 6 + 5 | 11 |
| A–D | 7 + 6 | 13 |

Merge Sort deja: A–C 5, A–B 6, B–D 7, C–D 8, B–C 11, A–D 13.

| Paso | Arista | find de cada extremo | ¿Entra? | Union-Find después |
|---|---|---|---|---|
| 1 | A–C (5) | A, C | **Sí** | rangos iguales → parent[C] = A, rank[A] = 1 |
| 2 | A–B (6) | A, B | **Sí** | rank[A] = 1 > 0 → parent[B] = A |
| 3 | B–D (7) | find(B) = A, D | **Sí** | parent[D] = A. Ya hay n − 1 = 3 aristas |
| 4 | C–D, B–C, A–D | — | No (MST completo) | van a `discarded` en ese orden |

MST = {A–C, A–B, B–D}, peso 18. Descartadas = 3, y `numExtra = max(2, round(3·0.15) = 0) = 2`, así
que las extras son **C–D y B–C**. El mapa final tiene 5 pasillos y 2 ciclos.

### Dónde está en el código

| Qué | Dónde |
|---|---|
| Kruskal completo | `Kruskal.kt: Kruskal.build(rooms, extraRatio, minExtra)` |
| Union-Find | `Kruskal.kt: class UnionFind` (`find`, `union`) |
| Merge Sort | `MergeSort.kt: MergeSort.sort(items, comparator)` |
| Peso Manhattan | `Room.kt: manhattanTo` |
| Tallar pasillos en L | `DungeonGenerator.kt: carveCorridor` |
| Quién lo llama | `DungeonGenerator.kt: generate()`, paso 3 |
| Animación (colores de componentes) | `AlgorithmMode.kt: AlgorithmTrace.build`, paso 2 |

### Complejidad

Sea n el número de salas y E = n(n − 1)/2 el número de aristas del grafo completo.

| Paso | Costo | Por qué |
|---|---|---|
| Generar aristas | O(n²) = O(E) | dos ciclos anidados |
| Merge Sort | **O(E log E)** | log E niveles de recursión, O(E) por nivel al mezclar |
| Recorrer con Union-Find | O(E · α(n)) | dos `find` por arista; α es la inversa de Ackermann (≤ 4 en la práctica) |
| Extras | O(E) | `take` sobre una lista ya ordenada |
| **Total** | **O(E log E) = O(n² log n)** | como E ≤ n², log E ≤ 2 log n |

Espacio: O(E) para las listas de aristas y O(n) para Union-Find. Merge Sort usa O(E) de memoria
auxiliar por nivel de mezcla y O(log E) de pila.

**Números reales (500 mapas):** n de 6 a 12, así que **E de 15 a 66** aristas (promedio 44.5). Aristas
extra: de 2 a 8 (promedio 5.2). Pasillos totales: n − 1 del MST + extras, en promedio 14.0.

### Por qué Kruskal y no otra cosa

| Alternativa | Comparación honesta |
|---|---|
| **Prim** | Da un MST del mismo peso total. En un grafo **completo** (denso), Prim con matriz de adyacencia es O(n²), **asintóticamente mejor** que el O(n² log n) de Kruskal. Con n ≤ 12 la diferencia no se nota. **Nuestro argumento:** Kruskal produce como subproducto la lista de aristas descartadas **ya ordenadas**, y de ahí sacamos las aristas extra más cortas con un `take`. Además, la idea voraz (ordenar y tomar la más barata que no forme ciclo) se ve muy clara en el modo algoritmo, con los colores de Union-Find. |
| **DFS aleatorio / laberinto** | También da un árbol de expansión, pero no **mínimo**: puede unir salas lejanas con pasillos larguísimos que cruzan el mapa. No es voraz ni optimiza nada. |
| **Unir cada sala con su vecina más cercana** | No garantiza conexidad: pueden quedar dos grupos separados. |
| **Triangulación de Delaunay + MST** (lo que usan muchos roguelikes) | Reduce las aristas candidatas a O(n) antes de Kruskal. Con n ≤ 12, el grafo completo (66 aristas) es trivial y nos ahorramos implementar Delaunay. |

**Merge Sort frente al sort de Kotlin:** `sortedBy` de Kotlin (TimSort) también es O(E log E) y
también es estable. Usar el nuestro es una decisión del curso: implementar el ordenamiento y
asegurar O(n log n) en todos los casos. No vendan Merge Sort como "más rápido": no lo es.

### Preguntas difíciles del docente (con respuesta)

1. **"¿Por qué el voraz da el óptimo? Demuéstrenlo."**
   Por la **propiedad del corte**: para cualquier partición de los vértices en dos grupos, la arista
   más liviana que cruza el corte pertenece a algún MST. Cuando Kruskal acepta la arista (u, v), u y
   v están en componentes distintas. Tomemos el corte "componente de u" frente al resto: ninguna
   arista más liviana cruza ese corte, porque ya se revisaron todas y se aceptaron o unían cosas
   del mismo lado. Entonces (u, v) es segura. Argumento de intercambio: si un MST T no contiene
   (u, v), al agregarla se forma un ciclo que cruza el corte por otra arista e', con peso(e') ≥
   peso(u, v). Cambiar e' por (u, v) da un árbol que no pesa más. La prueba
   `kruskal_pesoMinimoIgualAFuerzaBruta` lo verifica contra los 125 árboles de 5 salas.

2. **"Si agregan aristas extra, ya no es un MST. ¿Para qué Kruskal?"**
   Correcto, el mapa final no es un MST, y eso es a propósito. El MST es la **columna vertebral**:
   garantiza que todo está conectado con el mínimo de pasillos. Las extras (las descartadas más
   cortas) agregan pocos ciclos baratos. Sin ciclos, entre dos salas hay un único camino y el
   monstruo te puede cerrar el paso. Medimos el efecto en una copia sin extras: el monstruo tendría
   que dormir **21.0 turnos en promedio en vez de 13.4** (máximo 75 en vez de 47) para que el juego
   siga siendo ganable (sección 6.1).

3. **"¿Por qué Manhattan y no Euclidiana?"**
   Porque el pasillo se talla en L: primero horizontal y luego vertical, y su largo en celdas es
   exactamente |dx| + |dy| (prueba `kruskal_pesoEsElLargoDelPasilloEnL`). Con Euclidiana, el MST
   minimiza algo que no es lo que se construye.

4. **"¿Para qué Union-Find si solo hay 12 salas?"**
   Con 12 salas un DFS para detectar ciclos (O(n) por arista) también funcionaría. Union-Find es la
   estructura estándar de Kruskal y hace cada consulta en O(α(n)), casi constante. Además, el modo
   algoritmo dibuja sus componentes con colores, lo que permite **ver** cómo se van uniendo.

5. **"¿Qué pasa con los empates de peso? ¿El MST es único?"**
   Con empates puede haber varios MST del mismo peso. Merge Sort es **estable**: las aristas
   empatadas conservan el orden en que se generaron (por índice de sala), así que con la misma
   semilla siempre sale el mismo MST. Cualquier ordenamiento determinista daría un MST
   determinista; lo que aporta la estabilidad es que el desempate sea predecible y fácil de
   explicar.

6. **"Cuando el MST está completo, descartan aristas sin preguntarle a Union-Find. ¿Es correcto?"**
   Sí. Con n − 1 aristas aceptadas ya hay una sola componente, así que cualquier arista que falte
   formaría un ciclo. Se ahorran las llamadas a `union`.

7. **"Un pasillo en L puede atravesar otra sala o cruzarse con otro pasillo. ¿El peso sigue siendo correcto?"**
   El peso es el largo del pasillo **aislado**. Si dos pasillos comparten celdas, se tallan menos
   celdas de las que suman los pesos. El MST minimiza la suma de los largos en L, no las celdas
   talladas exactas: es una aproximación razonable y conviene decirlo así.

8. **"¿Por qué el 15 % y mínimo 2?"**
   Es un parámetro de diseño: suficientes ciclos para que haya rutas alternativas (siempre ≥ 2,
   y la prueba `kruskal_conExtrasSigueConectadoYHayCiclo` verifica que hay ciclo en 100 mapas),
   pero pocos para que el mapa siga pareciendo una mazmorra y no una red de túneles. No sale de una
   fórmula: se eligió y se midió.

---

## 4. Dijkstra con terreno: grafos (Johan)

### Qué problema resuelve y qué pasaría sin él

El mapa es un grafo donde **cada celda transitable es un nodo** con hasta 4 vecinos, y entrar a
una celda cuesta 1, 3 o 5 turnos. Necesitamos el **camino de menor costo** (el que tarda menos
turnos), no el de menos pasos. Dijkstra se usa en **cuatro** lugares:

1. **IA del monstruo:** en cada turno libre calcula la ruta más barata hasta el jugador y avanza una celda (`moveEnemy`).
2. **"Ver ruta":** ruta más barata del jugador a la salida (`getPathToExit`).
3. **Ubicar la salida:** Dijkstra desde el jugador a **todas** las celdas; la salida va en la celda de suelo con mayor costo (`farthestFloorCell`).
4. **Balance:** un Dijkstra desde cada candidato a monstruo para calcular su holgura (`placeEnemy`, `slackFrom`).

Sin Dijkstra, con BFS, el monstruo caminaría a ciegas por el agua y el juego mediría distancias
en pasos, no en tiempo: la salida "más lejana" no lo sería de verdad y el balance no se podría
calcular.

### Cómo funciona (`Dijkstra.kt`)

```
dist[todo] = ∞; dist[inicio] = 0; cola de prioridad (min-heap) = {(0, inicio)}
mientras la cola no esté vacía:
    (d, u) = sacar el de menor d
    si d > dist[u]: continuar          ← entrada vieja (eliminación perezosa)
    si u == destino: terminar          ← early exit: dist[u] ya es definitiva
    para cada vecino v de u (arriba, abajo, izquierda, derecha) que no sea pared:
        si d + costo[v] < dist[v]:     ← RELAJACIÓN
            dist[v] = d + costo[v]; prev[v] = u; meter (dist[v], v) en la cola
camino: seguir prev desde el destino hasta el inicio y darlo vuelta
```

Detalle importante: el peso de la arista u → v es **el costo de entrar a v**. Por eso el grafo es
**dirigido**: ir de suelo a agua cuesta 5, y volver del agua al suelo cuesta 1.

### Ejemplo resuelto a mano (la prueba `dijkstra_prefiereElCaminoBaratoAunqueTengaMasPasos`)

```
        col 0   col 1   col 2
fila 0:  S(1)   agua(5)  T(1)
fila 1:   1       1       1
```

Ir de S = (0,0) a T = (0,2).

| Paso | Se saca | Relajaciones | Cola después |
|---|---|---|---|
| 1 | (0,0) d=0 | (1,0) = 0+1 = 1; (0,1) = 0+5 = 5 | (1,0):1, (0,1):5 |
| 2 | (1,0) d=1 | (1,1) = 2 | (1,1):2, (0,1):5 |
| 3 | (1,1) d=2 | (0,1): 2+5 = 7, no mejora 5; (1,2) = 3 | (1,2):3, (0,1):5 |
| 4 | (1,2) d=3 | (0,2) = 4 | (0,2):4, (0,1):5 |
| 5 | (0,2) d=4 | **es el destino → early exit** | — |

Camino: (0,0) → (1,0) → (1,1) → (1,2) → (0,2), **4 pasos con costo 4**. BFS elegiría el camino
de 2 pasos por el agua, con costo 5 + 1 = **6**.

### Dónde está en el código

| Qué | Dónde |
|---|---|
| Algoritmo | `Dijkstra.kt: Dijkstra.run(cost, start, target?)` → `Result(dist, prev, visitOrder)` |
| Reconstruir el camino | `Dijkstra.kt: Result.pathTo(end)` |
| Camino directo | `Dijkstra.kt: findPath(cost, start, end)` |
| Costo de un camino | `Dijkstra.kt: pathCost` |
| IA del monstruo | `DungeonGenerator.kt: moveEnemy()` |
| Regla de turnos | `DungeonGenerator.kt: playTurn()` |
| Salida y balance | `DungeonGenerator.kt: generate()`, pasos 6 y 7; `farthestFloorCell`, `placeEnemy`, `slackFrom` |
| "Ver ruta" | `DungeonGenerator.kt: getPathToExit()`; botón en `MainActivity.kt` |

### Complejidad

- Con min-heap (`java.util.PriorityQueue`) y eliminación perezosa, cada relajación exitosa mete
  una entrada en la cola: a lo más E entradas, cada una cuesta O(log E) al meterla y al sacarla.
  Total **O((V + E) log V)**, porque log E ≤ log V² = 2 log V.
- En el grid, cada celda tiene ≤ 4 vecinos: E ≤ 4V, así que **O(V log V)**.
- Espacio: O(filas·columnas) para `dist`, `prev` y `visitOrder`, más O(E) para la cola.
- **V real:** el grid tiene 770 celdas, pero V son solo las **transitables**: medido entre **241 y
  400** (promedio 315). De ellas, en promedio 38 son lodo y 20 son agua.
- **Cuántas veces corre:**
  - generación: 1 (desde el jugador) + **K** (uno por candidato a monstruo) → O(K · V log V), con
    K ≤ V;
  - partida: 1 por cada turno en que el monstruo está libre, y 1 por cada movimiento con "Ver ruta"
    visible.
- **Tiempo medido (laptop, JVM):** la consulta monstruo → jugador del inicio tarda unos 9 µs en
  promedio y saca de la cola 142 nodos en promedio (entre 50 y 310), gracias al early exit. Todo
  `generate()`, con los K Dijkstra del balance incluidos, tarda alrededor de 1.8 ms en promedio.

### Por qué Dijkstra y no otra cosa

| Alternativa | Comparación honesta (con mediciones) |
|---|---|
| **BFS** | Minimiza **pasos**, no costo. Solo coincide con Dijkstra si todos los pesos son iguales. Medimos en 500 mapas la ruta jugador → salida: el camino de BFS cuesta **más** que el de Dijkstra en **442 de 500** mapas, con un exceso promedio de **11.4 turnos** en esos mapas. BFS no sirve aquí. |
| **A\*** (heurística Manhattan, admisible porque cada celda cuesta ≥ 1) | Para la consulta del monstruo (de un punto a otro) **A\* es mejor**: encontró el mismo costo en 500/500 mapas expandiendo **56.7 nodos en promedio, frente a 142.1** de Dijkstra. **Pero** la generación necesita distancias desde un punto a **todas** las celdas (salida más lejana, holgura de cada candidato), y para eso A\* no aplica: no hay un destino único hacia el cual guiar la heurística. Defensa: Dijkstra resuelve los cuatro usos con una sola implementación; con V ≤ 400 y ~9 µs por consulta, la ganancia de A\* no se nota. Si el mapa fuera mucho más grande, usaríamos A\* para el monstruo. |
| **Bellman-Ford** | Correcto también, pero O(V·E). Solo hace falta si hay pesos negativos, y aquí no hay. Lo usamos **en las pruebas** como referencia (`dijkstra_conPesosIgualQueReferencia`, 60 grids aleatorios). |
| **Algoritmo de Dial** (cubetas, pesos enteros pequeños) | Con pesos en {1, 3, 5} sería O(V·5 + E), **mejor en teoría**. Es una buena respuesta si el docente pregunta por algo más rápido; no lo implementamos porque la ganancia con V ≤ 400 es despreciable. |

### Preguntas difíciles del docente (con respuesta)

1. **"¿Por qué Dijkstra es correcto? ¿Qué pasaría con pesos negativos?"**
   Invariante: cuando un nodo sale de la cola con su distancia mínima, esa distancia es
   definitiva, porque cualquier otro camino pasa por un nodo con distancia ≥ y los pesos son ≥ 0
   (aquí ≥ 1), así que no puede mejorarla. Con pesos negativos se rompe: un camino que pasa por un
   nodo "más caro" podría abaratarse después. Por eso las paredes no son peso 0 sino "no hay
   arista" (`if (w <= BLOCKED) continue`).

2. **"¿Qué es esa línea `if (d > dist[...]) continue`?"**
   La `PriorityQueue` de Java no tiene *decrease-key*. Cuando una celda mejora, se mete **otra vez**
   con la nueva distancia y la vieja queda en la cola. Al sacarla, si su d es mayor que la
   distancia actual, está desactualizada y se ignora. Por eso la cola puede tener hasta E entradas;
   la complejidad sigue siendo O(E log V).

3. **"¿El early exit no rompe nada?"**
   No: cuando el destino sale de la cola, su distancia ya es definitiva (por el invariante de la
   pregunta 1). Además, el camino reconstruido es el mismo que daría el Dijkstra completo, porque
   después de sacar un nodo su `prev` ya no cambia (solo se actualiza con mejoras estrictas).

4. **"Los costos están en las celdas, no en las aristas. ¿Cómo es un grafo con pesos?"**
   La arista u → v pesa costo(v): es un grafo **dirigido** y asimétrico (entrar al agua cuesta 5,
   salir cuesta 1). Dijkstra funciona igual sobre grafos dirigidos.

5. **"El monstruo recalcula Dijkstra en cada turno. ¿No es caro?"**
   Es O(V log V) por turno, con V ≤ 400 y unos 9 µs medidos. Hay que recalcular porque el jugador se
   mueve. Una optimización sería un solo Dijkstra **desde el jugador** sobre el grafo con las
   aristas invertidas (por la asimetría, el peso de v → u pasaría a ser costo(u)), pero no hace
   falta.

6. **"¿Cómo saben que el juego siempre se puede ganar?"**
   Con la holgura (sección 6.2): si el jugador sigue su ruta más barata, el monstruo no puede entrar
   a ninguna celda de esa ruta mientras el jugador esté ahí. La prueba
   `balance_elEnemigoEmpiezaLejosYElJuegoEsGanable` lo simula en 500 mapas y **gana 500/500**. Y
   el monstruo no es decorativo: si el jugador se queda quieto, lo atrapa en los 100 mapas probados
   (`balance_sinMoverseElEnemigoTeAtrapa`).

7. **"¿Por qué la salida en la celda más lejana por Dijkstra y no en la sala más lejana en línea recta?"**
   Porque una sala lejana en línea recta puede estar detrás de una pared, a pocos pasos de verdad.
   Con Dijkstra, la salida está a la máxima distancia **real** en turnos: medido, de 36 a 96 turnos
   (promedio 55.8), y la ruta tiene de 21 a 70 pasos. La prueba
   `generador_laSalidaEstaALaMaximaDistanciaReal` lo compara con Bellman-Ford en 200 mapas.

8. **"¿Por qué no A\*?"** Ver la tabla anterior: para el monstruo, A\* expande unas 2.5 veces menos
   nodos; para la generación, A\* no sirve. Reconocerlo suma puntos.

---

## 5. Mochila 0/1: programación dinámica (Elkin)

> Guía corta para estudiar esta parte en poco tiempo: [`GUIA_MOCHILA.md`](GUIA_MOCHILA.md).

### Qué problema resuelve en el juego

**La regla.** La mochila aguanta un peso **W fijo desde el primer turno**, y se ve arriba de la
pantalla (recuadros "Peso / W", por ejemplo 7 / 15, y "Valor"). Cada tesoro tiene un peso y un valor. Sobre la ruta más barata
a la salida hay **4 o 5 tesoros** (en 500 mapas: 4 en 251, 5 en 249), y casi nunca caben todos:
en **467 de 500** mapas lo que el jugador ve en su ruta pesa más que W.

**Durante la partida** (`DungeonGenerator.playTurn`):

- si lo que hay en la celda **cabe**, se recoge solo (no hay nada que decidir);
- si **no cabe**, se abre el diálogo **"¿llevar o soltar?"** (`KnapsackSwapDialog`): casillas con lo
  que llevas y lo nuevo; no te deja marcar algo que haga pasar W. Lo que desmarcas **queda en el
  suelo** de esa celda (`rearrange`) y puedes volver por ello. Mientras decides, el monstruo no se
  mueve y el diálogo no gasta turnos.

**Al salir** (`MainActivity.onPlayerMove`, caso `WON`): la DP resuelve la mochila 0/1 sobre los
tesoros que **viste** (los que tuviste a 2 pasos o menos, sin atravesar paredes: lista `seen`) con la
**misma W**. Eso es el **óptimo en retrospectiva**: lo mejor que podías haberte llevado con lo que
pasó por tu lado. La pantalla final (`KnapsackResultDialog`) compara tres cosas: **lo que te
llevaste**, el **óptimo (DP)** y el **voraz** por valor/peso, y muestra la tabla dp con la
reconstrucción en verde.

**Son dos problemas distintos, y conviene decirlo así:**

| | Durante la partida | Al salir |
|---|---|---|
| Quién decide | El jugador | La DP |
| Qué sabe | Solo lo que ya vio: **no sabe qué viene** | **Todos** los tesoros que vio |
| Tipo de problema | Mochila **online** | Mochila 0/1 clásica (**offline**) |
| ¿Hay un algoritmo exacto? | No: ningún algoritmo garantiza el óptimo sin conocer el futuro | Sí: la DP, O(n·W) |

**Sin la DP** no habría con qué medir la decisión del jugador. No se puede usar el voraz como
referencia porque se equivoca: sobre los tesoros vistos falla en **199 de 500** mapas.

### Cómo se fija W (`Knapsack.capacityFor`)

```
pesos = Merge Sort de los pesos de TODOS los tesoros del mapa
mediana = pesos[n / 2]
W = max(3 · mediana, peso más grande)
```

- **3 · mediana:** caben "unos 3 tesoros típicos". En la ruta hay 4 o 5, así que hay que elegir.
  Medido: W vale en promedio **3.05 veces** el peso promedio de los tesoros del mapa.
- **Mediana y no promedio:** un tesoro muy pesado no infla W.
- **Nunca menor que el más pesado:** cualquier tesoro cabe solo, así que el diálogo nunca ofrece algo
  imposible de llevar. En la práctica casi no se activa (1 de 500 mapas).
- **Con la semilla 1:** pesos ordenados 2 2 3 3 4 **5** 5 6 6 6 7 (11 tesoros), mediana = 5, W = 15.
- **Valores reales:** W va de **7 a 21** (promedio 13.7; W = 12 en 197 mapas y W = 15 en 204). La cota
  teórica sale del código: el peso va de 2 a 7, así que W va de 3·2 = 6 a 3·7 = 21.

Los tesoros (`placeTreasures`) tienen peso 2–7 y valor = 2·peso + (0..8). Los livianos suelen rendir
más por kilo y los pesados valen más en total: así lo más valioso no siempre es lo obvio.

### Cómo funciona la DP (`Knapsack.kt`)

**Subproblema:** dp[i][w] = el mejor valor usando **solo los primeros i tesoros** con capacidad w.

```
dp[0][w] = 0                                                  (sin tesoros, valor 0)
dp[i][w] = dp[i−1][w]                                         si pᵢ > w     (no cabe)
dp[i][w] = max( dp[i−1][w],  dp[i−1][w − pᵢ] + vᵢ )           si pᵢ ≤ w     (lo dejo / lo llevo)
respuesta: dp[n][W]
```

En palabras: para cada tesoro i y cada capacidad w hay dos opciones. **Lo dejo:** me quedo con lo
mejor que ya tenía con los i − 1 anteriores. **Lo llevo:** gano vᵢ, pero solo me quedan w − pᵢ para
los anteriores, y lo mejor que se puede hacer con eso ya está calculado una fila arriba.

**Reconstrucción** (`reconstruct`): desde (n, W) hacia arriba. Si dp[i][w] ≠ dp[i−1][w], el valor
cambió al agregar el tesoro i, así que se tomó: se anota y w −= pᵢ. Si son iguales, no se tomó.

**Voraz (para comparar)** (`greedy`): ordenar por valor/peso de mayor a menor con nuestro Merge Sort
(comparando v₁·p₂ con v₂·p₁ para no usar decimales) y meter cada tesoro si todavía cabe.

### Ejemplo resuelto a mano (3 tesoros)

Tesoros: **Corona** (p = 3, v = 30), **Cáliz** (2, 18), **Espada** (2, 18). Capacidad **W = 4**.

La tabla tiene 4 filas (0 a 3 tesoros) y 5 columnas (w = 0 a 4). La fila 0 es todo 0.

**Fila 1, Corona (3, 30):**
- w = 0, 1, 2: la Corona no cabe → se copia la fila de arriba: 0.
- w = 3: max(dejarla = dp[0][3] = 0, llevarla = dp[0][0] + 30 = 30) = **30**.
- w = 4: max(0, dp[0][1] + 30 = 30) = **30**.

**Fila 2, Cáliz (2, 18):**
- w = 0, 1: no cabe → 0.
- w = 2: max(dp[1][2] = 0, dp[1][0] + 18 = 18) = **18**.
- w = 3: max(dp[1][3] = 30, dp[1][1] + 18 = 18) = **30**.
- w = 4: max(dp[1][4] = 30, dp[1][2] + 18 = 18) = **30**.

**Fila 3, Espada (2, 18):**
- w = 0, 1: no cabe → 0.
- w = 2: max(dp[2][2] = 18, dp[2][0] + 18 = 18) = **18**.
- w = 3: max(dp[2][3] = 30, dp[2][1] + 18 = 18) = **30**.
- w = 4: max(dp[2][4] = 30, dp[2][2] + 18 = **36**) = **36**. ← aquí la DP descubre que dos tesoros
  chicos valen más que la Corona.

| i \ w | 0 | 1 | 2 | 3 | 4 |
|---|---|---|---|---|---|
| 0: — | 0 | 0 | 0 | 0 | 0 |
| 1: Corona (3, 30) | 0 | 0 | 0 | 30 | 30 |
| 2: Cáliz (2, 18) | 0 | 0 | 18 | 30 | 30 |
| 3: Espada (2, 18) | 0 | 0 | 18 | 30 | **36** |

(La tabla la imprimimos con `Knapsack.solve` y coincide.)

**Reconstrucción** desde (3, 4):
1. dp[3][4] = 36 ≠ dp[2][4] = 30 → **se llevó la Espada**; w = 4 − 2 = 2.
2. dp[2][2] = 18 ≠ dp[1][2] = 0 → **se llevó el Cáliz**; w = 2 − 2 = 0.
3. dp[1][0] = 0 = dp[0][0] → la Corona **no** se llevó.

**Óptimo: Cáliz + Espada = 36** (peso 4).

**El voraz:** valor/peso de la Corona = 10, del Cáliz = 9, de la Espada = 9. Toma la Corona (peso 3),
le queda 1 de espacio y ya no cabe nada: **30 < 36**. Falla porque los tesoros no se pueden partir.

### Un caso real del juego (semilla 1)

Siguiendo la ruta más barata, el jugador ve 4 tesoros en este orden, con **W = 15**:
Cáliz (6, 17), Tiara (6, 16), Daga (3, 13) y Reliquia (7, 20).

- Cáliz, Tiara y Daga caben (6 + 6 + 3 = 15) y se recogen solos. La Reliquia (7) ya no cabe: se abre
  "¿llevar o soltar?".
- **Óptimo (DP):** Cáliz + Tiara + Daga = **46**. Si el jugador se queda con lo que tiene, se lleva el
  óptimo.
- **Voraz:** ordena Daga (4.33), Reliquia (2.86), Cáliz (2.83), Tiara (2.67). Toma Daga y Reliquia
  (peso 10) y ya no cabe ni el Cáliz ni la Tiara: **33**. Pierde 13 de valor.
- La tabla tiene (4 + 1)·(15 + 1) = **80 celdas**.

### Dónde está en el código

| Qué | Dónde |
|---|---|
| Capacidad W | `Knapsack.kt: capacityFor(items)` (mediana con `MergeSort.sort`); se llama al final de `DungeonGenerator.placeTreasures` |
| Tabla | `Knapsack.kt: buildTable(items, capacity)` |
| Reconstrucción | `Knapsack.kt: reconstruct(...)` |
| DP completa | `Knapsack.kt: solve(...)` → `KnapsackResult(table, best)` |
| Voraz | `Knapsack.kt: greedy(...)` (usa `MergeSort.sort`) |
| Tesoros en el mapa | `DungeonGenerator.kt: placeTreasures` (4–5 en la ruta, `ROUTE_TREASURES_MIN/MAX`; uno por sala lejos de ella) |
| Recoger o pedir decisión | `DungeonGenerator.kt: pickUpTreasures` (privada) → `pending` y `TurnResult.mustDecide` |
| Llevar o soltar | `DungeonGenerator.kt: rearrange(keep)`, `treasuresHere()` |
| Tesoros vistos | `DungeonGenerator.kt: markSeen()` (BFS de `SEEN_RADIUS = 2` pasos que no cruza paredes) → `seen` |
| Al ganar | `MainActivity.kt: onPlayerMove`, caso `WON`: `Knapsack.selectionOf(seen, …)` y `Knapsack.solve(seen, capacity)` |
| Pantallas | `KnapsackDialogs.kt: KnapsackSwapDialog` (en la partida) y `KnapsackResultDialog` + `DpTable` (al salir) |
| Pruebas | `mochila_dpIgualAFuerzaBruta` (300 casos), `mochila_tablaClasica`, `mochila_elVorazFalla`, `mochila_capacidadFijaParaUnosTresTesoros`, `tesoros_cuatroOCincoSobreLaRutaOptimaYMasDeLosQueCaben`, `tesoros_seRecogenAlPisarlos`, `tesoros_soltarDejaElTesoroEnElSueloYRespetaW`, `mochila_dpEnRetrospectivaIgualAFuerzaBruta` (200 partidas) |

### Complejidad

- **Tabla:** (n + 1)·(W + 1) celdas, O(1) cada una → **tiempo O(n·W), espacio O(n·W)**.
- **Reconstrucción:** O(n). **Voraz:** O(n log n) por el Merge Sort.
- **W:** `capacityFor` cuesta O(T log T) por el Merge Sort, con T = tesoros del mapa. Corre una vez
  por mapa.
- **Los n y W reales:**
  - **W** de 7 a 21 (promedio 13.7); cota del código: 6 ≤ W ≤ 21.
  - **n = tesoros vistos.** Si sigues la ruta, n = 4 o 5, y la tabla tiene **de 48 a 132 celdas**
    (promedio 81). Si te desvías, n puede crecer hasta el total del mapa: medido de 9 a 16 tesoros por
    mapa, y la tabla nunca pasaría de **330 celdas** (máximo medido si se vieran todos).
  - Tiempo medido (laptop, JVM): una DP de 6 tesoros con W = 21 tarda unos **0.3 µs**.
- **Ahorro de memoria posible:** con un solo arreglo de W + 1 (recorriendo w de mayor a menor) el
  espacio baja a O(W), pero se pierde la tabla para reconstruir y mostrar. Por eso guardamos la tabla
  completa.
- **Pseudo-polinomial:** O(n·W) depende del **valor** de W, no de su tamaño en bits (log W). La
  mochila 0/1 es NP-difícil; la DP es rápida porque aquí W es chico.

### Por qué DP y no otra cosa

| Alternativa | Comparación honesta |
|---|---|
| **Voraz por valor/peso** | O(n log n). Óptimo en la mochila **fraccionaria** (se puede partir un ítem), pero **no** en la 0/1. En el juego, sobre los tesoros vistos, **falla en 199 de 500 mapas** (ejemplo: semilla 1, 33 contra 46). Por eso no sirve como referencia. |
| **Voraz por valor** o **por peso** | Peores en general. En el ejemplo de 3 tesoros, "el más valioso primero" toma la Corona (30) y falla; "el más liviano primero" acierta (Cáliz + Espada) solo porque aquí los livianos valen mucho, y falla en cuanto un liviano vale poco. |
| **Fuerza bruta** (2ⁿ subconjuntos) | O(2ⁿ·n). **Siendo honestos: con n = 4 o 5 son 16 o 32 subconjuntos y es instantánea.** La DP no gana por velocidad en este juego. La defendemos porque: (1) **escala**: si te desvías n llega a 16 (65 536 subconjuntos) y la tabla sigue en ≤ 330 celdas; con 40 tesoros 2⁴⁰ es inviable y n·W sigue siendo chico; (2) da la **tabla**, que el juego muestra con la reconstrucción y explica el porqué del óptimo; (3) es la técnica del curso. La fuerza bruta se usa **en las pruebas** para validar la DP. |
| **Ramificación y poda** | Exacta y a menudo rápida, pero exponencial en el peor caso y más difícil de explicar. |

### Preguntas difíciles del docente (con respuesta)

1. **"¿Por qué W = 3 × la mediana?"**
   Queremos que quepan unos 3 tesoros típicos y que en la ruta haya 4 o 5: así siempre hay que
   elegir (lo visto no cabe entero en 467/500 mapas). Mediana y no promedio para que un tesoro muy
   pesado no infle W. Y W ≥ el más pesado, para que cualquier tesoro se pueda llevar solo. Es un
   parámetro de diseño, no un resultado teórico; lo medimos: W ≈ 3.05 tesoros promedio. Lo
   importante es que **W no se elige para que el voraz falle**: se fija al empezar, igual para todos.

2. **"Si el voraz a veces coincide con el óptimo, ¿para qué la DP?"**
   Coincide en 301 de 500 mapas, pero **no se sabe cuándo** sin calcular el óptimo. La DP da el
   óptimo siempre y lo **certifica**; el voraz solo da una respuesta que puede ser buena. En los otros
   199 mapas el voraz pierde valor (en la semilla 1, 13 puntos).

3. **"¿Por qué el óptimo es en retrospectiva y no durante el juego?"**
   Porque durante el juego el jugador **no sabe qué tesoros vienen**. La DP necesita conocer todos
   los ítems de antemano; con información parcial calcularía "lo mejor hasta ahora", que puede ser
   malo después. Al salir ya se conocen todos los vistos y la DP da la cota exacta: nadie que haya
   visto esos tesoros pudo llevarse más con esa W. Por eso el jugador **nunca** le gana a la DP
   (la prueba `mochila_dpEnRetrospectivaIgualAFuerzaBruta` lo comprueba en 200 partidas).

4. **"¿Esto es online u offline?"**
   Las dos cosas, en momentos distintos. Lo que hace el **jugador** es una mochila **online**: decide
   ítem por ítem sin conocer el futuro; para ese problema no existe un algoritmo que garantice el
   óptimo. Lo que hace la **DP** es la versión **offline**: con todos los ítems conocidos. La
   comparación final mide cuánto le costó al jugador no conocer el futuro. (Como dato: un jugador que
   en cada diálogo elige lo mejor de lo que tiene a mano llega al óptimo en 388 de 500 mapas y saca en
   promedio el 97 % del óptimo; uno que nunca cambia nada, en 167 de 500.)

5. **"O(n·W) parece polinomial. ¿La mochila es fácil?"**
   No. Es **pseudo-polinomial**: W ocupa log W bits en la entrada, así que n·W es exponencial en el
   tamaño de la entrada (si W = 10⁹, la tabla es enorme). La mochila 0/1 es NP-difícil. En el juego
   W ≤ 21 y la tabla tiene a lo más unos cientos de celdas.

6. **"Con 4 o 5 tesoros, la fuerza bruta es instantánea. ¿Para qué la DP?"**
   Decirlo sin rodeos: por velocidad, en este juego, no hace falta. Hace falta porque escala (si el
   jugador se desvía, n llega a 16), porque da la **tabla** que se muestra y explica el óptimo, y
   porque es la técnica del curso. Las pruebas usan la fuerza bruta para verificar la DP.

7. **"¿Cuál es la subestructura óptima? ¿Dónde se solapan los subproblemas?"**
   Si S es óptima para (i, w): si i ∉ S, S es óptima para (i − 1, w); si i ∈ S, S − {i} es óptima
   para (i − 1, w − pᵢ) (si hubiera algo mejor, se cambia y S mejoraría: "cortar y pegar"). El
   solapamiento: dp[i−1][w'] lo usan dp[i][w'] (dejar) y dp[i][w' + pᵢ] (llevar). La recursión
   ingenua repite los mismos (i, w) hasta 2ⁿ veces; la tabla calcula cada uno una vez.

8. **"¿Por qué solo los tesoros 'vistos' (a 2 pasos) y no todos los del mapa?"**
   Porque compararte con tesoros que estaban al otro lado del mapa no sería justo: ir por ellos
   cuesta turnos y te expone al monstruo. "Visto" = lo que podías agarrar con un desvío corto. Los
   tesoros que soltaste también cuentan (ya estaban vistos). Si sigues la ruta, los vistos son
   exactamente los 4 o 5 de la ruta.

9. **"¿La mochila afecta si ganas o pierdes?"**
   No, y es su punto más débil (sección 8). El diálogo no gasta turnos y el valor no cuenta para
   ganar. La decisión sí ocurre durante el juego y con W conocida, pero no tiene costo en tiempo. La
   mejora natural es el "botín con tiempo" (sección 8.3, propuesta C).

10. **"¿Por qué el voraz funciona en la fraccionaria y no en la 0/1?"**
    En la fraccionaria, el ítem de mejor valor/peso siempre está en una solución óptima: cambiar una
    fracción de algo peor por algo mejor nunca baja el valor. En la 0/1 no se puede partir: tomar la
    Corona deja un hueco de 1 que nada llena, y el intercambio ya no funciona.

---

## 6. Decisiones de diseño que hay que saber defender

### 6.1 Las aristas extra que forman ciclos

**Qué es:** después del MST se agregan las descartadas más cortas (15 %, mínimo 2).

**Por qué:** en un árbol hay **un único camino** entre dos salas. Si el monstruo está en ese
camino, no hay escapatoria. Con ciclos hay rutas alternativas y el jugador puede rodearlo.

**Medición** (en una copia del proyecto sin extras, misma semilla, 500 mapas):

| | Con extras (juego actual) | Sin extras (solo MST) |
|---|---|---|
| Pasillos promedio | 14.0 | 8.8 |
| Turnos que duerme el monstruo (promedio) | **13.4** | **21.0** |
| Máximo de turnos dormido | 47 | 75 |
| Gana el jugador que sigue su ruta | 500/500 | 500/500 (porque duerme más) |

Es decir, sin ciclos el juego sigue siendo ganable **solo porque el monstruo duerme mucho más**.

**Si el docente dice "eso ya no es un MST, es trampa":** "Correcto, el mapa final no es un MST y
no pretende serlo. El MST garantiza la conexidad con el mínimo de pasillos. Las extras son una
decisión de diseño sobre ese esqueleto, y las tomamos de la lista que Kruskal ya dejó ordenada.
Eso es aprovechar el algoritmo, no reemplazarlo."

### 6.2 Por qué el monstruo duerme y cómo se calcula la holgura

**El problema:** la salida es la celda **más lejana**, así que la ruta del jugador cruza casi todo
el mapa. Cualquier sala lejana donde pongas al monstruo queda "adelante". Sin ventaja inicial, el
juego sería imposible en muchos mapas.

**La cuenta** (`placeEnemy`, `slackFrom`):

- dP(c) = costo de Dijkstra del jugador a la celda c. El jugador, siguiendo su ruta, entra a c y se
  queda ahí mientras el monstruo hace costo(c) movimientos, es decir, hasta el turno dP(c).
- dE(c) = costo de Dijkstra del monstruo a c. El monstruo **entra** a c, como pronto, en el turno
  H + dE(c) − costo(c) + 1, donde H es el número de turnos que duerme.
- No hay choque si el monstruo llega después de que el jugador se fue:
  H + dE(c) − costo(c) + 1 > dP(c), es decir, **H + [dE(c) − costo(c) − dP(c)] ≥ 0** para toda c de la ruta.
- **holgura(e) = min sobre c de la ruta de (dE(c) − costo(c) − dP(c)).**

**Ejemplo resuelto y verificado.** Un pasillo de 6 celdas de suelo, con el jugador en c0, la
salida en c5 y el monstruo dos celdas abajo de c3:

```
c0 c1 c2 c3 c4 c5      fila 0 (P en c0, salida en c5)
          x1           fila 1
          E            fila 2 (monstruo)
```

| celda | c0 | c1 | c2 | c3 | c4 | c5 |
|---|---|---|---|---|---|---|
| dP | 0 | 1 | 2 | 3 | 4 | 5 |
| dE | 5 | 4 | 3 | 2 | 3 | 4 |
| dE − 1 − dP | 4 | 2 | 0 | **−2** | −2 | −2 |

Holgura = −2, así que hace falta H ≥ 2. Lo simulamos con el motor real del juego: con H = 0 o 1 el
jugador **pierde en el paso 3**; con H = 2 o 3 **gana en el paso 5**. La fórmula es exacta. El
juego usa H = max(0, 4 − holgura) = 6, para dejar 4 turnos de margen.

**Cómo elige dónde ponerlo:**

1. Candidatos: celdas de suelo de salas que no sean la inicial, **fuera de la ruta** (si duerme
   sobre la ruta, el jugador choca con él) y a una distancia real de al menos el 40 % de la de la
   salida.
2. Se elige el candidato de **mayor holgura**; los empates se sortean con la semilla.
3. H = max(0, SAFETY_MARGIN − holgura), con SAFETY_MARGIN = 4.

**Medido en 500 mapas:** duerme de 0 a 47 turnos (promedio 13.4); en **73 mapas no necesita
dormir**; holgura de −43 a 27. La salida está en promedio a 55.8 turnos.

**Por qué la garantía es fuerte:** dE es la cota **inferior** del tiempo de llegada del monstruo,
**sin importar su estrategia**. Aunque el monstruo jugara de forma perfecta (y no solo persiguiendo
la posición actual), no podría entrar antes a ninguna celda de la ruta. Tampoco te alcanza por
detrás, porque para eso tendría que entrar a tu celda, y esa también es una celda de la ruta.

**Si el docente dice "dormir al monstruo es trampa":** "No es arbitrario: H es el **mínimo**
necesario para que el juego sea ganable más 4 turnos de margen, y sale de una cota demostrable con
dos Dijkstra. En 73 de 500 mapas no duerme nada. La alternativa era ponerlo más lejos o más lento,
pero la salida ya es la celda más lejana y no queda dónde. Dormir es una mecánica clásica (el
monstruo que despierta) y el jugador la ve con el punto gris y el contador."

**Límite honesto:** la garantía vale **si sigues la ruta más barata desde el inicio**. Si te
desvías por tesoros, gastas parte de esos 4 turnos (o más). "Ver ruta" a mitad de partida muestra
la ruta más barata **desde donde estás**, pero ya no garantiza nada frente al monstruo.

### 6.3 Costo del terreno = turnos

**Regla:** entrar a una celda de costo k gasta k turnos, para el jugador y para el monstruo.

**Por qué:** así el costo de Dijkstra **es** el tiempo. Eso hace válida la holgura (todo se mide
en la misma unidad) y vuelve el terreno estratégico: si el monstruo tiene que cruzar agua, pierde 4
turnos que tú ganas. Las pruebas `terreno_elEnemigoPierdeTurnosEnElAgua` y
`terreno_elJugadorEnElLodoLeDaTresMovimientosAlEnemigo` lo comprueban.

**Si dicen "es forzado para que Dijkstra sea necesario":** "Sin pesos distintos, Dijkstra sería
BFS y lo dijimos así en la versión anterior. El terreno con costo es una mecánica común (lodo
lento, agua lenta) y con ella el camino barato es distinto del corto en 442 de 500 mapas. La regla
es la misma para los dos personajes, así que no favorece a nadie."

**Detalle:** el lodo y el agua solo se pintan sobre suelo existente (`placeTerrain`): nunca bloquean,
solo cuestan más. La prueba `terreno_hayLodoYAguaYElMapaSigueConectado` verifica en 200 mapas que
todo sigue alcanzable.

### 6.4 Cómo se fija la capacidad W de la mochila

**Qué hace:** W se fija **al generar el mapa**, antes del primer turno, y se ve siempre arriba:
W = max(3 · peso mediano de todos los tesoros del mapa, peso más grande) (`Knapsack.capacityFor`,
la mediana sale de nuestro Merge Sort). Medido: W de 7 a 21, unos 3 tesoros típicos.

**Por qué así:**
- En la ruta hay 4 o 5 tesoros y caben unos 3: el jugador tiene que decidir (lo visto no cabe entero
  en 467/500 mapas; en los otros 33 no se abre ningún diálogo).
- La mediana no se deja arrastrar por un tesoro muy pesado; el "nunca menor que el más pesado"
  garantiza que cualquier tesoro se pueda llevar solo.
- W es **la misma** para el jugador, la DP y el voraz: la comparación es justa.

**Lo que cambió (y por qué importa en la defensa):** en la versión anterior W se elegía al llegar a
la salida, entre el 30 % y el 70 % de lo recogido, y se prefería una W donde el voraz fallara. El
jugador no conocía W mientras jugaba y la elección parecía amañada. Ahora W no depende de lo que
hagas ni de si el voraz falla: **el voraz falla solo, en 199 de 500 mapas**, y cuando acierta el juego
lo dice ("Esta vez el voraz acierta, pero no siempre").

**Si el docente pregunta "¿por qué 3 y no 2 o 4?":** "Es un parámetro de diseño y lo medimos." En 500
mapas, contando cuántos de los 4–5 tesoros de la ruta caben a la vez:

| Factor | Caben en promedio | Cabe toda la ruta (no hay nada que decidir) |
|---|---|---|
| 2 · mediana | 2.24 | 1/500 |
| **3 · mediana** (el juego) | **3.05** | **33/500** |
| 4 · mediana | 3.75 | 184/500 |
| 5 · mediana | 4.22 | 368/500 |

Con 2 casi todo se reduce a "llevo dos"; con 4, en más de un tercio de los mapas no hay decisión. Con
3 hay 1.7 diálogos por partida en promedio (de 0 a 4) para un jugador que sigue su ruta.

### 6.5 Otras decisiones

| Decisión | Por qué | Defensa |
|---|---|---|
| Jugador en la sala con **menos pasillos** | Es un extremo del mapa (como la entrada de una mazmorra), así la salida queda al fondo | Antes era "la sala más grande" según un Merge Sort por área que no servía para nada; se quitó |
| Salida en la celda **de suelo** más lejana | No puede quedar dentro del agua | `farthestFloorCell` filtra `terrain == FLOOR` |
| "Ver ruta": 3 usos de 5 movimientos | Si fuera ilimitado, el juego se jugaría solo | Es una ayuda escasa: hay que decidir cuándo usarla |
| Tesoros colocados **después** del monstruo | Los 4–5 de la ruta están **sobre** ella (no hay desvío) y los de las salas, a más de 2 pasos: no cambian el balance; ir por los lejanos es riesgo del jugador | Ver `generate()`, paso 8; la prueba de balance sigue en 500/500 |
| El diálogo "llevar o soltar" no gasta turnos | Decidir no debe castigar al jugador con el monstruo | `playTurn`: el diálogo se abre después del paso; el D-pad no responde mientras está abierto |
| Caminar hacia el monstruo = perder | Si no, el jugador podría "atravesarlo" | Prueba `generador_caminarHaciaElEnemigoEsPerder` |
| Mapa separado de las posiciones | Antes el monstruo "borraba" la salida al pisarla | Prueba `generador_elEnemigoNoBorraLaSalida` |

---

## 7. Errores e incoherencias encontrados

En el código no encontramos bugs que rompan el juego: las 32 pruebas pasan y las simulaciones
coinciden con lo que dicen los comentarios. Lo que había eran **diferencias entre los documentos y el
código**, algunos comentarios desactualizados y algo de código muerto. Estado al 30/11:

| # | Dónde | Qué decía | Qué hace el código / qué se midió | Estado |
|---|---|---|---|---|
| 1 | `CAMBIOS.md` | "rama `mejoras-elkin`" | La rama es `mejoras` | Corregido |
| 2 | `CAMBIOS.md` | Número de pruebas de una versión vieja | Contadas de nuevo: 31 `@Test` en `AlgoritmosTest.kt` + 1 en `ExampleUnitTest.kt` = **32** | Corregido |
| 3 | `CAMBIOS.md` (fila 10) | "W se fija al salir según lo recogido" | Era la primera versión; hoy W es fija desde el inicio (fila 12) | Corregido |
| 4 | `README.md` / este documento | "W ≤ 34" como cota | 34 era el máximo **medido** con la mecánica vieja, no una cota. Hoy la cota sale del código: 6 ≤ W ≤ 21 (peso 2–7, W = 3·mediana); medido 7–21 | Corregido |
| 5 | `README.md` | "n suele ser 5–8 tesoros vistos" | Siguiendo la ruta, n = 4 o 5 (251 y 249 de 500 mapas) | Corregido |
| 6 | `README.md` | "V = 770" | 770 = 35×22 son **todas** las celdas; V (transitables) mide de 241 a 400. 770 sirve solo como cota | Corregido |
| 7 | `README.md` | "exactamente 4 turnos de ventaja" | Son **al menos** 4: holgura + H = 4 en 434 de 500 mapas y llega a 27 cuando el monstruo no necesita dormir. La prueba usa `>=` | Corregido |
| 8 | `memory.md` | Nombraba la función vieja que elegía W al salir | Esa función ya no existe; W la calcula `Knapsack.capacityFor` al generar | Corregido |
| 9 | `memory.md` (tabla de pruebas) | "BSP: 4–16 salas" | Es el rango que **acepta** la prueba; lo real es 6–12 | Aclarado |
| 10 | `Knapsack.kt` (comentario de cabecera) | "n ≤ ~12 tesoros vistos, W ≈ 6–21, a lo más unas 300 celdas" | W 6–21 está bien. Pero n puede llegar al total de tesoros del mapa (medido hasta **16**) y la tabla hasta **330** celdas; siguiendo la ruta, n = 4–5 y ≤ 132 celdas | Pendiente (es código; no lo tocamos) |
| 11 | `DungeonGenerator.kt` (`placeEnemy`, comentario) | "duerme lo justo para que [...] tenga SAFETY_MARGIN turnos de ventaja" | Exacto solo cuando H > 0; si la holgura ya es > 4, H = 0 y la ventaja es mayor | Pendiente (comentario) |
| 12 | `DungeonGenerator.kt: generate()` | `val farthestRoom = ...` | Variable calculada que **no se usa** (código muerto) | Pendiente |
| 13 | `Room.kt`, `Kruskal.kt` | `area()`, `overlaps()`, `buildCorridors()` | `area()` no se usa; `overlaps()` y `buildCorridors()` solo en las pruebas | Pendiente |
| 14 | `DungeonGenerator` | Tamaño por defecto 40×25 | El juego usa 35×22 (`newDungeon`). No es un error, pero los números de la exposición son de 35×22 | Nota |

No pudimos verificar dos afirmaciones de los documentos porque se refieren a versiones anteriores:
"la versión vieja podía dar 0 o 1 sala" y "la prueba encontró el bug de la semilla 168".
Repítanlas solo como historia del proyecto.

---

## 8. ¿Qué tan natural es cada algoritmo? (y qué hacer con la mochila)

### 8.1 Puntaje de 1 a 5

| Algoritmo | Nota | Motivo |
|---|---|---|
| **BSP** | **5** | Es *la* técnica clásica para generar salas en roguelikes. Resuelve un problema real (salas sin solape que cubran el mapa) y sin ella el mapa no existe. Única debilidad: su "combinar" es trivial, lo que hay que saber explicar. |
| **Kruskal + Union-Find** | **4** | Conectar salas con un MST es estándar y la elección Manhattan = largo del pasillo es muy limpia. Baja un punto porque el resultado final **no** es un MST (las extras) y porque Merge Sort está por exigencia del curso (el sort de Kotlin haría lo mismo). |
| **Dijkstra con terreno** | **5** | El más natural: IA del monstruo, ayuda, ubicación de la salida y una garantía demostrable de que se puede ganar. Pesos reales y medidos (BFS falla en 442/500 mapas). |
| **Mochila 0/1** | **3** (antes 2) | La decisión ahora ocurre **durante** la partida, con W conocida. Sigue sin afectar si ganas o pierdes. Ver el análisis siguiente. |

### 8.2 La mochila: ¿encaja o es forzada? (reevaluada)

Antes le dimos **2 de 5**: la decisión llegaba cuando el juego ya había terminado y W se elegía
después, a medida, donde el voraz fallaba. Con la mecánica nueva lo medimos otra vez, simulando 500
partidas de un jugador que sigue su ruta más barata.

**Lo que mejoró:**

1. **La decisión ocurre jugando.** W se ve desde el primer turno y el jugador decide en el diálogo
   "¿llevar o soltar?" sin conocer lo que viene, como en cualquier juego con inventario limitado.
   Hay **1.7 diálogos por partida** en promedio (de 0 a 4); solo en 33 de 500 mapas cabe todo y no
   hay que decidir.
2. **W ya no está amañada.** No depende de lo que recogiste ni de si el voraz falla. El voraz falla
   solo, en **199 de 500** mapas, y cuando acierta el juego lo dice.
3. **La decisión importa.** Sobre los mismos tesoros vistos:

   | Cómo decide el jugador | Se lleva el óptimo | % del óptimo (promedio) |
   |---|---|---|
   | Elige lo mejor de lo que tiene a mano en cada diálogo | 388/500 | 97.2 % |
   | Voraz por valor/peso en cada diálogo | 281/500 | 94.6 % |
   | Nunca cambia nada (deja lo nuevo) | 167/500 | 90.4 % |
   | Al azar | 147/500 | 88.6 % |

   Hay diferencia entre decidir bien y decidir mal, y la DP la mide.
4. **Lo soltado queda en el suelo** y se puede volver por ello: es una decisión con consecuencias
   reales dentro del mapa, no una casilla en una pantalla final.

**Lo que sigue débil (dicho con honestidad):**

1. **No afecta si ganas o pierdes.** El diálogo no gasta turnos y el valor no cuenta para ganar. Es
   el punto más débil y el que un docente exigente va a señalar.
2. **La DP no juega por ti.** Lo que decide el jugador es una mochila *online*; la DP resuelve la
   versión *offline* y solo sirve para calificar al final. Es correcto (y es una buena respuesta en
   la exposición), pero la DP no cambia nada durante la partida.
3. **Las instancias son chicas.** Con n = 4 o 5 la decisión se puede hacer a ojo (decidir "lo mejor
   de lo que tengo a mano" ya da el 97 % del óptimo) y la fuerza bruta es instantánea.

**Veredicto:** sube de **2 a 3**. Ya es una mecánica del juego y no un examen al final, y la
comparación es honesta. No llega a 4 porque la mochila no tiene costo en tiempo ni riesgo: se puede
ignorar y ganar igual.

### 8.3 Formas de integrar la programación dinámica de manera más natural

#### Propuesta A: W fija y visible desde el inicio, con decisiones mientras se juega (IMPLEMENTADA)

Es la versión actual (commits `b79412e` a `24b078f`). Diferencias con lo que habíamos propuesto:
W = 3 · mediana (no el 40 % del total) y el óptimo se calcula sobre los tesoros **vistos** (no
sobre todos los del mapa), para no comparar al jugador con tesoros a los que nunca se acercó. Además
se pusieron 4–5 tesoros **sobre** la ruta para que la decisión aparezca jugando normal. Quitó la
crítica de "W elegida después"; quedó pendiente lo de no afectar la partida.

#### Propuesta B: armería antes de entrar (10–14 h)

- **Idea:** antes de la partida eliges equipo con una mochila de capacidad W. Por ejemplo: botas
  (el lodo te cuesta 1), balsa (el agua te cuesta 2), somnífero (+6 turnos de sueño del monstruo),
  mapa (+1 uso de "Ver ruta"). Cada objeto tiene peso y un **valor en turnos ganados en este mapa**,
  calculado con Dijkstra. La DP sugiere la mejor carga y lo que elijas **afecta la partida**.
- **Qué cambia:** pantalla nueva de armería; los costos de terreno pasan a depender de quién
  camina; cálculo de valores con Dijkstra; nuevas reglas en `playTurn`/`moveEnemy`; pruebas nuevas.
- **Problema serio:** los valores **no son aditivos** (botas y balsa juntas no ahorran la suma de
  lo que ahorra cada una si la ruta cambia), y la mochila 0/1 supone valores aditivos. Es la más
  "gamer", pero es la más cara y la que más preguntas difíciles abre.

#### Propuesta C (mejora futura recomendada): "botín con tiempo", donde la capacidad son los turnos de ventaja (8–12 h)

- **Idea:** el recurso escaso real del juego es el **tiempo**, no el peso. El jugador tiene
  holgura + H turnos de ventaja (lo que ya calcula `placeEnemy`). Cada tesoro tiene un **costo de
  desvío** en turnos, calculado con Dijkstra:
  dᵢ = dist(jugador, tesoro) + dist(tesoro, salida) − dist(jugador, salida).
  Elegir qué tesoros ir a buscar sin que te alcance el monstruo es **exactamente una mochila 0/1**:
  peso = turnos de desvío, valor = valor del tesoro, capacidad = turnos de ventaja.
- **Por qué es la más natural:**
  - la decisión **afecta si ganas o pierdes**, que es justo lo que le falta a la versión actual;
  - W no se elige: es la holgura que ya se calcula con la fórmula demostrada (sección 6.2);
  - une las cuatro técnicas: BSP pone las salas, Kruskal los caminos, Dijkstra da los pesos y la
    capacidad, y la DP decide;
  - **la matemática es exacta para la ruta:** si el jugador se retrasa D turnos en total, la
    condición de la sección 6.2 pasa a ser H + holgura − D ≥ 0. Mientras la suma de los desvíos sea
    ≤ W, el monstruo no lo alcanza **en las celdas de la ruta**.
- **Límites honestos:**
  - durante el desvío el jugador sale de la ruta; esas celdas necesitan su propio chequeo (un
    Dijkstra desde el monstruo por tesoro, para descartar los desvíos inseguros);
  - dos tesoros en la misma zona cuestan menos juntos que separados. Sumar los desvíos es una cota
    **conservadora**: el plan de la DP nunca es más arriesgado de lo calculado;
  - hoy la ventaja es chica: holgura + H = 4 en 434 de 500 mapas (promedio 4.8, máximo 27). Habría
    que subir `SAFETY_MARGIN` (por ejemplo, a 10–15) para que valga la pena elegir. Dato medido con
    los tesoros actuales: el desvío va de 0 a 64 turnos (promedio 6.2); 2489 de 6216 tesoros tienen
    desvío 0 (los 2250 de la ruta y algunos más) y 3505 tienen desvío ≤ 4. Los que están fuera de la
    ruta cuestan 9.8 turnos en promedio.
- **Qué cambia en el código:**
  - `Knapsack.kt`: **nada** en `buildTable`/`reconstruct`/`solve`; `capacityFor` se reemplazaría por
    `capacity = enemySlack + enemySleep`;
  - `DungeonGenerator.kt`: calcular el costo de desvío de cada tesoro (un Dijkstra por tesoro,
    O(T·V log V)), volver configurable `SAFETY_MARGIN` y filtrar los desvíos inseguros;
  - UI: mostrar "ventaja: X turnos" y el costo de cada tesoro, y comparar tu botín con el plan de la
    DP;
  - pruebas: simular que **seguir el plan de la DP gana** en 500 mapas, como la prueba de balance.

### 8.4 Recomendación

**Para mañana:** exponer la versión actual (propuesta A ya implementada) y mencionar la propuesta C
en una frase como mejora futura. No hay tiempo para implementarla y probarla bien.

**Cómo defender la versión actual** (para Elkin):
> "La mochila aguanta W desde el inicio, unos 3 tesoros, y en tu ruta hay 4 o 5: tienes que decidir
> qué llevar y qué soltar sin saber qué viene, que es una mochila online. Al salir, la DP resuelve la
> versión offline con todo lo que viste y te dice cuánto te faltó para el óptimo. W no la elegimos
> para que el voraz falle: falla solo, en 199 de 500 mapas. Sabemos que hoy la mochila no afecta si
> ganas o pierdes; la mejora natural es el 'botín con tiempo': usar los turnos de ventaja como
> capacidad y los desvíos calculados con Dijkstra como pesos."

Reconocer la debilidad y tener la mejora pensada suele valer más que negarla.

---

## 9. Guion de exposición (10 minutos)

Preparar antes: el celular o emulador con la app. El juego usa la hora como semilla, así que no se
puede elegir un mapa: si en la partida en vivo el voraz acierta, decirlo ("esta vez acierta, pero
falla en 199 de 500 mapas") y mostrar el caso de la semilla 1 (sección 5) o el ejemplo de 3 tesoros.

| Min | Quién | Qué mostrar en pantalla | Qué decir |
|---|---|---|---|
| 0:00–1:30 | Elkin (intro) | Pantalla del juego: mapa, leyenda, D-pad, recuadro "Peso / W" arriba | Objetivo, terreno = turnos, monstruo, tesoros y mochila con W fija. "Cada técnica del curso tiene un rol que, si se quita, rompe el juego." Mostrar el diagrama de flujo de la sección 1. |
| 1:30–3:30 | Gael | **Modo algoritmo**: los cortes blancos y las salas | Dividir/caso base/combinar, la regla del 1.25 y por qué no hay solapes. O(h), con 6–12 salas. Frente a: colocación aleatoria y autómatas celulares. |
| 3:30–5:30 | rwciANA | Modo algoritmo: aristas de Kruskal coloreadas por componente, rechazadas en rojo, extras punteadas | Merge Sort por peso Manhattan, Union-Find, propiedad del corte. Por qué las extras (13.4 frente a 21.0 turnos de sueño). O(E log E), con E ≤ 66. Frente a: Prim (decirlo honestamente) y DFS. |
| 5:30–7:30 | Johan | Modo algoritmo: expansión de Dijkstra y ruta final. Después volver al juego, pulsar "Ver ruta", meterse al lodo y mostrar que el monstruo avanza 3 | Grafo dirigido por costo de entrada, cola de prioridad, early exit. BFS falla en 442/500. Holgura y monstruo dormido: 500/500 partidas ganables. Frente a: A\* (decir para qué sería mejor). |
| 7:30–9:30 | Elkin | Jugar siguiendo la ruta: los tesoros que caben se recogen solos; cuando uno no cabe, abrir "¿llevar o soltar?" y soltar algo (queda en el suelo). Llegar a la salida y mostrar "Tú / Óptimo / Voraz" con la tabla | W = 3·mediana (Merge Sort), fija y visible; 4–5 tesoros en la ruta y caben unos 3. Durante el juego decides sin conocer el futuro (online); al salir la DP resuelve la versión offline sobre lo que viste. Recurrencia "lo dejo / lo llevo", reconstrucción (celdas verdes), O(n·W) con n = 4–5 y W ≤ 21 (≤ 132 celdas), pseudo-polinomial. El voraz falla en 199/500. Debilidad honesta: no afecta si ganas; mejora futura "botín con tiempo". |
| 9:30–10:00 | Todos | Tabla resumen de complejidades (sección 10) | Cierre: las 32 pruebas, incluidas las comparaciones con fuerza bruta (mochila en 300 casos y en 200 partidas) y Bellman-Ford. |

Consejos:
- Si la partida en vivo sale mal, el modo algoritmo se puede repetir con "Repetir" y adelantar con "Final".
- No digan "exactamente 4 turnos" (son al menos 4), ni "V = 770" (son las celdas totales; transitables, 241–400).
- No digan que W "se fija al salir": eso era la versión anterior. Hoy W es fija desde el inicio.

---

## 10. Tabla de números para tener a mano

Mapa de 35×22, semillas 1 a 500, salvo que se indique otra cosa.

| Dato | Valor | Fuente |
|---|---|---|
| Salas | 6 a 12 (promedio 9.8; cota teórica ≤ 16) | medición |
| Niveles de cortes del BSP | 3 a 5 | medición |
| Aristas candidatas E | 15 a 66 | n(n−1)/2 |
| Aristas extra | 2 a 8 (promedio 5.2) | medición |
| Pasillos totales | 14.0 en promedio (8.8 sin extras) | medición |
| V (celdas transitables) | 241 a 400 (promedio 315) | medición |
| Lodo / agua por mapa | 38 / 20 celdas en promedio | medición |
| Distancia a la salida | 36 a 96 turnos (promedio 55.8); 21 a 70 pasos | medición |
| Turnos que duerme el monstruo | 0 a 47 (promedio 13.4); no duerme en 73 mapas | medición y prueba de balance |
| Jugador que sigue su ruta | gana 500/500 | prueba `balance_...` |
| BFS frente a Dijkstra | BFS cuesta más en 442/500 (+11.4 turnos en promedio) | medición |
| A\* frente a Dijkstra (consulta del monstruo) | 56.7 frente a 142.1 nodos, mismo costo 500/500 | medición |
| Tiempo de Dijkstra (monstruo → jugador) | ~9 µs (laptop, JVM) | medición |
| `generate()` completo | ~1.8 ms (laptop, JVM) | medición |
| Ventaja del jugador (holgura + H) | al menos 4: es 4 en 434/500, hasta 27 | código y medición |
| Tesoros por mapa | 9 a 16 (promedio 12.4); peso 2–7, valor 2·peso + (0..8) | código y medición |
| Tesoros sobre la ruta | 4 en 251 mapas, 5 en 249 | código y medición |
| W de la mochila | 7 a 21 (promedio 13.7; 12 en 197 mapas, 15 en 204); cota del código 6–21; ≈ 3.05 tesoros | código y medición |
| Lo visto no cabe entero | 467/500 mapas (siguiendo la ruta) | simulación |
| Diálogos "llevar o soltar" por partida | 1.7 en promedio (0 a 4) | simulación |
| n (tesoros vistos) siguiendo la ruta | 4 o 5; tabla de 48 a 132 celdas (promedio 81) | simulación |
| Tabla si se vieran todos los tesoros | ≤ 330 celdas (medido) | medición |
| Voraz < óptimo (tesoros vistos) | 199/500 | simulación |
| Jugador que elige lo mejor a mano | óptimo en 388/500; 97.2 % del óptimo | simulación |
| Jugador que nunca cambia nada | óptimo en 167/500; 90.4 % del óptimo | simulación |
| Tiempo de la DP (6 tesoros, W = 21) | ~0.3 µs (laptop, JVM) | medición |

| Algoritmo | Cuándo corre | Tiempo | Espacio |
|---|---|---|---|
| BSP | 1 vez por mapa | O(h) | O(h) |
| Merge Sort (aristas) | 1 vez por mapa | O(E log E) | O(E) |
| Kruskal + Union-Find | 1 vez por mapa | O(E log E), α(n) por operación | O(E + n) |
| Dijkstra | generación (1 + K veces), cada turno libre del monstruo, "Ver ruta" | O(V log V) | O(V) |
| Ubicar al monstruo | 1 vez por mapa | O(K · V log V) | O(V) |
| W de la mochila (`capacityFor`, mediana con Merge Sort) | 1 vez por mapa | O(T log T), T = tesoros | O(T) |
| Llevar o soltar (`rearrange`) | en cada diálogo | O(n) | O(n) |
| Mochila DP (óptimo en retrospectiva) | al ganar | O(n·W) | O(n·W) |
| Voraz (comparación) | al ganar | O(n log n) | O(n) |
