# Guía rápida: la mochila 0/1 (para exponer)

> Para estudiar en una hora. El detalle completo está en `EXPLICACION.md`, sección 5.

## 1. La idea en 3 líneas

1. La mochila aguanta un peso **W** fijo, y en tu camino hay más tesoros de los que caben.
2. Mientras juegas decides qué llevar y qué soltar, **sin saber qué viene después**.
3. Al salir, la **programación dinámica (DP)** calcula lo mejor que podías haberte llevado con lo
   que viste, y el juego te compara con eso y con un método "voraz" que a veces se equivoca.

## 2. La analogía

Vas a un buffet con un plato chico. Vas viendo las bandejas una por una y no sabes qué hay más
adelante: a veces dejas algo y después te arrepientes. Al final, alguien que vio **todas** las
bandejas te dice: "con ese plato, lo mejor era esto". Tú eres el jugador; ese alguien es la DP.

## 3. La regla de la DP, en palabras: "lo llevo o lo dejo"

Armamos una tabla: **dp[i][w]** = lo mejor que puedo conseguir mirando solo los primeros *i*
tesoros, con una mochila que aguanta *w*.

Para cada tesoro hay dos opciones:

- **Lo dejo:** me quedo con lo mejor que ya tenía sin él → `dp[i−1][w]`.
- **Lo llevo** (solo si cabe): gano su valor, pero me queda menos espacio para los demás →
  `valor + dp[i−1][w − peso]`.

Me quedo con la mayor de las dos. Cada casilla usa casillas de la fila de arriba que **ya están
calculadas**: por eso no se repite trabajo. Eso es programación dinámica.

## 4. Ejemplo resuelto paso a paso

Tesoros: **Corona** (peso 3, valor 30), **Cáliz** (2, 18), **Espada** (2, 18). Mochila: **W = 4**.

**El voraz** ordena por "valor por kilo": Corona 30/3 = **10**, Cáliz 18/2 = 9, Espada 18/2 = 9. Mete
la Corona (peso 3), le sobra 1 kilo y ya no entra nada. **Total: 30.**

**La DP** llena la tabla fila por fila (columnas = capacidad w de 0 a 4):

| tesoros considerados \ w | 0 | 1 | 2 | 3 | 4 |
|---|---|---|---|---|---|
| ninguno | 0 | 0 | 0 | 0 | 0 |
| + Corona (3, 30) | 0 | 0 | 0 | 30 | 30 |
| + Cáliz (2, 18) | 0 | 0 | 18 | 30 | 30 |
| + Espada (2, 18) | 0 | 0 | 18 | 30 | **36** |

Cómo salen las casillas importantes:

- **Fila Corona, w = 3:** dejarla = 0; llevarla = 30 + (lo mejor con 0 kilos) = 30 → **30**.
- **Fila Cáliz, w = 2:** dejarlo = 0; llevarlo = 18 + 0 = 18 → **18**.
- **Fila Cáliz, w = 4:** dejarlo = 30 (la Corona); llevarlo = 18 + (lo mejor con 2 kilos solo con la
  Corona = 0) = 18 → **30**.
- **Fila Espada, w = 4:** dejarla = 30; llevarla = 18 + (lo mejor con 2 kilos, fila de arriba = 18) =
  **36** → **36**. Aquí la DP descubre que dos tesoros chicos valen más que la Corona.

**¿Qué se llevó?** Se lee la tabla desde abajo a la derecha:
1. 36 es distinto del 30 de arriba → la **Espada** se llevó; quedan 4 − 2 = 2 kilos.
2. En la fila Cáliz, w = 2: 18 es distinto del 0 de arriba → el **Cáliz** se llevó; quedan 0 kilos.
3. En la fila Corona, w = 0: 0 igual a 0 → la Corona no.

**Resultado: Cáliz + Espada = 36. El voraz da 30.** El voraz falla porque los tesoros no se pueden
partir. Si se pudieran partir (la Corona y medio Cáliz = 30 + 9 = 39), el voraz sí sería el mejor:
eso es la mochila *fraccionaria*.

## 5. Cómo se ve en el juego

- Arriba está el recuadro **"Peso / W"** (por ejemplo 7 / 15). W = 3 × el peso mediano de los
  tesoros del mapa (la mediana se saca ordenando con nuestro Merge Sort): caben unos 3 tesoros.
- En tu ruta hay **4 o 5 tesoros** (rombos dorados). Si uno cabe, se recoge solo.
- Si **no cabe**, sale **"No cabe: ¿llevar o soltar?"**: marcas qué te llevas; lo que sueltas queda en
  el suelo y puedes volver por ello. Mientras decides, el monstruo no se mueve.
- Al llegar a la salida sale la pantalla **"Mochila 0/1"**: **Tú**, **Óptimo (DP)** y **Voraz**, y la
  tabla dp con el camino de la reconstrucción en verde.
- Ejemplo real (semilla 1, W = 15): en la ruta aparecen Cáliz (6, 17), Tiara (6, 16), Daga (3, 13) y
  Reliquia (7, 20). Óptimo = Cáliz + Tiara + Daga = **46**. El voraz toma Daga y Reliquia = **33**.

## 6. Guion de 2 minutos

> "La cuarta técnica es programación dinámica, con la mochila 0/1. La mochila aguanta un peso W que
> se ve desde el inicio: tres veces el peso mediano de los tesoros, calculado con Merge Sort. En tu
> camino hay 4 o 5 tesoros y caben unos 3, así que tienes que decidir.
>
> *(Mostrar el diálogo.)* Cuando algo no cabe, eliges qué llevar y qué soltar. Lo difícil es que no
> sabes qué viene después: es una decisión sin información completa.
>
> *(Llegar a la salida.)* Al salir, la DP mira hacia atrás con todos los tesoros que viste. Llena
> esta tabla: cada casilla dice lo mejor que se puede lograr con los primeros i tesoros y capacidad
> w. Para cada tesoro hay dos opciones: lo dejo, o lo llevo y uso el espacio que me queda. Me quedo
> con la mejor. La respuesta está abajo a la derecha, y siguiendo las casillas verdes hacia arriba
> sabemos qué tesoros forman el óptimo.
>
> Cuesta O(n·W): aquí n es 4 o 5 y W como máximo 21, así que son menos de 140 casillas. Es
> pseudo-polinomial, porque depende del valor de W.
>
> ¿Por qué no voraz? Porque falla: por ejemplo, la corona rinde más por kilo, pero el cáliz y la
> espada juntos valen más. En 500 mapas simulados, el voraz falla en 199.
>
> Una limitación honesta: la mochila no decide si ganas o pierdes. Como mejora futura, la capacidad
> serían los turnos de ventaja sobre el monstruo y el peso de cada tesoro, los turnos que cuesta
> desviarse a buscarlo."

## 7. Las 5 preguntas más probables

1. **¿Por qué W = 3 × la mediana?**
   Para que quepan unos 3 de los 4 o 5 tesoros de la ruta y siempre haya que elegir. Se usa la
   mediana porque un tesoro muy pesado no la mueve; y W nunca es menor que el tesoro más pesado, así
   que cualquiera se puede llevar solo.

2. **Si el voraz a veces acierta, ¿para qué la DP?**
   Porque no sabes cuándo acierta sin calcular el óptimo. La DP siempre da el óptimo; el voraz acierta
   en 301 de 500 mapas y falla en 199.

3. **¿Por qué el óptimo se calcula al final y no durante el juego?**
   Porque durante el juego no se sabe qué tesoros vienen. La DP necesita conocer todos los tesoros.
   Al final ya se conocen y la DP dice lo mejor posible con lo que viste. Por eso nunca le puedes
   ganar a la DP.

4. **¿Esto es online u offline?**
   El jugador resuelve la versión **online** (decide sin ver el futuro). La DP resuelve la versión
   **offline** (con todo a la vista). La diferencia entre los dos es lo que te costó no conocer el
   futuro.

5. **¿O(n·W) es polinomial?**
   No del todo: es **pseudo-polinomial**. Depende del valor de W, no de cuántos dígitos tiene. Si W
   fuera mil millones, la tabla sería gigante. La mochila 0/1 en general es NP-difícil; aquí es rápida
   porque W es chico (como máximo 21).
