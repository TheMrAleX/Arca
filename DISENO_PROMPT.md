# Prompt de diseño — MoviePlay (centro multimedia local para Android)

> Copia todo lo que hay debajo de la línea y pégalo en la IA de diseño.

---

## 1. Qué es la app

Diseña la interfaz completa de **MoviePlay**, una app Android que funciona como centro multimedia para archivos de vídeo **locales** (almacenados en el móvil, tablet o tarjeta SD). Es como Kodi, pero mucho más fácil de usar y con la estética de una plataforma de streaming moderna (estilo Netflix / Apple TV / Disney+), sin copiar ninguna marca.

Cómo funciona:
- El usuario añade carpetas y le dice a la app si cada una contiene **Películas** o **Series**.
- La app escanea las carpetas, reconoce los archivos por su nombre (`Serie S01E01`, `Serie 1x01`, `La Serie S101`, carpetas `Temporada 1`...), descarga carátulas, fondos y sinopsis de internet y organiza todo en una biblioteca.
- Recuerda por dónde se quedó el usuario en cada película y episodio.

La app es de uso personal: no hay cuentas, perfiles, suscripciones ni tienda. Todo el protagonismo lo tiene el contenido.

## 2. Lenguaje visual

- **Oscuro por defecto** (modo claro opcional, secundario). Fondo casi negro, nunca negro puro (`#0B0B0F` aprox.).
- **Difuminado como seña de identidad**: detrás de cada pantalla hay una versión desenfocada y oscurecida del fondo (backdrop) del contenido que está destacado o seleccionado. Cuando cambia el elemento seleccionado, el fondo cambia con un fundido suave.
- **Superficies de cristal (glassmorphism) con moderación**: barra superior, barra de navegación, menús, hojas inferiores y controles del reproductor son translúcidos con desenfoque. Las tarjetas de contenido no llevan cristal: la imagen manda.
- Un solo **color de acento** configurable (propón uno por defecto, algo cálido o vibrante que destaque sobre oscuro). Se usa en barras de progreso, botón principal, elemento activo e indicadores. Nada más.
- Tipografía sans-serif libre y moderna (Inter, Manrope o similar). Títulos grandes y con peso en las cabeceras, texto secundario en gris atenuado.
- Esquinas redondeadas (8–12 dp en tarjetas, 16–28 dp en hojas y diálogos), sombras mínimas, mucho aire.
- Movimiento: transición de elemento compartido (la carátula "vuela" de la tarjeta a la pantalla de detalle), aparición escalonada de filas, escalado sutil (1.05×) de la tarjeta enfocada o pulsada.
- Basado en **Material 3** para que se pueda implementar con Jetpack Compose, pero personalizado para que no parezca una app Material genérica.
- **Restricción técnica**: el desenfoque en tiempo real solo existe desde Android 12. Diseña también la alternativa para versiones antiguas: capa translúcida oscura (scrim) sin blur que mantenga la legibilidad.

## 3. Adaptable: vertical y horizontal

La app debe verse perfecta en las dos orientaciones y en tablet. Diseña cada pantalla principal en:

| Formato | Ancho | Navegación | Columnas de carátulas (grid) |
|---|---|---|---|
| Móvil vertical | < 600 dp | Barra inferior (bottom nav) translúcida | 3 |
| Móvil horizontal / tablet pequeña | 600–840 dp | Riel lateral izquierdo (navigation rail) | 5–6 |
| Tablet horizontal | > 840 dp | Riel lateral o barra superior | 7–8 |

- El reproductor siempre es a pantalla completa en horizontal, con bloqueo de rotación opcional.
- Zonas táctiles mínimas de 48 dp.
- Opcional pero deseable: estados de **foco** visibles (borde de acento + escalado) para poder usarse con teclado o mando en el futuro (Android TV).

## 4. Navegación principal

Cinco destinos: **Inicio · Películas · Series · Buscar · Ajustes**.

## 5. Pantallas a diseñar

### 5.1 Primera ejecución (onboarding)
1. **Bienvenida**: logo, frase corta, botón "Empezar".
2. **Permiso de almacenamiento**: explica en una frase por qué la app necesita acceso a los archivos, botón que abre el permiso del sistema. Estado de "permiso denegado" con opción de reintentar.
3. **Añadir la primera carpeta**: botón para elegir carpeta → selector de tipo con dos tarjetas grandes: **Películas** / **Series** → nombre opcional de la biblioteca. Posibilidad de añadir más carpetas antes de continuar.
4. **Escaneando**: progreso con número de archivos encontrados, carátulas que van apareciendo en mosaico mientras se identifican, botón "Ir al inicio" (el escaneo sigue en segundo plano).

### 5.2 Inicio (la pantalla más importante)
De arriba abajo:
1. **Hero "Por dónde lo dejaste"**: ocupa la parte superior (≈60 % de la altura en vertical, ≈70 % en horizontal). Fondo grande del último contenido que se estaba viendo, degradado hacia el fondo de la app. Muestra: logo o título, en series "T2 · E5 · Título del episodio", barra de progreso, "Quedan 23 min", botón principal **Reanudar** y botón secundario **Detalles**. Si hay varios contenidos a medias, se puede deslizar entre ellos (con indicadores de página).
2. **Fila "Continuar viendo"**: tarjetas horizontales 16:9 con miniatura del fotograma, barra de progreso y título. Pelis y episodios mezclados, ordenados por fecha de visionado.
3. **Sección Películas**:
   - "Tu última película" o "Películas a medias" (la última vista primero).
   - "Añadidas recientemente".
   - "Todo el catálogo" como fila con botón "Ver todo" que lleva a la biblioteca.
4. **Sección Series**:
   - "Siguiente episodio": para cada serie que se está viendo, el próximo episodio pendiente (tarjeta 16:9 con "T1 · E4").
   - "Series añadidas recientemente".
   - "Todas las series" con "Ver todo".
5. Opcional: filas por género ("Acción", "Comedia"...) generadas automáticamente.

Estados especiales del inicio:
- **Biblioteca vacía**: ilustración sencilla + botón "Añadir carpeta".
- **Escaneo en curso**: banner discreto de cristal con progreso ("Escaneando Series… 128/340").
- **Nada empezado todavía**: el hero muestra una película o serie destacada al azar con botón "Reproducir".
- Barra superior transparente que se vuelve de cristal difuminado al hacer scroll.

### 5.3 Biblioteca de Películas
- Grid de carátulas 2:3.
- Barra de filtros con chips: Todas · No vistas · Vistas · A medias; género; año; calidad (4K / 1080p / 720p).
- Orden: título, año, fecha de añadido, valoración, duración.
- Índice alfabético rápido A–Z en el lateral.
- Cambio de vista: grid de carátulas / lista compacta.
- Contador de elementos ("248 películas").

### 5.4 Biblioteca de Series
- Igual que películas, con carátula 2:3 y un distintivo con el número de episodios sin ver.
- Filtros: En curso · Sin empezar · Terminadas.

### 5.5 Detalle de Película
- Fondo a pantalla completa, difuminado y degradado; carátula nítida.
- Título (o logo), año, duración, género, clasificación por edad, valoración.
- Botón principal **Reproducir** o **Reanudar desde 1:12:30** (con barra de progreso), secundario **Empezar desde el principio**.
- Acciones: marcar como vista / no vista, "Corregir identificación", info del archivo.
- Sinopsis (expandible).
- **Info técnica** en distintivos pequeños: 4K · HDR10 · HEVC · 5.1 · DTS · Subtítulos: ES, EN · 12,4 GB. Ruta del archivo en un apartado plegable.
- Reparto (fotos redondas en fila horizontal), opcional.
- Versión horizontal: carátula a la izquierda, información a la derecha, sobre el fondo difuminado.

### 5.6 Detalle de Serie
- Cabecera igual que la película (fondo, título, años, géneros, sinopsis).
- Botón principal **Continuar T2 · E5** o **Reproducir T1 · E1**.
- **Selector de temporada**: chips o pestañas horizontales ("Temporada 1", "Temporada 2", "Especiales").
- **Lista de episodios**: miniatura 16:9, número, título, duración, sinopsis corta (2 líneas), barra de progreso si está a medias, marca de visto. El episodio siguiente resaltado.
- Acciones: marcar temporada entera como vista, "Corregir identificación".
- En horizontal/tablet: cabecera a la izquierda y lista de episodios a la derecha.

### 5.7 Reproductor de vídeo
Pantalla completa en horizontal. Controles de cristal que aparecen al tocar y desaparecen solos.
- **Arriba**: botón atrás, título (en series "Serie · T2 E5 · Título del episodio"), botones de pistas de audio, subtítulos, más opciones.
- **Centro**: retroceder 10 s, reproducir/pausa grande, avanzar 10 s.
- **Abajo**: barra de progreso con **vista previa en miniatura** al arrastrar, tiempo actual / restante, botones de bloqueo, relación de aspecto (ajustar / rellenar / zoom), velocidad, siguiente episodio, imagen en imagen (PiP).
- **Gestos** (diseña los indicadores visuales de cada uno):
  - Doble toque a izquierda/derecha: −10 s / +10 s (onda animada con "10 s").
  - Deslizar vertical en la mitad izquierda: brillo (indicador con icono y barra).
  - Deslizar vertical en la mitad derecha: volumen.
  - Deslizar horizontal: avance/retroceso con tiempo destino ("+1:25 → 34:10").
  - Pellizcar: zoom.
- **Pantalla bloqueada**: solo un icono de candado para desbloquear.
- **Hoja de pistas** (lateral en horizontal): audio (idioma, códec, canales), subtítulos (idioma, "Forzados", externo .srt), opción "Desactivados".
- **Ajustes de subtítulos**: tamaño, color, fondo, retraso (±0,1 s).
- **Final del episodio**: tarjeta "Siguiente episodio en 10 s" con miniatura, botón "Reproducir ahora" y "Cancelar", que aparece al llegar a los créditos.
- **Reanudar**: al abrir algo a medias, diálogo "¿Continuar desde 42:10?" con "Continuar" / "Desde el principio" (configurable para que no pregunte).
- Estados: cargando (spinner sobre fotograma difuminado), almacenamiento en búfer, error ("Formato no compatible" / "Archivo no encontrado") con acciones.

### 5.8 Buscar
- Campo de búsqueda grande con cristal, teclado abierto al entrar.
- Búsquedas recientes y sugerencias antes de escribir.
- Resultados agrupados: Películas · Series · Episodios, con carátulas.
- Estado "sin resultados".

### 5.9 Ajustes
Lista agrupada por secciones:
- **Bibliotecas**: lista de carpetas (icono de tipo, nombre, ruta, nº de elementos, último escaneo), añadir carpeta, reescanear, cambiar tipo, eliminar.
- **Escaneo**: escanear al abrir la app, escaneo programado, ignorar archivos menores de X MB, extensiones incluidas.
- **Metadatos**: idioma de la información (español por defecto), descargar carátulas y fondos, solo con Wi-Fi.
- **Reproductor**: idioma de audio preferido, idioma de subtítulos preferido, reanudar automáticamente, segundos de salto (5/10/15/30), reproducción automática del siguiente episodio, decodificación por hardware/software, porcentaje a partir del cual se marca como visto (por defecto 90 %).
- **Apariencia**: tema oscuro/claro/sistema, color de acento (paleta de 6–8 colores), intensidad del desenfoque.
- **Datos**: vaciar caché de imágenes, exportar/importar progreso, restablecer biblioteca.
- **Acerca de**.

### 5.10 Gestión de identificación
- **Archivos sin identificar**: lista de archivos que la app no ha sabido reconocer, con el nombre del archivo y botón "Identificar".
- **Identificar / corregir**: buscador (se autocompleta con el nombre detectado), resultados con carátula, año y tipo; para episodios, selectores de temporada y número de episodio.
- Distintivo o aviso en el inicio/ajustes si hay archivos sin identificar ("5 archivos sin identificar").

### 5.11 Otros elementos
- **Menú contextual** (pulsación larga en cualquier tarjeta): Reproducir, Ver detalles, Marcar como vista/no vista, Quitar de "Continuar viendo", Corregir identificación.
- **Estados de carga**: esqueletos con brillo animado (shimmer) con la forma de las tarjetas.
- **Carátula de respaldo** para contenido sin imagen: fondo con degradado generado y el título en tipografía grande.
- **Snackbars / toasts** de cristal ("Marcado como visto · Deshacer").
- **Notificación del sistema** durante el escaneo y durante la reproducción (controles multimedia).
- **Icono de la app** y splash screen.

## 6. Componentes (sistema de diseño)

Define cada uno con sus estados (normal, pulsado, enfocado, deshabilitado, cargando):
- Tarjeta de carátula 2:3 (con barra de progreso, marca de visto, distintivo "Nuevo", distintivo de calidad "4K").
- Tarjeta horizontal 16:9 (continuar viendo, episodios).
- Hero con backdrop.
- Fila horizontal con título de sección y "Ver todo".
- Fila de episodio.
- Botón principal (acento, relleno), secundario (cristal), icono.
- Chips de filtro y de temporada.
- Barra de progreso fina (en tarjeta) y barra de reproducción con miniatura.
- Barra inferior de navegación y riel lateral, ambos translúcidos.
- Hoja inferior / lateral de cristal.
- Diálogo.
- Distintivos técnicos (4K, HDR, 5.1, idiomas).

## 7. Entregables

1. **Tokens de diseño**: colores (fondo, superficies, cristal con su opacidad y radio de blur, texto primario/secundario, acento, error), tipografía (escala completa), espaciado (base 4 dp), radios, elevaciones, duraciones y curvas de animación.
2. **Biblioteca de componentes** con estados.
3. **Pantallas** de la sección 5 en móvil vertical y móvil horizontal; Inicio, Detalle de serie, Biblioteca y Reproductor también en tablet horizontal.
4. **Flujos prototipados**: onboarding completo, Inicio → Detalle serie → Reproducir episodio → Siguiente episodio, y corrección de un archivo no identificado.
5. Versión con desenfoque y versión de respaldo sin desenfoque de la barra de navegación y del hero.

Usa contenido de ejemplo realista (carátulas de películas y series genéricas o inventadas), con textos en español.
