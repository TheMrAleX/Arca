<div align="center">

<img src="logos_svg/arca-app-icon.svg" alt="Arca logo" width="112" />

# Arca

**Your local video library for Android, no accounts, no cloud**

<p>
  <a href="README.md"><img src="https://img.shields.io/badge/Idioma-Espa%C3%B1ol-555555?style=flat-square" alt="Español" /></a>
  <a href="README.en.md"><img src="https://img.shields.io/badge/Language-English-1d99f3?style=flat-square" alt="English" /></a>
</p>

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3ddc84.svg)](https://developer.android.com/)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285f4.svg)](https://developer.android.com/compose)
[![Player](https://img.shields.io/badge/Player-Media3%20ExoPlayer-ff7139.svg)](https://developer.android.com/media/media3)

</div>

---

## Description

**Arca** is a local video player and organizer for Android, built with **Kotlin** and **Jetpack Compose**. Point it at your folders and it recognizes movies and shows, reads season and episode from each file name, and remembers where you left off.

It only **reads** your files: it never moves, renames or deletes them.

---

## Key Features

- **Automatic library**: recognizes `S01E02`, `S101` and season folders; you fix uncertain matches by hand.
- **Optional metadata**: artwork and synopses from TMDB, with TVmaze and Spanish Wikipedia as alternative episode sources. It also reads `.nfo` files and local posters.
- **Custom player**: resume, autoplay next episode, audio and subtitle selection, Picture-in-Picture and FFmpeg software fallback.
- **Profiles**: each with its own progress and visible folders.
- **Backup**: export and import progress, folders and corrections.
- **Spoiler-free mode**: hides images, titles and synopses of unwatched episodes.

---

## Screenshots

<div align="center">

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" alt="Home" width="100%" />
      <br />
      <sub><i>Home: pick up where you left off</i></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/show.png" alt="Show page" width="100%" />
      <br />
      <sub><i>Seasons and episodes</i></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/review.png" alt="Review matches" width="100%" />
      <br />
      <sub><i>Fix uncertain matches</i></sub>
    </td>
  </tr>
</table>

<img src="docs/screenshots/player.png" alt="Player" width="820" />
<br />
<sub><i>Landscape player</i></sub>

</div>

---

## Project Structure

```text
Arca/
├── app/         # Android app + tests
├── design/      # Design spec and mockups
├── logos_svg/   # Logos
└── scripts/     # Development helpers
```

---

## Requirements & Building

You need the Android SDK; the phone needs Android 8.0 or later.

```bash
git clone https://github.com/TheMrAleX/Arca.git
cd Arca
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The APK is written to `app/build/outputs/apk/debug/`. Full guide (in Spanish): [COMPILAR.md](COMPILAR.md).

For TMDB metadata, add your free key in the app settings (*Ajustes → Clave de TMDB*) or in `local.properties`:

```properties
tmdb.key=YOUR_KEY
```

---

## Acknowledgements & Credits

- **Developer**: [TheMrAleX](https://github.com/TheMrAleX)
- **Playback**: [AndroidX Media3](https://github.com/androidx/media) and the FFmpeg decoder from [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media).
- **Data**: TMDB, TVmaze and Wikipedia. This product uses the TMDB API but is not endorsed or certified by TMDB.
- **Videos in screenshots**: Blender Foundation (Creative Commons).

---

## Support the Project (Donations)

If you find **Arca** useful and would like to support its development, you can donate via cryptocurrency.  
*(Always double-check the **network** before sending any transaction).*

| Cryptocurrency | Network | Address | QR Code |
| :--- | :--- | :--- | :---: |
| **Bitcoin (BTC)** | **Bitcoin (Native SegWit / BIP84)** | `bc1q8wm7tlklupceadhc9uvdrghd0jyzc997087jg2` | <img src="https://api.qrserver.com/v1/create-qr-code/?size=140x140&data=bitcoin:bc1q8wm7tlklupceadhc9uvdrghd0jyzc997087jg2" alt="QR Bitcoin" width="140" /> |
| **Ethereum (ETH)** | **Ethereum Mainnet (ERC-20)** | `0x8915A381d86Da9eB532344434A0e19d50E61Fb4A` | <img src="https://api.qrserver.com/v1/create-qr-code/?size=140x140&data=ethereum:0x8915A381d86Da9eB532344434A0e19d50E61Fb4A" alt="QR Ethereum" width="140" /> |

---

## License

Licensed under the [GNU General Public License v3.0 or later (GPL-3.0-or-later)](LICENSE).
