# Compilar, instalar y depurar Arca (si vienes de Flutter)

Aquí no hay `flutter`: el proyecto es Android nativo (Kotlin + Jetpack Compose) y todo se
hace con **Gradle** (`./gradlew`, el equivalente a `flutter build`) y **adb** (el que instala
y habla con el móvil). Todos los comandos se lanzan desde la raíz del proyecto.

## 0. Una sola vez

Ya tienes todo instalado. Solo añade `adb` del SDK al `PATH`: el `/usr/bin/adb` del sistema
es viejo y da problemas.

```bash
echo 'export PATH="$HOME/Android/Sdk/platform-tools:$PATH"' >> ~/.bashrc
source ~/.bashrc
adb devices -l          # debe salir tu Pixel como "device"
```

`./gradlew` ya sabe qué Java usar (el de Android Studio, configurado en `gradle.properties`),
así que no hace falta tocar `JAVA_HOME`.

## 1. Chuleta: Flutter → aquí

| Flutter | Aquí | Qué hace |
|---|---|---|
| `flutter run` | `scripts/run.sh` | Compila debug, instala, abre la app y enseña sus logs |
| `flutter run --release` | `scripts/run.sh release` | Lo mismo en release (rápida, optimizada) |
| `flutter build apk` | `./gradlew assembleRelease` | APK universal → `app/build/outputs/apk/release/app-release.apk` |
| `flutter build apk --split-per-abi` | `./gradlew assembleRelease -PsplitPerAbi` | Un APK por arquitectura → `app/build/outputs/apk/release/app-arm64-v8a-release.apk` (el de tu Pixel) |
| `flutter build apk --debug` | `./gradlew assembleDebug` | APK debug → `app/build/outputs/apk/debug/app-debug.apk` |
| `flutter build appbundle` | `./gradlew bundleRelease` | `.aab` para Play Store → `app/build/outputs/bundle/release/` |
| `flutter install` | `adb install -r ruta/al.apk` | Instala un APK ya compilado (`-r` = actualizar sin borrar datos) |
| `flutter clean` | `./gradlew clean` | Borra lo compilado |
| `flutter pub get` | *(automático)* | Gradle baja las dependencias solo; están en `gradle/libs.versions.toml` (como el `pubspec.yaml`) |
| `flutter test` | `./gradlew testDebugUnitTest` | Tests; informe en `app/build/reports/tests/testDebugUnitTest/index.html` |
| `flutter logs` | `adb logcat --pid=$(adb shell pidof com.themralex.arca)` | Logs solo de la app |
| `flutter devices` | `adb devices -l` | Móviles conectados |
| *(desinstalar)* | `adb uninstall com.themralex.arca` | Quita la app **y sus datos** |

Si hay varios dispositivos conectados, añade `-s NUMERO_DE_SERIE` a `adb`, o para Gradle
exporta `ANDROID_SERIAL=NUMERO_DE_SERIE` antes del comando.

## 2. Debug o release

- **Debug** (`scripts/run.sh`): se puede depurar y enseña más logs, pero Compose va sin
  optimizar y las animaciones pueden ir a tirones. Sirve para probar cosas, no para juzgar
  la fluidez.
- **Release** (`scripts/run.sh release`): pasa por R8 (minimiza y optimiza). Es como irá de
  verdad. APK de unos 5 MB con `-PsplitPerAbi`.

Mientras no crees tu propia clave (apartado 5), las dos se firman con la clave de debug, así
que puedes instalar una encima de la otra sin perder el progreso.

## 3. No hay hot reload

Lo más parecido:

- **Desde la terminal**: vuelve a lanzar `scripts/run.sh`. Gradle solo recompila lo que ha
  cambiado (entre 15 y 40 s).
- **Desde Android Studio**: *Apply Changes* (`Ctrl+F10`) para cambios de código, y
  **Live Edit** de Compose (Settings → Editor → Live Edit) para ver cambios de UI casi al vuelo.

## 4. Android Studio (si prefieres botones)

1. *File → Open* → elige la carpeta del proyecto (la que tiene `settings.gradle.kts`).
2. Espera a que termine el *Gradle sync* (barra de abajo).
3. Arriba, elige tu Pixel en la lista de dispositivos y pulsa ▶ **Run** (o 🐞 **Debug** para
   parar en *breakpoints*).
4. Los logs están en la pestaña **Logcat**. Filtra con `package:com.themralex.arca`.
5. Para release: *Build → Select Build Variant* → `release`.

## 5. Firmar con tu propia clave (para distribuir)

Solo hace falta si vas a pasar el APK a otra gente o subirlo a Play Store.

```bash
keytool -genkeypair -v -keystore arca.jks -keyalg RSA -keysize 4096 -validity 10000 -alias arca
```

Crea `keystore.properties` en la raíz (está en `.gitignore`, no lo subas nunca):

```properties
storeFile=arca.jks
storePassword=la-que-pusiste
keyAlias=arca
keyPassword=la-que-pusiste
```

A partir de ahí, `assembleRelease` firma con tu clave. Guarda el `.jks` y las contraseñas en
un sitio seguro: si los pierdes, no podrás publicar actualizaciones.

⚠️ Android no deja instalar una app encima de otra firmada con una clave distinta
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Para pasar de la clave de debug a la tuya hay que
desinstalar, y eso **borra el progreso**. Antes, expórtalo en *Ajustes → Perfiles y copia del
progreso → Exportar a un archivo*, y después impórtalo.

## 6. Clave de TMDB (carátulas, fondos y nombres de episodio)

La app baja los metadatos de The Movie Database, que pide una clave gratuita
(cuenta en themoviedb.org → Ajustes → API). Hay dos formas de ponerla:

- **En la app**: *Ajustes → Metadatos de internet → Clave de TMDB*. También te la pide la
  primera vez que pulsas el botón de descarga de una ficha.
- **Al compilar**: añade esta línea a `local.properties`, que no se sube a ningún sitio.
  Viene puesta de fábrica en cada APK que compiles:

  ```properties
  tmdb.key=TU_CLAVE_O_TOKEN
  ```

Sirve tanto la «Clave de la API» (v3) como el «Token de acceso de lectura» (v4, empieza por `eyJ`).

## 7. Versión

En `app/build.gradle.kts`, dentro de `defaultConfig`:

```kotlin
versionCode = 1        // el "+1" de pubspec: súbelo en cada entrega
versionName = "0.2.0"  // el "1.0.0" de pubspec: lo que ve el usuario
```

## 8. Problemas típicos

| Mensaje | Solución |
|---|---|
| `adb: device unauthorized` | Desbloquea el móvil y acepta el aviso de «¿Permitir depuración USB?» |
| `adb: no devices/emulators found` | Cable o modo USB; `adb kill-server && adb devices` |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Firma distinta a la instalada: `adb uninstall com.themralex.arca` (borra datos, exporta antes) |
| `requires ... compile against version 37` | Falta la plataforma: `sdkmanager "platforms;android-37.0"` |
| `Cannot find a Java installation` | Comprueba que `gradle.properties` apunta a `/opt/android-studio/jbr` |
| Gradle rarísimo tras actualizar algo | `./gradlew clean` y, si sigue, `./gradlew --refresh-dependencies` |

## 9. Dónde está cada cosa

| Carpeta | Qué hay |
|---|---|
| `app/src/main/java/com/themralex/arca/data/parse/` | Reconocimiento de nombres (`S01E02`, `S101`, carpetas de temporada…) |
| `app/src/main/java/com/themralex/arca/data/scan/` | Escáner de carpetas, miniaturas y lectura de pistas |
| `app/src/main/java/com/themralex/arca/data/db/` | Base de datos (Room): archivos, progreso, perfiles, reglas, metadatos |
| `app/src/main/java/com/themralex/arca/data/meta/` | Descarga de metadatos de TMDB |
| `app/src/main/java/com/themralex/arca/ui/screens/` | Pantallas (Inicio, fichas, Biblioteca, Buscar, Ajustes…) |
| `app/src/main/java/com/themralex/arca/ui/components/` | Piezas reutilizables del diseño |
| `app/src/main/java/com/themralex/arca/player/` | Reproductor (ExoPlayer + controles propios) |
| `app/src/test/` | Tests del reconocimiento de nombres |
| `design/` | El diseño original (HTML + SPEC.md) |
| `logos_svg/` | La marca: icono de app, icono suelto y lockup (de ahí salen los vectores del launcher) |

## 10. Cambiar el nombre del paquete

El paquete (`com.themralex.arca`, en `namespace` y `applicationId` de `app/build.gradle.kts`)
es la identidad de la app para Android. Cambiarlo **no es una actualización**: el sistema la ve
como otra app distinta, se instala al lado de la vieja y empieza vacía. Y lo que no se puede
recuperar de ninguna manera es el permiso de las carpetas: SAF se lo concede a un paquete
concreto y no hay API para cederlo.

Así que el orden importa:

1. Con la app **vieja** todavía instalada, abre *Ajustes → Copia de seguridad* y exporta a un
   archivo (con las carpetas y las correcciones marcadas). Guárdalo fuera de la app, en
   `Descargas` por ejemplo.
2. Cambia `namespace` y `applicationId`, instala la nueva.
3. En la nueva, *Ajustes → Copia de seguridad → Importar*, y concede cada carpeta desde la lista
   «Carpetas por conceder»: el selector se abre ya dentro de cada una, solo hay que confirmar.
4. El progreso y las correcciones se colocan solos según se va explorando cada carpeta.
5. Cuando compruebes que está todo, `adb uninstall` de la vieja.

## 11. Vídeos de prueba

Los vídeos de ejemplo están en el móvil en `Movies/ArcaDemo`. Para borrarlos:

```bash
adb shell rm -rf /sdcard/Movies/ArcaDemo
```

## 12. Git (control de versiones)

El proyecto es un repositorio git (rama `main`). `.gitignore` deja fuera lo compilado,
`local.properties` (con tu clave de TMDB) y las claves de firma.

```bash
git status                      # qué ha cambiado
git diff                        # los cambios, línea a línea
git add -A && git commit -m "Qué cambia y por qué"
git log --oneline               # historial
git restore ruta/al/archivo     # deshacer cambios sin guardar de un archivo
git switch -c prueba-algo       # rama nueva para experimentar; volver: git switch main
```

Para subirlo a GitHub: crea un repositorio vacío y luego
`git remote add origin URL && git push -u origin main`.

