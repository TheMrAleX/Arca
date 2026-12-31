# Publicar una versión

1. Una sola vez: `bash scripts/setup-firma.sh` (guarda copia de `~/arca-firma`).
2. Sube tus cambios a `main` y espera a que pase: `gh run watch`.
3. Etiqueta: `git tag v0.3.0 && git push origin v0.3.0`.

La release se publica sola con los APK arm64-v8a, armeabi-v7a y universal.
Cada versión debe ser mayor que la anterior (minor y patch, de 0 a 99).
La app la detecta al abrirse o desde *Ajustes → Buscar actualización ahora*.
