# Ayuda de Let's Bend

Let's Bend escucha tu armónica por el micrófono y muestra qué nota
tocas y con qué precisión la alcanzas. Está pensada para practicar
bendings, overblows y overdraws en una armónica diatónica de diez
celdas.

## Primeros pasos

- Permite que la app use el micrófono cuando lo pida. Sin micrófono
  puede mostrar la armónica, pero no lo que tocas.
- Abre **Configuración** y elige la **Tonalidad** y la **Afinación** de
  tu armónica. La tonalidad está impresa en la armónica; la mayoría de
  las armónicas de blues tienen afinación Richter. Con la tonalidad
  equivocada, la app marca las notas equivocadas.
- Vuelve a la armónica y toca una sola nota. Su casilla se ilumina.

## La armónica

- La pantalla muestra las diez celdas en fila. Las notas sopladas están
  encima de los números y las aspiradas debajo. Más afuera están las
  notas que alcanzas con bending, y arriba y abajo del todo los
  overblows y overdraws.
- Los colores distinguen las notas: gris para las notas sopladas y
  aspiradas simples, naranja para los bendings soplados, azul para los
  bendings aspirados y magenta para overblows y overdraws.
- Mientras suena una nota, una línea recorre su casilla. En el centro
  de la casilla estás exactamente en la nota. Por encima del centro
  estás demasiado alto, por debajo demasiado bajo. La línea pasa de
  verde a rojo cuanto más te alejas.
- Toca o haz clic en una nota para verla en grande. La nota grande
  muestra también la distancia en **cents**; 100 cents son un semitono.
  Toca o haz clic otra vez para hacerla pequeña.
- La línea bajo el título muestra la afinación y la tonalidad
  elegidas.

## Favoritos

Un favorito es una armónica con su tonalidad y afinación, guardada con
un nombre.

- Abre el menú de la línea superior y elige **Gestionar favoritos**.
  Allí guardas la armónica elegida, cambias el nombre de un favorito o
  lo borras.
- El mismo menú lista tus favoritos. Elige uno para cambiar enseguida a
  esa armónica.

## Entrenamiento

El entrenamiento pide las notas de una escala, una tras otra.

- Elige una **Escala**: la escala de blues, la escala mayor, la
  pentatónica mayor, el arpegio del acorde mayor o saltos de octava.
- Elige la **Precisión** en cents. Dice lo cerca que debes estar para
  que una nota cuente: de 5 a 15 es estricto, de 20 a 30 sirve para la
  mayoría, de 35 a 45 es indulgente y un buen comienzo para bendings
  difíciles.
- Pulsa **Iniciar**. La app muestra la nota que debes tocar y lo lejos
  que estás de ella. Cuando la mantienes dentro de la precisión, llega
  la nota siguiente y el progreso avanza. **Detener** termina el
  entrenamiento.

## Configuración

- **Tonalidad** y **Afinación** describen tu armónica. Además de
  Richter hay Country, Paddy Richter, Melody Maker, Natural Minor
  (menor natural), Harmonic Minor (menor armónica), Diminished
  (disminuida), Augmented (aumentada) y Circular. Las armónicas graves
  aparecen como tonalidades "Low" y "Double Low".
- El **Tono de concierto** es la frecuencia de la nota la. El valor
  predeterminado es 442 Hz, porque muchas armónicas están afinadas algo
  por encima de los 440 Hz habituales. Pon el valor de tu armónica; si
  no, todas las notas parecerán un poco altas o bajas.
- **Alteraciones** elige si las notas se escriben con sostenidos o con
  bemoles.
- El **Algoritmo** es el método que encuentra la altura. **MPM** es el
  más rápido y el predeterminado. **YIN** es igual de fiable y muestra
  menos veces una nota mientras otra se apaga. **HYBRID** pregunta a
  los dos y muestra una nota solo cuando coinciden: el menor número de
  notas falsas, con el doble de cálculo.
- La **Confianza** dice lo seguro que debe estar el método antes de
  mostrar una nota. El valor predeterminado es 0.7. Un valor más alto
  muestra menos notas falsas pero pierde más, sobre todo en una sala
  ruidosa; un valor más bajo reacciona a más cosas, también al ruido.
- **Mostrar acorde** marca todas las notas de un acorde o de una doble
  nota que tocas y nombra la técnica. Es experimental. **Confianza de
  acorde** y **Motor de acordes** van con ello.
- **Micrófono** (escritorio) elige el aparato con el que se escucha.
  **Nota** y **Volumen** muestran lo que la app oye en este momento;
  sirven para comprobar que está elegido el micrófono correcto.
- **Mantener pantalla encendida** (Android) evita que la pantalla se
  apague mientras tocas.
- **Restablecer** devuelve todo a los valores predeterminados.

## Si la app no muestra lo que tocas

- No se ilumina nada: comprueba que el micrófono está permitido y, en
  el escritorio, que está elegido el correcto. Toca más cerca del
  micrófono.
- Se ilumina la celda equivocada: comprueba la tonalidad y la afinación
  en la configuración.
- Las notas parpadean o faltan: prueba una confianza más baja, toca
  notas sueltas y limpias, y aléjate de otras fuentes de sonido.
- Aparecen notas sin que nadie toque: prueba una confianza más alta o
  el algoritmo HYBRID.
- Todas las notas parecen algo altas o bajas: pon el tono de concierto
  de tu armónica.

## Acerca de

La pantalla Acerca de muestra la versión, abre esta ayuda y las
licencias del software con el que está hecha la app, y lleva al sitio
web del proyecto. La app de escritorio también puede buscar una versión
más nueva.

## Tus datos

El sonido del micrófono se analiza en tu dispositivo mientras tocas. No
se graba, no se guarda y no se envía a ninguna parte.
