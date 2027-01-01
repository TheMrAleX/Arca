<div align="center">

<img src="logos_svg/arca-app-icon.svg" alt="Logo de Arca" width="112" />

# Arca

**Tu videoteca local en Android, sin cuentas ni nube**

<p>
  <a href="README.md"><img src="https://img.shields.io/badge/Idioma-Espa%C3%B1ol-1d99f3?style=flat-square" alt="Español" /></a>
  <a href="README.en.md"><img src="https://img.shields.io/badge/Language-English-555555?style=flat-square" alt="English" /></a>
</p>

[![Licencia-No_comercial](https://img.shields.io/badge/Licencia-No_comercial-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3ddc84.svg)](https://developer.android.com/)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285f4.svg)](https://developer.android.com/compose)
[![Player](https://img.shields.io/badge/Player-Media3%20ExoPlayer-ff7139.svg)](https://developer.android.com/media/media3)

[![Descargar APK](https://img.shields.io/badge/Descargar_APK-3ddc84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/TheMrAleX/Arca/releases/latest)

</div>

---

## Descripción

**Arca** es un reproductor y organizador de vídeo local para Android, hecho con **Kotlin** y **Jetpack Compose**. Señalas tus carpetas y reconoce películas y series, saca temporada y episodio del nombre de cada archivo y recuerda por dónde te quedaste.

Solo **lee** tus archivos: nunca los mueve, renombra ni borra.

---

## Características principales

- **Biblioteca automática**: reconoce `S01E02`, `S101` y carpetas de temporada; lo dudoso lo corriges a mano.
- **Metadatos opcionales**: carátulas y sinopsis desde TMDB, con TVmaze y Wikipedia como fuentes alternativas de episodios. También lee `.nfo` y carátulas locales.
- **Reproductor propio**: reanudar, siguiente episodio automático, selección de audio y subtítulos, Picture-in-Picture y FFmpeg como recurso por software.
- **Perfiles**: cada uno con su progreso y sus carpetas visibles.
- **Copia de seguridad**: exporta e importa progreso, carpetas y correcciones.
- **Sin spoilers**: oculta foto, título y sinopsis de lo que no has visto.

---

## Capturas de pantalla

<div align="center">

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" alt="Inicio" width="100%" />
      <br />
      <sub><i>Inicio: sigue donde lo dejaste</i></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/show.png" alt="Ficha de serie" width="100%" />
      <br />
      <sub><i>Temporadas y episodios</i></sub>
    </td>
  </tr>
</table>

<img src="docs/screenshots/player.png" alt="Reproductor" width="820" />
<br />
<sub><i>Reproductor en horizontal</i></sub>

</div>

---

## Estructura del proyecto

```text
Arca/
├── app/         # Aplicación Android + tests
├── design/      # Especificación y maquetas
├── logos_svg/   # Logotipos
└── scripts/     # Utilidades de desarrollo
```

---

## Requisitos y compilación

Necesitas el SDK de Android; el teléfono, Android 8.0 o superior.

```bash
git clone https://github.com/TheMrAleX/Arca.git
cd Arca
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

El APK queda en `app/build/outputs/apk/debug/`. Guía completa en [COMPILAR.md](COMPILAR.md).

Para los metadatos de TMDB, pon tu clave gratuita en *Ajustes → Clave de TMDB* o en `local.properties`:

```properties
tmdb.key=TU_CLAVE
```

---

## Agradecimientos y Créditos

- **Desarrollador**: [TheMrAleX](https://github.com/TheMrAleX)
- **Reproducción**: [AndroidX Media3](https://github.com/androidx/media) y el decodificador FFmpeg de [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media).
- **Datos**: TMDB, TVmaze y Wikipedia. Este producto usa la API de TMDB pero no está respaldado ni certificado por TMDB.
- **Vídeos de las capturas**: Blender Foundation (Creative Commons).

---

## Apoya el proyecto (Donaciones)

Si **Arca** te resulta útil y quieres apoyar su desarrollo, puedes hacerlo mediante criptomonedas.  
*(Verifica siempre la **red** antes de enviar cualquier transacción).*

| Criptomoneda | Red | Dirección | Código QR |
| :--- | :--- | :--- | :---: |
| **Bitcoin (BTC)** | **Bitcoin (Native SegWit / BIP84)** | `bc1q8wm7tlklupceadhc9uvdrghd0jyzc997087jg2` | <img src="https://api.qrserver.com/v1/create-qr-code/?size=140x140&data=bitcoin:bc1q8wm7tlklupceadhc9uvdrghd0jyzc997087jg2" alt="QR Bitcoin" width="140" /> |
| **Ethereum (ETH)** | **Ethereum Mainnet (ERC-20)** | `0x8915A381d86Da9eB532344434A0e19d50E61Fb4A` | <img src="https://api.qrserver.com/v1/create-qr-code/?size=140x140&data=ethereum:0x8915A381d86Da9eB532344434A0e19d50E61Fb4A" alt="QR Ethereum" width="140" /> |

---

## Licencia

Distribuido bajo una licencia personalizada de uso no comercial ([Custom Non-Commercial License](LICENSE)).
