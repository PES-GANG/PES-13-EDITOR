# AGENTS.md — PES Editor 2013 AIo

Editor del mantenedor (javierchileno33) para Pro Evolution Soccer 2013 (PC). Los formatos y lo aprendido van en el
repo de conocimientos: https://github.com/javierchileno33/pes-2013-conocimietnos (docs en español).

- **Empezar siempre desde la última versión de GitHub** (`git pull --rebase`): puede haber otros agentes trabajando.
- Java 8 (sin `var`), Swing, paquete `editor`. Código, UI y commits en inglés; responder al mantenedor en español.
- `build.sh` / `build.ps1` → `dist/PES2013.Editor.<VERSION>.AIo.jar`. Cada jar nuevo: subir `VERSION` en 0.0.1,
  agregar sección en `CHANGELOG.md` y copiar el jar a `releases/` (dejar solo la última versión). Al hacer push a `main`,
  `.github/workflows/release.yml` publica solo la release de GitHub.
- Cada formato nuevo que use el código se documenta en el repo de conocimientos, en el mismo turno.
- Respaldo antes de escribir archivos del juego; nunca reescribir los .img (usar afs2fs); los cambios al EDIT.bin
  quedan en memoria hasta File > Save.
- No subir archivos del juego (EDIT.bin, .img, exe) ni código de herramientas cerradas. Excepción: `resources/kitserver`
  (Kitserver 13.4, binarios sin modificar, su licencia permite redistribuirlos con `doc/license.txt`).
- El mantenedor no quiere que se maneje su escritorio: darle instrucciones paso a paso.
