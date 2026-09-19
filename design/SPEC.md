# Centro multimedia local — especificación de diseño

App Android de reproducción de archivos locales. Escanea carpetas que el usuario
señala, deduce si son películas o series, saca temporada y episodio del nombre de
cada fichero, y recuerda por dónde se quedó cada cosa.

Este documento es la fuente de verdad del diseño. Los 21 HTML de `pantallas/` son
la referencia visual exacta: si algo aquí y el HTML no coinciden, **manda el HTML**
para lo visual y **manda este documento** para el comportamiento.

Objetivo de producto: lo que hace Kodi, pero usable. Las dos cosas que lo
diferencian de un reproductor cualquiera son (1) el reconocimiento de nombres con
corrección manual que se recuerda, y (2) que «por donde lo dejaste» es lo primero
que se ve.

---

## 1. Principios

1. **Reanudar es la acción principal.** La pantalla de inicio existe para que el
   usuario siga viendo lo que dejó a medias con un solo toque.
2. **La app nunca escribe en los archivos del usuario.** Solo lee. No mueve, no
   renombra, no borra. Esto se dice explícitamente en la primera apertura.
3. **Cuando el escáner duda, pregunta; no adivina en silencio.** Todo lo dudoso va
   a «Revisar coincidencias», y la corrección se guarda como regla de carpeta.
4. **Los errores dicen qué pasa y qué hacer.** Nunca «error al reproducir».
5. **Funciona sin conexión.** Los metadatos en línea son un extra, no un requisito.
6. **Sin cuenta ni nube.** Todo vive en el teléfono; el progreso se exporta a mano.

---

## 2. Sistema visual

### 2.1 Color

Tema oscuro único (no hay tema claro). Los valores con alfa van sobre `bg`.

| Rol | Valor | Uso |
|---|---|---|
| `bg` | `#0A0B0E` | fondo de toda la app |
| `bgPlayer` | `#060809` | fondo del reproductor |
| `surface` | `#FFFFFF` al 4,5 % | tarjetas y filas de lista |
| `surfaceRaised` | `#FFFFFF` al 6 % | elemento seleccionado, cabeceras |
| `surfaceSheet` | `#15181D` | hoja inferior (opaca) |
| `surfaceGlass` | `#FFFFFF` al 10 % + blur 18-22 | botones sobre imagen, barras |
| `navBar` | `#0C0E12` al 78 % + blur 22 | barra inferior y cabecera fija |
| `border` | `#FFFFFF` al 8 % | borde de tarjeta |
| `borderStrong` | `#FFFFFF` al 14 % | borde de control sobre imagen |
| `textPrimary` | `#F4F5F7` | títulos y texto principal |
| `textHi` | `#FFFFFF` | titulares display |
| `textSecondary` | `#C2C8D0` | subtítulos con peso |
| `textMuted` | `#A8AEB8` | metadatos |
| `textFaint` | `#8A919B` | etiquetas de sección, terciario |
| `textDisabled` | `#6E7681` | iconos de chevron, deshabilitado |
| `accent` | `#8B9CFF` | acción principal, selección, foco |
| `onAccent` | `#0A0B0E` | texto sobre accent |
| `resume` | `#FF9E7A` | progreso de reproducción, avisos, «te quedaste aquí» |
| `success` | `#6FE3C4` | archivo identificado, visto |

**Regla de uso de los dos acentos:** `accent` es *lo que puedes tocar*
(botón primario, pestaña activa, foco de mando, barra de búsqueda del reproductor).
`resume` es *dónde te quedaste* (barra de progreso, «quedan 22 min», insignias de
pendiente, avisos de dudoso). No se mezclan.

Contraste: todo texto cumple 4,5:1 sobre su fondo (3:1 a partir de 24 px).
`textFaint` es el mínimo permitido para texto; por debajo, solo decoración.

### 2.2 Tipografía

- **Display:** Bricolage Grotesque, pesos 700 y 800, `letter-spacing` de −0,02 a
  −0,035 em según tamaño (cuanto más grande, más negativo).
- **Texto:** Manrope, pesos 400 a 800.
- En Android: usar Downloadable Fonts de Google Fonts, o empaquetar los `.ttf`.
  Fallback de métricas parecidas si fallan: display → serif del sistema; texto →
  `sans-serif`.

| Estilo | Tamaño / interlineado | Peso | Familia | Uso |
|---|---|---|---|---|
| `displayXl` | 40 / 1,0 | 800 | display | titular de la primera apertura |
| `displayL` | 34 / 1,02 | 800 | display | héroe de inicio |
| `displayM` | 25-27 / 1,03 | 800 | display | título de pantalla, ficha |
| `displayS` | 19-21 / 1,0 | 700-800 | display | cabecera de sección, título de hoja |
| `titleRow` | 17 / 1,2 | 700 | display | título en TV |
| `body` | 13,5-14 / 1,5 | 500 | texto | sinopsis, párrafos |
| `label` | 13-13,5 | 600-700 | texto | filas de ajustes, botones |
| `labelStrong` | 14,5-15,5 | 800 | texto | botones primarios |
| `caption` | 11-12 | 500-600 | texto | metadatos, duraciones |
| `overline` | 10 / ls 0,15 em | 800 | texto | etiquetas de sección en mayúsculas |
| `mono` | 11-11,5 | 600 | monoespaciada | nombres de archivo y rutas |

Los nombres de archivo **siempre** en monoespaciada. Es lo que permite leer un
`S01E02` de un vistazo.

### 2.3 Forma y espaciado

- Radios: póster 10, miniatura 11-12, tarjeta 14, tarjeta grande 16-18,
  hoja inferior 24 (solo esquinas superiores), pastilla/chip 999.
- Margen lateral de pantalla: **16 dp** (24 dp en la primera apertura, 64 dp en TV).
- Separación entre tarjetas de una lista: 8-10 dp. Entre secciones: 20-26 dp.
- Sombra de póster: `0 10 24 rgba(0,0,0,0.45)`; de póster grande: `0 16 34 rgba(0,0,0,0.55)`.

### 2.4 El fondo difuminado

Es la seña de identidad. En inicio, ficha de película y ficha de serie:

1. Capa de arte: la carátula del título en primer plano, escalada para cubrir el
   ancho, **desenfoque de 56-70 dp**, recortada a los 420-470 dp superiores.
2. Capa de velo: degradado vertical de `rgba(10,11,14,0.30)` arriba a `#0A0B0E`
   abajo, con el punto de opacidad 0,90 al 76 % de la altura.
3. El contenido va encima; los botones sobre esta zona usan `surfaceGlass`.

En horizontal el velo es **horizontal** (de opaco a la izquierda a translúcido a la
derecha) más un velo vertical suave en el borde inferior.

Los HTML simulan esa carátula con manchas de color radiales porque no hay imágenes
reales; en la app la fuente es el póster.

### 2.5 Tamaños mínimos

- Zona tocable: **44 dp** mínimo; filas de ajustes y de navegación, 48 dp.
- Barra inferior: 74 dp de alto, 4 destinos, icono 21 dp + etiqueta 10,5 dp.
- Riel lateral en horizontal: 76 dp de ancho.

---

## 3. Componentes

Nombres sugeridos para los Composables. Cada uno aparece en varias pantallas y
debe existir una sola vez.

| Componente | Descripción | Aparece en |
|---|---|---|
| `PosterCard` | Carátula vertical 2:3 con título compuesto encima si no hay imagen, + línea de metadatos debajo. Tamaños: 92×138 (fila), 112×168 (rejilla), 104×156 y 116×174 (ficha) | Inicio, Biblioteca, Buscar, fichas |
| `ContinueCard` | Miniatura 16:9 con botón de play centrado, insignia `T2 · E04` arriba a la derecha si es episodio, y **barra de progreso de 3 dp en el borde inferior** en color `resume` | Inicio, Inicio horizontal, TV |
| `EpisodeRow` | Miniatura 108×61 + `E04 · Título` + estado. Tres estados: visto (check apagado, texto `textSecondary`), en curso (fondo `surfaceRaised`, barra de progreso, «Quedan N min» en `resume`), sin ver (normal, con icono de descarga a la derecha) | Ficha de serie, TV serie |
| `SectionHeader` | Título display S + botón «Ver todo» con chevron | Inicio, Biblioteca |
| `Overline` | Etiqueta de sección en mayúsculas, `textFaint` | todas |
| `FilterChip` | Pastilla 32-34 dp. Activo: fondo `accent` 16 % + borde `accent` + texto `accent`. Inactivo: fondo blanco 6 % + borde blanco 10 % + `textMuted` | Biblioteca, Buscar, Carpeta |
| `SegmentedTabs` | Contenedor de 4 dp de relleno con pastillas internas; la activa con fondo `accent` sólido y texto `onAccent` | Biblioteca, Panel de pistas |
| `PrimaryPill` | Botón 48-54 dp, fondo `accent`, texto `onAccent` peso 800, radio 999 | todas |
| `GlassPill` | Botón 46-48 dp, `surfaceGlass` + `borderStrong` + blur | sobre imagen y en el reproductor |
| `SettingsRow` | Fila de 48 dp: etiqueta + valor `textFaint` + chevron, o + interruptor | Ajustes, Perfiles |
| `Switch` | Pastilla 46×28, pomo 22 dp. Encendido: fondo `accent`, pomo `bg`. Apagado: fondo blanco 16 %, pomo `#C2C8D0` | Ajustes, Perfiles |
| `FileRow` | Icono de estado 30 dp + nombre en monoespaciada + línea de detalle | Carpeta, Revisar coincidencias |
| `ScanBanner` | Tarjeta con anillo girando, ruta, botón Pausar, barra de progreso y recuento | Carpetas |
| `BottomNav` | 4 destinos: Inicio, Buscar, Biblioteca, Ajustes | todas las de nivel superior |
| `SideRail` | Versión horizontal de lo anterior, 76 dp, con logo arriba y avatar abajo | horizontal |

Iconografía: trazo de 1,7-1,8 dp, extremos redondeados, 20-21 dp. Nada de emoji.

---

## 4. Navegación

Cuatro destinos de nivel superior más un grafo de detalle.

```
inicio            → Main.dc.html            (barra inferior)
buscar            → Buscar.dc.html          (barra inferior)
biblioteca        → Biblioteca.dc.html      (barra inferior)
ajustes           → Ajustes.dc.html         (barra inferior)

pelicula/{id}     → Pelicula.dc.html        (pantalla completa, sin barra)
serie/{id}        → Serie.dc.html
reproductor/{id}  → Reproductor.dc.html (horizontal) / ReproductorVertical.dc.html
carpetas          → Carpetas.dc.html        (desde Ajustes)
carpeta/{id}      → CarpetaDetalle.dc.html  (desde Carpetas)
coincidencias     → Coincidencias.dc.html   (desde Ajustes o desde un archivo dudoso)
perfiles          → Perfiles.dc.html        (desde Ajustes o el avatar)
bienvenida        → Bienvenida.dc.html      (solo la primera vez; sin barra)
```

El reproductor cambia de disposición con la orientación, no de destino: es la misma
ruta con dos layouts. En vertical el vídeo ocupa la franja superior y debajo hay
contenido; en horizontal es pantalla completa con controles superpuestos.

---

## 5. Pantallas

Cada apartado nombra su HTML de referencia en `pantallas/`.

### 5.1 Inicio — `Main.dc.html`

La pantalla más importante. De arriba abajo:

1. **Cabecera flotante** sobre el fondo difuminado: marca + nombre de la app
   (ahora mismo el texto literal `[NOMBRE APP]`, pendiente de decidir), botón de
   enviar a otra pantalla, avatar que lleva a Ajustes.
2. **Héroe «Por donde lo dejaste»**: etiqueta overline en `accent`, título del
   título en curso a 34 dp, línea de temporada y episodio, barra de progreso en
   `resume`, tiempos a ambos lados («Quedan 22 min» / «0:29:06 / 0:51:12»), y dos
   botones: `Reanudar` (primario) y `Detalles` (cristal).
   El héroe muestra **el último elemento reproducido**, sea película o episodio.
3. **Sección Películas**: cabecera con «Ver todo»; dentro, dos filas horizontales:
   `CONTINUAR` con `ContinueCard` de 176 dp, y `TODO EL CATÁLOGO · N TÍTULOS` con
   `PosterCard` de 92 dp.
4. **Sección Series**: idéntica, más abajo (ver `InicioDesplazado.dc.html`).
5. **Barra inferior**.

Si no hay nada en curso, el héroe se sustituye por el título añadido más
recientemente y la etiqueta pasa a `RECIÉN AÑADIDO`.

### 5.2 Inicio desplazado — `InicioDesplazado.dc.html`

El mismo inicio tras desplazar. Muestra la cola del catálogo de películas, la
sección de Series completa (continuar + catálogo) y, al final, una tarjeta de
estado de la biblioteca: «3 carpetas vigiladas · última exploración hace 2 h ·
4 títulos nuevos» con botón `Explorar`. Al desplazar, la cabecera se vuelve una
barra fija con cristal.

### 5.3 Detalle de película — `Pelicula.dc.html`

Fondo difuminado, botón volver y menú. Póster 116×174 junto al título, año,
duración y calidad, y chips de género. Debajo: barra de progreso con «Te quedaste
en 0:46:12» y «Quedan 1 h 05»; botones `Reanudar`, `Desde el inicio` y marcar como
vista; sinopsis.

**Ficha técnica** (esto es lo que un reproductor local debe enseñar y los demás
esconden): cuadrícula de dos columnas con `ARCHIVO` (nombre en monoespaciada),
`VÍDEO` (códec, resolución, tamaño), `AUDIO` (pistas con idioma y canales) y
`SUBS` (idiomas disponibles, incluidos los forzados).

Cierra con una fila «De la misma carpeta».

### 5.4 Detalle de serie — `Serie.dc.html`

Igual de cabecera, con póster 104×156 y metadatos («2022–2024 · 2 temporadas ·
18 episodios», «14 de 18 vistos · quedan 3 h 12»).

- **Tarjeta de reanudar**: fila de cristal con botón de play en `accent`,
  «Reanudar T2 · E04» y «El pozo seco — quedan 22 min».
- **Selector de temporada**: pastillas T1/T2, la activa en `accent`; a la derecha,
  botón de ordenar.
- **Lista de episodios** con los tres estados de `EpisodeRow`.

### 5.5 Inicio horizontal — `InicioHorizontal.dc.html`

Riel lateral de 76 dp a la izquierda. El héroe ocupa la mitad izquierda sobre el
fondo difuminado con velo horizontal; la fila `CONTINUAR VIENDO` va abajo con
tarjetas de 148 dp. La misma información que en vertical, reorganizada: nada se
pierde al girar.

### 5.6 Reproductor horizontal — `Reproductor.dc.html`

Controles superpuestos que se autoocultan, sobre velos superior e inferior.

- Arriba: volver, serie · temporada · episodio en overline, título del episodio, y
  botones de subtítulos, audio, enviar a otra pantalla y bloquear.
- Centro: −10 s (54 dp), reproducir/pausar (78 dp), +10 s (54 dp).
- Abajo: tiempo transcurrido, barra de búsqueda (fondo, buffer y reproducido en
  `accent`, pomo blanco de 15 dp) y tiempo restante en negativo.
- Última fila: `Siguiente · E05 Marea alta`, velocidad `1,0×`, pastilla combinada
  `ES 5.1 | SUB ES`, y ajuste de pantalla.

Gestos (no dibujados, obligatorios): deslizar vertical a la izquierda = brillo, a
la derecha = volumen, doble toque en los laterales = ±10 s, arrastre horizontal =
buscar con vista previa de tiempo.

### 5.7 Reproductor vertical — `ReproductorVertical.dc.html`

El vídeo en 16:9 en la franja superior con sus controles dentro. Debajo, en la
parte oscura: título del episodio, fila de pastillas (`SUB ES`, `ES 5.1`, `1,0×`,
bloquear) y la lista **A CONTINUACIÓN** con los siguientes episodios y un acceso a
todos. El botón de arriba a la derecha gira a horizontal.

### 5.8 Buscar — `Buscar.dc.html`

Campo de búsqueda con resultados en vivo mientras se escribe, chips de ámbito
(Todo / Películas / Series / Archivos) y resultados **agrupados por tipo**:
`PELÍCULAS`, `EPISODIOS`, `ARCHIVOS`.

El grupo `ARCHIVOS` busca por nombre de fichero y es el que permite encontrar algo
que el escáner no identificó; sus filas llevan a Revisar coincidencias. La parte
coincidente del texto se resalta en `accent`.

### 5.9 Búsqueda sin resultados — `SinResultados.dc.html`

No es un callejón sin salida. Muestra: el texto buscado entre comillas, una
explicación de dónde ha mirado, una sección `QUIZÁ QUERÍAS DECIR` con la
coincidencia aproximada (tolerante a acentos y faltas), y dos salidas: mirar entre
los archivos sin identificar y volver a explorar las carpetas.

### 5.10 Biblioteca — `Biblioteca.dc.html`

Segmentado Películas / Series / Carpetas. Fila de filtros desplazable: Sin ver, En
curso, 4K, Género, Año (los dos últimos abren desplegable). Línea de recuento a la
izquierda y orden a la derecha. Rejilla de tres columnas de `PosterCard` de 112 dp
con insignia de calidad cuando es 4K.

### 5.11 Biblioteca vacía — `Vacio.dc.html`

Estado de primera vez: ilustración de tres carátulas vacías dibujadas con bordes
discontinuos, «Aquí no hay nada todavía», explicación, botón `Añadir una carpeta`,
enlace a cómo funciona el escaneo, y abajo una nota por si ya añadió una carpeta y
sigue explorando. El segmentado y la búsqueda se ven apagados.

### 5.12 Ajustes — `Ajustes.dc.html`

Cuatro grupos de `SettingsRow`:

- **Biblioteca**: Carpetas vigiladas (3) · Revisar coincidencias (insignia `resume`
  con el número de dudosos) · Explorar al abrir la app (interruptor) · Ignorar
  muestras y extras (interruptor).
- **Reproducción**: Reanudar donde lo dejé · Siguiente episodio automático · Saltar
  intro cuando esté marcada (apagado) · Decodificación (Hardware, con recurso a
  software).
- **Subtítulos y audio**: Idioma preferido (Español · luego inglés).
- **Almacenamiento**: Caché de carátulas y miniaturas (412 MB) · Perfiles y copia
  del progreso.

El avatar de la cabecera lleva a Perfiles.

### 5.13 Carpetas y escaneo — `Carpetas.dc.html`

- **Banner de escaneo en vivo** cuando hay uno corriendo: anillo girando, ruta
  actual, botón Pausar, barra de progreso en `accent` y recuento
  («412 de 1 084 archivos · 4 títulos nuevos · 2 sin identificar»).
- **Lista de carpetas vigiladas**: ruta, estado, insignia de tipo
  (Películas / Series / Mixta). Cada una abre su detalle.
- **Hoja inferior «¿Qué contiene esta carpeta?»**, que es el paso clave al añadir:
  ruta elegida en monoespaciada y tres opciones de radio — Series («busca temporada
  y episodio en cada nombre»), Películas («un archivo, un título, con su año») y
  Detectar sola («decide por los nombres y pregunta si duda»). Botón
  `Explorar esta carpeta`.

### 5.14 Carpeta · archivos en crudo — `CarpetaDetalle.dc.html`

La red de seguridad. Lista plana de ficheros con su estado real:

| Estado | Marca | Significado |
|---|---|---|
| Identificado | check `success` | emparejado con un título; muestra a qué |
| Dudoso | círculo de aviso `resume`, tarjeta con borde `resume` | el patrón es ambiguo; abre Revisar coincidencias |
| Sin identificar | interrogación `textFaint` | no se reconoce nada |
| Duplicado | icono de copia | hay otra versión del mismo episodio; botón `Elegir` |
| Subtítulo externo | icono de líneas | `.srt` enlazado a un episodio |
| Ignorado | aspa apagada | descartado por la regla de muestras |

Filtros arriba (Todos, Sin identificar, Duplicados, Sin ver) y barra inferior con
`Arreglar los N dudosos` y volver a explorar.

### 5.15 Revisar coincidencias — `Coincidencias.dc.html`

**La pantalla que justifica la app.** Lista de archivos que el escáner no supo leer
del todo, uno expandido y el resto plegados.

Tarjeta expandida:

1. Nombre del archivo en monoespaciada.
2. Confianza y motivo: «62 % de confianza — "S101" puede ser T1·E01 o T10·E1».
3. Selector de serie, y dos campos numéricos, Temporada y Episodio.
4. Casilla **«Leer "S1EE" así en toda la carpeta (23 archivos)»** — convierte una
   corrección puntual en una regla persistente para esa carpeta.
5. Botones `Guardar` y `Omitir`.

Tarjetas plegadas: nombre, conjetura con su porcentaje y dos botones,
`Es correcto` y `Corregir`. Si no hay conjetura, `Buscar título` y `Ocultar`.

Barra inferior: `Aceptar las N seguras` para despachar de golpe lo que pasa del
umbral de confianza.

### 5.16 Perfiles y copia del progreso — `Perfiles.dc.html`

Tarjeta del perfil en uso con avatar, nombre y recuento. Lista de perfiles con
avatar de inicial y descripción, más `Añadir un perfil`. Grupo de copia de
seguridad: exportar a archivo (`progreso-2026-09-18.json · 84 KB`), importar
(«une lo importado con lo que ya hay») y copia automática semanal. Cierra con la
nota de que todo vive en el teléfono.

### 5.17 Error de códec — `ErrorCodec.dc.html`

Tarjeta centrada sobre el reproductor en negro, con borde `resume`:

- Título: «No puedo con este vídeo».
- Explicación concreta del motivo: «La pista de vídeo va en AV1 a 10 bits y este
  teléfono no la descodifica por hardware. Puedo intentarlo por software, pero en
  4K probablemente se entrecorte.»
- Nombre del archivo en monoespaciada.
- Botones: `Probar por software`, `Detalles técnicos`, `Volver`.
- Pie con punto verde: «El audio y los subtítulos de este archivo sí funcionan.»

El patrón se reutiliza para cualquier fallo: **qué ha pasado, por qué, qué puedes
hacer, qué sí funciona.**

### 5.18 Panel de subtítulos y audio — `Pistas.dc.html`

Panel lateral de 372 dp sobre el reproductor, que se oscurece pero sigue en marcha.
Pestañas Subtítulos / Audio. Lista de pistas con check en `accent` en la activa y
etiqueta de origen a la derecha (`embebido`, `.srt`), más
`Abrir un .srt o .ass del teléfono`. Debajo: **Retardo** con −/+ y valor
(«−0,2 s», con la pista «Si van adelantados, réstale») y **Tamaño** S/M/L.

En vertical el mismo contenido va en una hoja inferior.

### 5.19 Tablet y Android TV — `TV.dc.html`, `TVSerie.dc.html`

1280×800. Navegación arriba en lugar de barra inferior, márgenes de 64 dp, tipos
proporcionalmente mayores (héroe a 64 dp).

**Foco de mando:** un solo elemento enfocado a la vez, con contorno de 3 dp en
`accent` y 4 dp de separación. El elemento enfocado además sube de fondo. En
`TV.dc.html` el foco está en `Reanudar`; en `TVSerie.dc.html`, en el episodio en
curso. Todo lo navegable debe ser alcanzable con las cuatro direcciones.

---

## 6. Reconocimiento de nombres

El corazón del escáner. Se aplica sobre el nombre de fichero, y la carpeta que lo
contiene actúa de contexto.

### 6.1 Limpieza previa

Antes de buscar patrones, se normaliza: puntos y guiones bajos a espacios; se
eliminan marcas de calidad (`1080p`, `2160p`, `4K`, `HDR`, `WEB-DL`, `BluRay`),
códecs (`x264`, `x265`, `HEVC`, `AV1`, `AAC`, `DTS`), idioma (`ESP`, `CAST`,
`LAT`, `VOSE`, `DUAL`) y el grupo tras el último guion (`-GRP`).

### 6.2 Patrones de episodio, por orden de confianza

| Patrón | Ejemplo | Confianza |
|---|---|---|
| `S<dd>E<dd>` | `S01E02` | alta |
| `<d>x<dd>` | `1x02` | alta |
| `S<d>\s?E<d>` | `S1 E2`, `S1E2` | alta |
| `Temporada <n> ... Cap[ítulo] <n>` | `Temporada 1 Capitulo 2` | alta |
| `E<dd>` suelto dentro de carpeta de temporada | `E02` en `.../Temporada 1/` | media-alta |
| `<d><dd>` pegado | `102`, `S101` | **baja — ambiguo** |
| Solo un número dentro de carpeta de temporada | `07.mkv` | media |

El caso `S101` es el que obliga a preguntar: puede ser T1·E01 o T10·E1. Cuando el
resto de la carpeta resuelve la ambigüedad (si hay `S102`…`S110`, es temporada 1),
se resuelve solo y sube la confianza; si no, va a Revisar coincidencias.

### 6.3 Películas

`Título (Año)` es el caso limpio. Si no hay paréntesis, se busca un año de cuatro
cifras entre 1900 y el año actual y se toma como frontera: lo anterior es el
título. Sin año, el título es el nombre limpio entero.

### 6.4 Reglas y confianza

- La **carpeta manda** cuando el nombre no dice nada: los archivos de
  `.../Series/Puerto Norte/Temporada 1/` son esa serie y esa temporada aunque el
  fichero se llame `cap 7.avi`.
- Cada emparejamiento lleva una **puntuación de confianza**. Por encima del umbral
  se acepta solo; por debajo va a Revisar coincidencias.
- Una corrección manual puede guardarse como **regla de carpeta** y se aplica a
  todos los archivos de esa carpeta, presentes y futuros.
- Se ignoran: ficheros con `sample` o `muestra` en el nombre, carpetas `Extras`,
  `Featurettes`, `Behind the Scenes`, y todo lo que empiece por punto.
- Si existe un `.nfo` o una imagen de carátula junto al archivo, tienen prioridad
  sobre la deducción del nombre.

---

## 7. Comportamiento de reproducción

- **Reanudar** guarda la posición exacta por archivo, no por título.
- Se marca como **visto al 90 %** de la duración; a partir de ahí, «Reanudar»
  pasa a «Volver a ver».
- **Siguiente episodio automático** con aviso en los últimos 20 segundos.
- **Saltar intro** solo si la marca existe (manual o detectada); apagado por
  defecto.
- Decodificación por hardware, con recurso automático a software si falla; si
  tampoco puede, pantalla de error de códec.
- Subtítulos embebidos y externos `.srt`/`.ass` de la misma carpeta y nombre; el
  retardo se ajusta en vivo y **se recuerda por archivo**.
- Audio en segundo plano, imagen en imagen y envío a otra pantalla.

---

## 8. Datos

Persistencia local, sin servidor. Entidades mínimas:

```
Carpeta(id, uri, tipo: PELICULAS|SERIES|MIXTA|AUTO, ultimaExploracion, reglas)
Archivo(id, carpetaId, ruta, nombre, tamaño, duracion, codecVideo, codecAudio,
        resolucion, pistasAudio, pistasSubtitulo, estado, confianza)
Pelicula(id, titulo, anio, sinopsis, posterCacheKey, archivoId)
Serie(id, titulo, anioInicio, anioFin)
Episodio(id, serieId, temporada, numero, titulo, archivoId)
Progreso(perfilId, archivoId, posicionMs, duracionMs, visto, actualizado)
Perfil(id, nombre, color, carpetasVisibles)
ReglaCarpeta(carpetaId, patron, interpretacion)
```

Notas de rendimiento:

- Arranque en frío por debajo de 1 s mostrando la lista en caché; el escaneo va
  después, en segundo plano, y actualiza la lista en caliente.
- Miniaturas extraídas del propio vídeo cuando no hay carátula, cacheadas en disco.
- El escaneo es incremental: solo mira lo que cambió de fecha o tamaño.

---

## 9. Pendiente de decidir

- **El nombre de la app.** Aparece como `[NOMBRE APP]` literal en todas las
  cabeceras y en la primera apertura. Sustituirlo en cuanto se decida.
- Las carátulas de los HTML son marcadores de posición con el título compuesto
  encima. En la app se sustituyen por la imagen real, y el título compuesto se
  mantiene como fallback cuando no hay carátula: es un fallback digno, no un hueco
  gris.
- Fuera de alcance de este diseño, por si aparecen más adelante: carpetas en red
  (SMB, DLNA, WebDAV), descarga de subtítulos de internet, sincronización entre
  dispositivos, widget de seguir viendo, control parental con PIN, y marcar intro y
  créditos a mano.
