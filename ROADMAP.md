# Hoja de ruta — PES Editor 2013 AIo (funciones de PES 6 AIo y su estado en PES 2013)

Estado de cada función del PES Editor AIo (PES 6) en PES Editor 2013 AIo. Los "Fixes" de PES 6 no se portan.

| Función de PES 6 AIo | PES 2013 | Qué falta saber / hacer |
|---|---|---|
| Abrir y guardar el archivo de datos | ✅ 0.0.1 (EDIT.bin, cifrado) | Base del juego en `dt04.img` (doc 04): formato interno de las entradas 24/26/31 |
| Editar jugador (nombre, habilidades, posiciones, cartas, físico) | ✅ 0.0.1 | Confirmar en el juego DEF/ATK awareness y "tactical awareness" (byte 138) |
| Pestaña de equipos: nombres, sigla, colores, plantel y dorsales | ✅ 0.0.1 | |
| Transferencias (mover, intercambiar, liberar) | ✅ 0.0.1 | |
| Liberar jugador: el mejor suplente toma su lugar | ✅ 0.0.3 | En PES 2013 no se borra el registro (casi no hay vacíos): queda como libre |
| Formación y táctica (ventana de plantilla y táctica) | ✅ 0.0.3 | Confirmar en el juego nombres de los 7 deslizadores, sentido de las flechas y "énfasis" (doc 03) |
| Equipos ordenados por región/liga | ✅ 0.0.7 (tabla real `dt04.img` #34 + `leagues.txt`) | |
| Escudos y logos (PNG) | ✅ 0.0.8 escudos y banderas del juego OG (`dt04.img` #77, probado en el juego) + parches (`dt0f.img` #2739) + `EDIT.bin` (doc 13). ✅ 0.0.9–0.0.13 logos de las 29 ligas y copas (`dt04.img` #45..#73) | |
| Kitserver: caras y pelos (GDB `faces\map.txt`) | ✅ 0.0.3 (asignar, importar, sugerir por nombre) | Vista 3D: falta el formato .bin de cara/pelo de PES 2013 |
| Botines con vista previa e importación | ❌ | Kitserver 13 no trae bootserver en este juego; botines en .img |
| Kits del juego (dt0c.img, ver/exportar/importar PNG) | ✅ 0.0.15; desde 0.0.16 en la ventana única *Kits...* junto al GDB | Bases 256+ resueltas en 0.0.17 (dt04.img #35) |
| Kits del kitserver (`GDB\uni`, config.txt) | ✅ 0.0.3 (vista de kit.png, config editable, importar, desactivar) | Mini-kit como en la pantalla del juego (conocimientos, doc 08) |
| Exportar/importar equipo y jugador | ✅ 0.0.3 (`.pes13team` / `.pes13player`, con caras y kits del GDB) | |
| Mover equipos entre ligas / editar nombres y logos de ligas y copas | ✅ 0.0.9–0.0.13 (`EDIT.bin` 5.331.394 y 5.336.492 + `dt04.img` #45..#73, en `Teams` y `Cups`) | Cupos totales por liga están fijos en el juego |
| Cánticos y callnames (AFS + ADX) | ❌ | En PES 2013 el sonido está en .img; formato de audio por confirmar (¿AWB/ADX?) |
| Instalar módulos de kitserver | ❌ | Kitserver 13 ya está instalado en el juego del usuario (`kitserver\`) |
| Carpetas por parche (`PES6_patches.properties`) | parcial | El editor recuerda la última carpeta |
| Exportar CSV | Quitado en 0.0.38 (queda *Export player*) | |
| Descifrar/cifrar archivos sueltos | ✅ 0.0.1 (nuevo en 2013) | |

## Pendiente siguiente (después de 0.0.13)
- Probar en el juego: táctica editada, flechas, deslizadores, gorra de arquero (doc 02), ligas/copas y logos importados.
- Formación fluida: qué es cada una de las 4 copias de la formación y los bytes 1612‑1615 (doc 03).
- Mini-kit como en la pantalla del juego; vista 3D de caras (falta descifrar `.bin` de PES 2013).
- Pelotas (`GDB\balls\map.txt`), botines, cánticos, leer `Server\Files\leagues\Estructura..txt` del parche.
