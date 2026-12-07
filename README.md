# PES Editor 2013 AIo

Editor for **Pro Evolution Soccer 2013 (PC)** (`EDIT.bin`, `dt04.img` / `dt0f.img`, and Kitserver 13 GDB / afs2fs), modeled on [PES Editor AIo for PES 6](https://github.com/javierchileno33/PES-6-Editor--AIo-2027-).

## Features (v0.0.21)
- **Create EDIT.bin**: from a copy of any PES 2013 PC EDIT.bin, or by letting the game create it.
- **Unified Open dialog**: open `EDIT.bin` and select the PES 2013 game folder in one place (remembers last paths).
- **Teams tab**: team names (all 20 languages), short name, kit & supporter colours, squad & shirt numbers, tactics & formations (pitch drag-and-drop, 4 formation copies, strategies, set-piece takers), release player, export/import team (`.pes13team`) and player (`.pes13player`), Kitserver 13 GDB faces/hair.
- **Kits window**: the game's own kits from `dt0c.img` (home, away, goalkeeper; view, export/import PNG through afs2fs, restore; kit bases 256+ resolved through the game kit table `dt04.img` #35) and the Kitserver GDB kits, each tab explained.
- **Kitserver included**: one click installs Kitserver 13.4 into the game folder and opens its manager; you only click [Attach] once to hook it to pes2013.exe. Also shows the attach state, settings, manual and a Start game button.
- **Copa Libertadores teams**: the licensed teams the game keeps in `dt04.img` (not in EDIT.bin), names editable through afs2fs.
- **Patch league names**: with a pesJP.dll patch the Teams list uses `Server\Files\leagues\Estructura..txt`, the same names as the exhibition team selector.
- **Emblems & flags (PNG)**: displays and edits both original game emblems/flags (`dt04.img` #77), patch emblem packs (`dt0f.img` #2739), and `EDIT.bin` edited emblems (50 × 128×128 slots, like option files).
- **Inline league editing (Teams tab)**: click any league/continent header row to edit competition name, Ball ID, `dt04.img` logo PNG (via afs2fs), and `EDIT.bin` club league structure (reorder or swap teams between leagues).
- **Cups tab**: edit domestic cups, continental/international cups and club tournaments (Champions League, Libertadores, Europa League, Super Cup, Konami Cup, Club World Cup) and their `dt04.img` PNG logos.
- **Transfers tab**: move, swap and release players across teams and free agents.
- **Tools**: export players to CSV, edit/reload `leagues.txt`, and encrypt/decrypt PES 2013 save files.
- **Safe by design**: automatic `.bak` backups before writing; never modifies `.img` files directly (uses Kitserver `afs2fs`).

## Third-party: Kitserver
`resources/kitserver` holds **Kitserver 13.4.0.0** (© 2003-2024 Juce, Robbie, jminhano), redistributed in binary form without modification as its license allows (`resources/kitserver/doc/license.txt`). The example music and ball of `example-root` are not included.

## Download
Before dowloanding releases check the code if something is updates or hidden.

## Build & Run (JDK 8+)
- **Windows (PowerShell)**: `.\build.ps1` → `dist\PES2013.Editor.<VERSION>.AIo.jar`
- **Linux / macOS**: `./build.sh` → `dist/PES2013.Editor.<VERSION>.AIo.jar`
- **Run**: double-click the `.jar` or run `java -jar dist/PES2013.Editor.<VERSION>.AIo.jar [EDIT.bin]`

## Documentation & Formats
Reverse-engineering notes and file format documentation live in [pes-2013-conocimietnos](https://github.com/javierchileno33/pes-2013-conocimietnos).
