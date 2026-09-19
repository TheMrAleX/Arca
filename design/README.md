# Diseño del centro multimedia local — cómo usarlo con Claude Code

## Qué hay aquí

```
design/
├── SPEC.md          La especificación. Empieza por aquí.
├── tokens/
│   ├── tokens.json  Colores, tipos, radios, espaciados y tamaños, en bruto
│   ├── Theme.kt     El tema de Compose ya escrito (AppTheme + MaterialTheme)
│   └── Type.kt      La tipografía de Compose
└── pantallas/       Las 21 pantallas como HTML autocontenido
```

## Cómo colocarlo

Copia la carpeta `design/` a la raíz de tu proyecto Android, al lado de `app/`.
Los dos `.kt` van a `app/src/main/java/<tu>/<paquete>/ui/theme/`; cambia el
`package` de la primera línea de cada uno por el tuyo.

## Cómo mirar las pantallas

Los archivos de `pantallas/` son HTML normal: ábrelos en cualquier navegador y se
ven tal cual se diseñaron. Cada uno lleva el tamaño fijo del dispositivo
(390×844 el teléfono vertical, 844×390 el horizontal, 1280×800 la tele).

Empareja cada archivo con su apartado de `SPEC.md`:

| Archivo | Pantalla |
|---|---|
| `Main.dc.html` | Inicio |
| `InicioDesplazado.dc.html` | Inicio, desplazado (Series) |
| `Pelicula.dc.html` | Detalle de película |
| `Serie.dc.html` | Detalle de serie y episodios |
| `InicioHorizontal.dc.html` | Inicio en horizontal |
| `Reproductor.dc.html` | Reproductor horizontal |
| `ReproductorVertical.dc.html` | Reproductor vertical |
| `Buscar.dc.html` | Buscar |
| `SinResultados.dc.html` | Búsqueda sin resultados |
| `Biblioteca.dc.html` | Biblioteca con filtros |
| `Vacio.dc.html` | Biblioteca vacía |
| `Ajustes.dc.html` | Ajustes |
| `Carpetas.dc.html` | Carpetas y escaneo |
| `CarpetaDetalle.dc.html` | Archivos en crudo de una carpeta |
| `Coincidencias.dc.html` | Revisar coincidencias |
| `Perfiles.dc.html` | Perfiles y copia del progreso |
| `Bienvenida.dc.html` | Primera apertura |
| `ErrorCodec.dc.html` | Error de códec |
| `Pistas.dc.html` | Panel de subtítulos y audio |
| `TV.dc.html` | Inicio en tablet y Android TV |
| `TVSerie.dc.html` | Serie en tablet y Android TV |

## Cómo leer el HTML

No es código de producción y no hay que portarlo: es el plano. Lo útil de cada
archivo son los valores. Dentro verás:

- **Medidas exactas** en los `style` en línea: `width`, `height`, `padding`, `gap`,
  `border-radius`. En Compose van tal cual, cambiando `px` por `dp`.
- **Colores** en hexadecimal y `rgba`. Los que aparecen como `{{accent}}` y
  `{{resume}}` son los dos acentos del tema: en Compose,
  `AppTheme.colors.accent` y `AppTheme.colors.resume`.
- **Los iconos** son SVG de trazo en línea. Copia el `path` a un `ImageVector` o
  busca el equivalente en tu set; el trazo es de 1,7-1,8 y los extremos redondeados.
- **Los textos** son contenido real de ejemplo, no relleno: los nombres de archivo
  (`La.Serie.X.S101.1080p.x264-GRP.mkv`) están elegidos para enseñar los casos
  difíciles del escáner.

Ignora del HTML: la etiqueta `<x-dc>`, el bloque `<script type="text/x-dc">` y la
línea de `support.js`. Son del editor donde se dibujó, no del diseño.

## El prompt para Claude Code

Abre Claude Code en la raíz del proyecto y dale algo así:

> Lee `design/SPEC.md` entero y `design/tokens/tokens.json`. Es el diseño de una
> app Android de reproducción de archivos locales que vamos a construir con Kotlin
> y Jetpack Compose, con Media3/ExoPlayer para el reproductor.
>
> Antes de escribir nada, dime cómo estructurarías el proyecto: módulos, capas,
> navegación y cómo modelarías el escáner de carpetas. Luego empezamos por el tema
> (`design/tokens/Theme.kt` y `Type.kt` ya están escritos, solo hay que colocarlos)
> y por los componentes compartidos del apartado 3 del spec.
>
> Cuando implementes una pantalla, abre su HTML en `design/pantallas/` y saca de
> ahí las medidas exactas. El spec manda para el comportamiento; el HTML manda
> para lo visual.

Un consejo de orden: que **no** empiece por las pantallas. El orden que menos
retrabajo da es tema → componentes compartidos → escáner y base de datos →
pantallas de catálogo → reproductor → estados y errores. La pantalla de Inicio
depende de casi todo lo demás, así que hacerla primero obliga a rehacerla.

## Antes de empezar

Decide el **nombre de la app**. Aparece como el texto literal `[NOMBRE APP]` en
las cabeceras y en la primera apertura, a propósito, para que no se cuele un
nombre inventado en el código.
