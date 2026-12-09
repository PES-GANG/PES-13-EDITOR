# Changelog — PES Editor 2013 AIo

## 0.0.54
- **Tools > Create new team**: a new club copied from another one (squad, kits, tactics, emblem), with its own name,
  placed in any league of the team selection (checked in game: selected and played). Needs the add-on data
  (`dt0f.img`) and Kitserver; press *File > Save* afterwards. The squad shares the players of the copied team.

## 0.0.53
- **Add / remove teams of each league** (*Tools > Team selection*, or the league editor): any league of the team
  selection screen can have more or fewer teams (checked in game with 30 and 16). Written through Kitserver afs2fs.
  Master League and League mode keep their fixed sizes.
- Fixed: with the add-on data the game shows the table of `dt0f.img #1982`, not `dt04.img #34`. *Use order in team
  selection* now works there too.

## 0.0.52
- **Cups tab — both Copa Libertadores**: separated *Copa Libertadores 2012* (`dt04.img` / `dt0f.img #1985..1992`) and
  *Copa Libertadores 2013* (DLC 6.0 `dt0f.img #1994..2001`) into their own entries in the Cups tab, each listing its own
  participant teams.

## 0.0.51
- **Fixed `EDIT.bin` competition rename flag (`byte +191 = 0x03`)**: verified by byte-diffing an in-game rename of
  *PES League* — PES 2013 requires **both** bit 0 and bit 1 (`0x03`) at offset `+191` of the 196-byte competition
  record to display the edited name in-game. Previously the editor only set `0x01`, causing the game to ignore the
  `EDIT.bin` rename and keep showing *PES League* / *Liga PES*.

## 0.0.50
- **Tools > Skip network check (`pes2013.exe`)**: patches any `pes2013.exe` (1.00–1.04) to skip the startup Konami
  network check timeout by zeroing `pes13-pc-gate.winning-eleven.net` (4x) and `pes13pcstun-e.winning-eleven.net` (1x)
  in `.rdata` (knowledge doc 30). Preserves exact file size, creates an automatic backup (`pes2013.exe.net-orig.bak`),
  and includes a one-click *Restore backup* button.

## 0.0.49
- **Custom callnames (`Edit player > Callname > Add / Replace callname...`)**: add or replace any player's callname
  with **1. Pass** (slot 0) and **2. Shot attempt** (slot 3) audio files (`.wav` or `.adx`). WAV files are encoded
  directly to 24 kHz mono CRI ADX in pure Java (no external tools), written to free ADX slots in `dt00_<lang>.img`
  and indexed in `dt0f.img` (`#3003..#3012`) through Kitserver `afs2fs`.
- **Callname preview labels**: playback buttons are now clearly labeled **Play Pass** and **Play Shot attempt**.

## 0.0.48
- **Edit player > Callname tab**: edit any player's Callname ID (`EDIT.bin` offset 112), search the full commentary
  callname catalog from `dt0f.img` (`#3003..#3012`, all installed commentary languages), and preview the actual CRI ADX
  audio clips straight from `dt00_<lang>.img` / `afs2fs` (pure Java ADX decoder, no external tools needed).
- **3D face preview**: removed the procedural fake eye texture; the eye mesh is now drawn plain dark shaded.

## 0.0.47
- **Cups tab — participant / eligible teams**: shows which teams play or can qualify for each cup (domestic cups linked
  to their parent league in `EDIT.bin`, international national-team cups by continent, Copa Libertadores, UEFA club
  competitions, South American Championship, and KONAMI Cup), and lets you swap clubs in domestic cups directly from the
  Cups tab.
- **Fixed misnamed cup entries**: corrected `dt04.img #70` to **KONAMI Cup** (was "Konami Cup / Sudamericana") and
  `dt04.img #73` to **South American Championship** (was "Club World Cup"), and added both to `LeagueText` (`dt05`/`dt06`).

## 0.0.46
- **Master League licensed league renames**: renaming *Ligue 1*, *Eredivisie*, or *Liga BBVA* now clears the `EDIT.bin`
  license lock (`byte +186 = 0`) so the custom name also appears in Master League and Edit Mode (*Reset name* restores it).
- **Vanilla (No Kitserver) menu text patching**: when Kitserver `afs2fs` is not attached, renaming a league or cup now
  offers writing directly in-place into `dt05_*.img` and `dt06.img` (zlib-9, preserving exact 2048-byte sector layout,
  with automatic backups in `editor-img-backups\`).
- **Complete competition coverage**: added the 5 international cups (`African`, `American`, `Asia-Oceanian`, `European`,
  `International`) and *Other European Teams* to `LeagueText` (`dt05`/`dt06`).

## 0.0.45
- **In-game league & cup menu names (`dt05_*.img` & `dt06.img`)**: renaming a competition (such as *PES League*,
  *WE / D2 League*, *English League*, or domestic cups) and clicking *Apply* now updates both `EDIT.bin` and the
  fixed language text tables (`dt05_*.img` entries 1, 8, 9, 12, 19, 20 and `dt06.img` entries 1–36) through Kitserver
  `afs2fs`, preserving any other previously renamed leagues. *Reset name* restores that competition's original text.

## 0.0.44
- **3D face & hair viewer overhaul** (aligned with knowledge doc 28): perspective projection, 3-point studio lighting
  with KTMDL vertex normals (explicit or smooth welded fallback), bilinear texture filtering, procedural shaded eyes
  with catchlights, two-pass soft alpha-blended hair fringes, studio vignette backdrop, 2x supersampled anti-aliasing
  when idle, and full orbit controls (drag yaw & pitch, scroll to zoom, double-click or button to reset view).
- **KTMDL compatibility fixes**: accept 4-item and 8-item game face containers (ignoring the extra relief texture) and
  filter out the small eye-covering mesh on face models so it no longer hides the eyes.
- **In-game faces & hairs (`dt0c.img`, `dt0f.img`, `dt0d.img` + `afs2fs`)**: **Edit player > Appearance > Face selector**
  now previews the player's actual in-game preset face (IDs `2..2000` in `dt0c.img`, `2001..2002` in DLC 6.0 `dt0f.img`)
  and hair (preset in `dt0c`/`dt0f` or standard Edit Mode `1..400` in `dt0d.img`), lets you browse and assign game preset
  faces by player name or ID, and keeps Kitserver GDB (`GDB\faces\map.txt`) in its own tab.
- **Appearance flag labels**: fixed `Preset face (special)` (byte 218 bit 5) and `Preset hair (special)` (byte 167 bit 6)
  labels in *Body and accessories* to match the verified bit meanings.

## 0.0.43
- The face selector moved to **Edit player > Appearance > Face selector** (the squad button is gone). The face is
  written to `map.txt` when you press OK; Cancel leaves it as it was.

## 0.0.42
- **Face selector** (squad > *Face selector...*): click a face or hair of `kitserver\GDB\faces` to see the head in 3D,
  drag to turn it, then save it to `map.txt`. Reads the PES 2013 face/hair `.bin` (knowledge doc 28). The game's own
  faces inside the `.img` files are not listed yet: which player owns each one is still unknown.

## 0.0.41
- **Emblem and logo import** (team emblem, league and cup logos): a flat background is removed (with a preview to keep
  it instead), empty margins are trimmed and the picture is fitted without stretching. Kits, flags and textures are
  imported as before.

## 0.0.40
- **Move clubs inside a league** by dragging them in the league editor (click a league name in the Teams list).
- **Sort A-Z** one league or all of them.
- The Teams list now follows these changes (game and built-in lists; not `leagues.txt` or patch lists).
- *Use order in team selection* writes the order to `dt04.img #34` through afs2fs. Not yet confirmed in game.

## 0.0.39
- **Emblems of the fictional leagues (PES League, WE League)**: the editor now reads and replaces the `_f` item first
  (the game ignores an `_r` one when there is an `_f`), and a new emblem for those teams is created as `_f`.

## 0.0.38
- **Tools menu cleanup**: removed *Export players to CSV* and *Copa Libertadores teams* (the teams are edited in the
  Teams tab). The dialog's *Restore all* is gone with it; `editor-img-backups\` is still written.
- *Reload league groups* now sits under *Edit league groups*; both explain themselves on mouse-over.
- A new `leagues.txt` now starts from the groups on screen (it started from the built-in list).

## 0.0.37
- **Game kits without Kitserver**: *Kits > Import PNG* and team import write inside `dt0c.img` / `dt0f.img` keeping each
  entry's 2048 B sector count (the old direct write could shrink or append an entry, which shifts the rest).
  *Restore* also works without Kitserver. Method confirmed in game on Audax Italiano's three kits.

## 0.0.36
Confirmed in game while replacing Juan Aurich (1.04 + DLC 6.0).
- **Emblems no longer stop the game from starting**: the pack is never rebuilt. The new emblem is written inside the
  space of the current one (reducing colours if needed); same entry size and offsets. No more mirror into `dt04.img #77`.
- **Libertadores renames now show in game**: every copy of the old name block inside `EDIT.bin` is replaced (saved with
  File > Save), and the base `dt04.img #39 / #41` are updated too. `Restore all` reverts the `.img` files, not `EDIT.bin`.

## 0.0.35
- **Fixed saving a renamed Copa Libertadores team wiping the internal key of all 38 teams** (`#41` / `#1990` / `#1999`,
  `sub[3]`): each record is `72 B name + 4 B short name + 76 B key`; the editor was clearing 72 B for the short name.
- Importing a `.pes13team` without colours no longer zeroes bytes `1448..1455` of the team's name record.
- Importing into a Libertadores squad leaves `0xFF` (not `0`) as the shirt number of empty slots.

## 0.0.34
- **Fixed direct `dt0f.img` emblem writing (`#2739`) rejecting Data Pack 6.0**:
  - Growing `dt0f.img` past its original `168,570,880` bytes causes `pes2013.exe` 1.04 to reject the entire Data Pack
    and fall back to base `dt04.img` (reverting team names and emblems).
  - `TexContainer.compact()` now rebuilds emblem packs using Konami's compact 4-byte alignment + zlib level-9 on
    sub-items (~22 KB saved in `dt0f.img #2739`), so `#2739` always fits **in-place** inside its `1,501,184`-byte slot
    and `dt0f.img` keeps its exact file size. `Afs.writeEntry` also refuses to grow `dt0f.img` past EOF.
  - `EmblemPack.setEmblemDirect` also mirrors the emblem into `img\dt04.img #77` when `dt0f.img #2739` is active.

## 0.0.33
- **`Afs2fs` now checks whether Kitserver is actually attached to `pes2013.exe`**: if `kitserver\config.txt` exists
  on disk but Kitserver is not attached (e.g. after updating `pes2013.exe` to 1.04), the editor no longer reads or
  writes ignored `afs2fs` files and instead offers/uses direct `.img` writing with backups.

## 0.0.32
- **Fixed match crash when importing `.pes13team` players with empty 3D appearance (`bytes 166..215` all zero, e.g.
  converted from Football Life / OTPE)**: leaving `faceId=0, hairId=0, stdFace=0, stdHair=0` causes PES 2013 to crash
  when rendering players on the pitch. `TeamIO` now automatically preserves the target player's valid 3D appearance
  (or copies a valid template appearance for newly created player slots) whenever an imported player record has empty
  appearance bytes.

## 0.0.31
- **Sync second Libertadores team-name table (`#41` in `dt04.img`, `#1990` / `#1999` in `dt0f.img`)**: `sub[3]`
  holds a second `38 x 152 B` copy of each team's name (72 B) and short name (72 B). Saving name changes now updates
  both `#39`/`#1988`/`#1997` and `#41`/`#1990`/`#1999` (via afs2fs or direct `.img`, and included in `Restore all`)
  so the old team name (e.g. Juan Aurich) no longer appears in-game.

## 0.0.30
- **Fixed in-game crash when playing with an imported Copa Libertadores team in DLC 6.0 (`dt0f.img`)**:
  - Syncs the DLC 6.0 player-ID index table (`dt0f.img #1984` for Libertadores 2012, `#1993` for Libertadores 2013)
    1-to-1 whenever new players are added to `#1985` / `#1994` (both on `afs2fs` and direct `dt0f.img` save, and
    included in `Restore all`). Without updating `#1984` / `#1993`, PES 2013 crashed loading any added player.
  - Pads WESYS-compressed entries in `Afs.pack()` to 16-byte multiples (matching Konami's original `.img` entries).
  - Prefers unused player IDs in `50000..65534` (`< 65535`) when creating new player slots.

## 0.0.29
- Fixed competition logo lookup for *Copa Libertadores 2012* / *Copa Libertadores 2013* headers in the Teams tab
  (was falling back to English League logo).

## 0.0.28
- **Full support for both PES 2013 1.00 and 1.04 + Data Pack 6.0 (`dt0f.img`)**:
  - **1.00 (no DLC 6.0)**: loads *Copa Libertadores* (2012) from `img\dt04.img` (`#36, #38–#43`) and emblems from
    `dt04.img #77`, as before.
  - **1.04 + DLC 6.0** (auto-detected from `C:\ProgramData\KONAMI\Pro Evolution Soccer 2013\download\dt0f.img` or
    `img\dt0f.img`): loads **both** *Copa Libertadores 2012* (`dt0f.img #1985–#1992`, 953 players) and *Copa
    Libertadores 2013* (`dt0f.img #1994–#2001`, 1,088 players — Huachipato, Deportes Iquique, Newell's Old Boys,
    Tigre, Atlético Mineiro, etc.) as first-class teams, with emblems from `dt0f.img #2739` (417 emblems).
- **DLC 6.0 kit textures (`dt0f.img` entries 2741–2996)**: `GameKits` now decodes, exports, imports and restores
  kit bases `256..383` from `dt0f.img` (`2741 + 2·(base - 256)`), covering all 38 Copa Libertadores 2013 kits
  (bases `346..383`) and all DLC 6.0 updated club kits (`256..345`) in addition to `dt0c.img` (`0..255`).

## 0.0.27
- **Tools > PES 2013 Updater (Patch 1.04 + DLC 6.0)...**: installs Patch 1.04 (`.exe`/`.dll`) first into the game
  folder already configured in the editor, and then copies Data Pack 6.0 (`dt0f.img`) into
  `C:\ProgramData\KONAMI\Pro Evolution Soccer 2013\download` (auto-detecting `Downloads\rld-pes13104` and
  `Downloads\PES2013_pc_dlc6.0` when present, and remembering custom folders).
- Automatic backups of overwritten files (`<game>\editor-backups\updater-104-<date>\` and `dt0f.img.bak-<date>`)
  with a **Restore backup** button, progress bar on a background thread, and a reminder to re-attach Kitserver after
  replacing `pes2013.exe`.

## 0.0.26
- **`.pes13team` import replaces squad players in-place (no free agents required)**: importing a team now overwrites
  the target team's existing squad players directly in-place instead of looking for free agents. If the imported squad
  has more players than the target team, the extra players are created in empty slots (`EDIT.bin` 12,000-player table
  or `dt04.img #36` kept sorted by player ID).

## 0.0.25
- **Fixed `.pes13team` logo import from `emblem.bin`**:
  - `emblem.bin` is now decoded into an image in all three formats: raw 49,152-byte `EDIT.bin` 6-bit RGBA, raw `WE00`
    texture, and `WESYS`-compressed `WE00` texture (in addition to `emblem.png` and `logo*.png/bin`).
  - When importing a `.pes13team` emblem, the editor now writes to the game emblem pack (`dt04.img #77` / `dt0f.img
    #2739`, via `afs2fs` or directly to the `.img` with backup) for both `EDIT.bin` and Copa Libertadores teams so
    the logo actually shows in-game (avoiding the `EDIT.bin` edited-emblem X bug), falling back to `EDIT.bin` only
    when no game folder is set.
- **Fixed `EditEmblems` offset and flags** (per `docs/13`): start offset `5,380,840`, `0x200000` flag in name record
  offset `1456`, and used-slot byte at `7,887,592 + slot`.

## 0.0.24
- **Full `.pes13team` v2 standard (kits, colours, emblem/logo, squad, tactics)**:
  - **Export team** now includes `emblem.png` (from EDIT.bin edited emblem or game emblem pack `dt04.img #77` /
    `dt0f.img #2739`) and `kits/home.png`, `kits/away.png`, `kits/gk.png` (from `dt0c.img` for every licensed team,
    including all 38 Copa Libertadores teams), in addition to `names.bin` (names + supporter colours), `kits.bin`
    (kit colours + layout), `squad.bin`, `tactics.bin` / `tactics132.bin`, `emblem.bin`, `uni/` (GDB) and `players/`.
  - **Import team** now has a dedicated **Emblem / logo** checkbox and imports `emblem.png` / `emblem.bin`,
    `kits/home.png`, `kits/away.png`, `kits/gk.png` (via Kitserver `afs2fs`, or directly into `dt0c.img` / `dt04.img`
    with automatic backups when Kitserver is not installed), kit colours, supporter colours, GDB kits, squad and
    tactics — for both EDIT.bin teams and Copa Libertadores teams.

## 0.0.23
- **Two save options for Copa Libertadores teams (dt04.img)**: when saving Copa Libertadores changes (`File > Save`
  or `Tools > Copa Libertadores teams`), the editor now informs the user of both options and lets them choose:
  1. **Kitserver (afs2fs) (Recommended)**: keeps `dt04.img` untouched and writes loose override files.
  2. **Write directly to `dt04.img` (No Kitserver)**: replaces only the modified AFS entries directly inside
     `img\dt04.img` (in-place when it fits, or appended at the end, 2048-byte aligned) with automatic per-entry
     backups in `<game>\editor-img-backups\dt04.img\`.
- **Restore all** in `Tools > Copa Libertadores teams` now restores both afs2fs overrides and direct `dt04.img` edits.

## 0.0.22
- **Copa Libertadores teams as first-class teams**: when the game folder is set, all 38 licensed Copa Libertadores
  teams (Boca Juniors, Universidad de Chile, Peñarol, Nacional, Olimpia, Arsenal, etc.) and their 943 players are
  loaded directly from `img\dt04.img` (entries #36 players, #38 tactics, #39 names, #40 squads, #43 kits) and shown
  in the **Teams** tab (under the *Copa Libertadores* group) and **Transfers** tab just like regular EDIT.bin teams.
- **Full editing & saving**: edit team names (all 20 languages), short names, supporter & kit colours, squad order,
  shirt numbers, player stats/abilities/appearance, transfers (both ways between EDIT.bin and Libertadores, keeping
  dt04.img #36 sorted by player ID), formation & tactics (compact 132-byte format in dt04.img #38), emblems (dt04.img
  #77 via afs2fs), game kits (dt0c.img bases 218–255) and GDB kits/faces, plus `.pes13team` / `.pes13player` export
  and import.
- **File > Save** writes only the modified Libertadores dt04.img entries through kitserver afs2fs (never rewriting
  `dt04.img`, with automatic backups); **Tools > Copa Libertadores teams** can restore all 5 afs2fs overrides.

## 0.0.21
- **Kitserver comes inside the editor**: Kitserver 13.4.0.0 (juce, Robbie, jminhano; redistributed unmodified under
  its license, see `resources/kitserver/doc/license.txt`) is bundled in the jar (`resources/kitserver`, copied by the
  build scripts with a `files.txt` list). **Install kitserver** copies it into `<game>\kitserver` (existing config.txt,
  GDB and other files kept; changed .dll/.exe backed up) and opens its manager, so the only manual step is clicking
  **[Attach]** once to hook kitserver to pes2013.exe. The example music/ball files of `example-root` are left out.
- Choosing a game folder without kitserver now offers to install it.
- Kitserver window: step-by-step instructions in English, **Start game** button; installing from another folder
  is still possible.

## 0.0.20
- **Tools > Kitserver (install, attach, configure)...**: explains what kitserver is (afs2fs, kserv, fserv, lodmixer,
  speeder, sides) and the 3 steps, shows whether `kitserver\` is installed and whether `pes2013.exe` is attached (the
  exe then holds the path `kitserver\kload`; a patch's own folder such as `Server` is shown too), and has buttons to:
  install/update from the unpacked kitserver folder (new files copied; changed .dll/.exe replaced with a backup in
  `kitserver\editor-backups\install-<time>`; config.txt, GDB and other content kept), open the manager to
  attach/detach, open config.exe, the manual and the folder. The source folder is remembered.

## 0.0.19
- **Tools > Copa Libertadores teams (dt04.img)...**: the 38 licensed Libertadores teams (and Arsenal) are not in the
  EDIT.bin; the game keeps them in `dt04.img` (list in entry 42, names in entry 39). The window lists them with their
  real names (Boca Juniors, Universidad de Chile, Peñarol...), lets you edit name and short name, and saves through
  afs2fs (`libertadores-names_39.bin`, with backup) with Restore. The EDIT.bin group *Other Latin American teams*
  holds different, generic teams (TERZAMOC, CHEQUEBERO...). See docs/17 in the knowledge repo.

## 0.0.18
Brings into this repo the work that was built in the knowledge repo (pes-2013-conocimietnos) as jars 0.0.14–0.0.17,
on top of **Create EDIT.bin** (0.0.14 here):
- **Teams list follows the patch's team selector**: with `Server\Files\leagues\Estructura..txt` (pesJP.dll
  patches) the Teams tab groups and names come from its `[League N] NAME` sections, the ones the exhibition team
  selector shows (e.g. `SKYBET CHAMPIONSHIP` instead of the EDIT.bin name `SEGUNDA DIVISION`). League N is game group
  N-1, so the header still opens the right competition. Priority: leagues.txt next to EDIT.bin > Estructura..txt >
  dt04.img table > leagues.txt next to jar > built-in.
- **One Kits window** (button **Kits...**) with two explained tabs:
  - **Game kits (dt0c.img)**: home, away and goalkeeper textures (goalkeeper at entry 6358 + 2*base, home/away as
    textures 0/1 of entry 6359 + 2*base; base = u16 at byte 2 of the kit record), Export PNG, Import PNG through
    afs2fs (`kits_<entry>.bin`, with backup) and Restore.
  - **Kitserver kits (GDB)**: what the GDB is (map.txt, kit.png, config.txt) and that a GDB kit replaces the game kit.
- **Kits for every licensed team**: an EDIT.bin kit base of 256 or more (37 clubs of the original game: Marseille,
  Ajax, Porto, Lyon, Flamengo...) is replaced, as the game does, by the base of the team's record in the game's kit
  table `dt04.img` entry 35 (316-byte records from byte 32).
- Fixed the kit colour rows: the 3 kit blocks of the EDIT.bin record are Goalkeeper, Home, Away.

## 0.0.14
- **Create EDIT.bin** (File menu, and a button in the Open dialog; also offered when the path has no EDIT.bin):
  - *From a copy*: any PES 2013 PC EDIT.bin (another PC, USB, patch; encrypted or decrypted) is checked and written,
    encrypted, to `Documents\KONAMI\Pro Evolution Soccer 2013\save\EDIT.bin` (folder made if missing, `.bak` if one exists).
    PES 2013 saves are not tied to the PC, so a copy from another PC works.
  - *Let the game create it*: starts `pes2013.exe` (when the game folder is set), shows the steps (Extras > Edit, save
    edit data) and waits for the new file.
  - The editor cannot build EDIT.bin from nothing: the game makes it from its internal database, which was not found
    in plain form in the OG `img\*.img` files (dt04 #23 only has stadium/city names).

## 0.0.13
- **Cups tab**: dedicated tab for domestic cups, continental/international cups and club tournaments (Champions League,
  Copa Libertadores, Europa League, Super Cup, Konami Cup, Club World Cup) with EDIT.bin name/Ball ID editing and
  dt04.img logo PNG export/import/restore.

## 0.0.12
- **Inline league editing in Teams tab**: removed the separate `Leagues` tab. Clicking any league or continent header
  row in the Teams list now opens its competition editor (name, Ball ID, dt04.img logo PNG, and EDIT.bin league team
  structure) directly on the right side of the Teams tab.
- Renamed **File > Open EDIT.bin...** to **File > Open...**.

## 0.0.11
- **Teams tab — Emblem box**: removed the empty checkered placeholder box shown beside national team flags (national
  teams without an edited emblem now show their flag directly in the main 128x128 box) and shortened the status line.
- **Tools menu cleanup**: removed `Game folder` (now configured in the unified `File > Open` / startup dialog) and
  `Textures in .img files` (emblems, flags and league logos are edited directly in the Teams and Leagues tabs).
- Added explanatory hover tooltips to **Tools > Decrypt a save file...** and **Encrypt a save file...**.

## 0.0.10
- **Unified Open dialog** (shown automatically at startup and on File > Open): lets you pick both the `EDIT.bin`
  file and the PES 2013 game folder in one place (remembers the last paths used), so emblems, league logos, league
  tables and kitserver GDB are ready immediately when opening.

## 0.0.9
- **Leagues tab**: edit competitions, league structure and competition logos:
  - **Competition names & Ball ID** in `EDIT.bin` (23 leagues and cups at offset 5,331,394; saved with File > Save, with Reset name).
  - **Competition logos (PNG)** for all 29 leagues and cups (`dt04.img` entries 45..73): preview, Export PNG, Import PNG via kitserver `afs2fs` (with backup), and Restore original.
  - **League structure** in `EDIT.bin` (offset 5,336,492): reorder clubs within any league (Move up / Move down) and swap teams between leagues.

## 0.0.8
- **Original (OG) game emblems and flags**: loaded from `dt04.img` entry 77 (404 club/classic emblems and 81 national
  flags; all 248 clubs and 82 national teams of the OG `EDIT.bin` now display and export their real game emblem/flag,
  and can also be replaced via afs2fs into `dt04.img` entry 77). Patched games still prioritize `dt0f.img` entry 2739.
- Fixed `TexContainer` parsing containers with empty slots (`offset=0, size=0`, like `dt04.img` entry 77), so both the
  Teams tab and the Texture browser can open them cleanly.
- `Afs.repackLike` preserves stored WESYS headers whose second size field is `0`.
- Changing Tools > Game folder now refreshes the Teams tab immediately so emblems appear without reopening `EDIT.bin`.

## 0.0.7
- **Edited emblems inside the EDIT.bin**, the way option files license teams (works with the original game):
  50 slots of 128x128, the team points to one with its name record (u16 at 1446 = 0x8000 | slot).
  Teams tab: the emblem the game shows (edited emblem first), Import PNG (scaled to 128x128, saved with File > Save),
  Export PNG, "Use game emblem". Exported teams carry their emblem.
- Teams tab grouped with the game's own league table (dt04.img entry 34) when the game folder is known.

## 0.0.6
- **Team emblems** in the Teams tab: the emblem of each team (and the flag of national teams), with Export PNG /
  Import PNG / Flag PNG. They come from entry 2739 of dt0f.img (items "emblem_8080_<team id>_r"), as the PesJP patch
  installs them; a team without emblem gets a new item. Written at once through afs2fs into the file the game uses,
  with a backup in <kitserver>\editor-backups (never inside the afs2fs img folders).
- Patches with their kitserver in a "Server" folder (PesJP) are supported: afs2fs roots come from Server\config.txt.
- afs2fs file names are read like kitserver does ("..._2739 - copia.bin" is entry 2739 too).
- Texture browser: items compressed one by one (emblem packs) are read and written; containers keep their packing.

## 0.0.5
- **Textures in .img files** (Tools menu, Ctrl+T): every texture of any game .img as thumbnails with its internal
  name; export to PNG (256-colour textures keep their exact palette), import PNG (scaled to the original size,
  quantized to 256 colours when needed; DDS slots get a 32-bit DDS with mipmaps), export all / import a folder,
  restore the original. Imports go through kitserver's afs2fs: the .img files are never changed.
- Reads WE00 textures in 8, 24 and 32 bits and DDS (DXT1/3/5, 32-bit): all 6,296 textures of six game .img files.
- Tools > Game folder works without a kitserver GDB (only the img folder is needed for textures).

## 0.0.4
- Tested with the modded game (PesJP patch, 474 teams) and its second EDIT.bin: both open and save byte-identical.
- Squad and tactics: the 4 copies of the formation are no longer always written together (patches keep different
  formations in them). The window edits one copy (copy 1 = in use) and has "Copy to the other 3".
- Role codes used by patches (2, 11, 18, ...) are kept when dragging players.
- League groups: a `leagues.txt` next to the EDIT.bin (one per patch) is used first; Tools > Edit league groups makes
  it from the groups in use, with the names the teams have in that file. `leagues/PesJP.txt` for the PesJP patch.

## 0.0.3
- Teams tab ordered by region and league, with a title row per group (`leagues.txt`, built in; Tools > Edit league groups
  makes an editable copy next to the jar). Double-click a team for its squad and tactics; right click for more.
- **Squad and tactics** window: formation on a pitch (drag players), position of each player, run arrows, emphasis,
  marking, set-piece takers and captain, the 7 team-strategy sliders, swap starter/substitute, copy the formation of another team.
- **Export / import team** (`.pes13team`) and **player** (`.pes13player`), with GDB faces/hair and kits when the game folder is set.
  Ids are kept; no other team is changed by an import.
- **Release player**: out of all his teams, the best substitute takes a starter's place.
- **Kitserver 13 GDB** (Tools > Game folder): face/hair of a player in `faces\map.txt` (suggests BINs by name, imports outside BINs),
  kits of a team in `uni\map.txt` (kit.png preview, editable config.txt, import, disable/enable). Backups before writing.
- Tested with the original (OG) game's EDIT.bin: unchanged save is byte-identical.

## 0.0.2
- Player window, Appearance: new "Cap (goalkeeper)" box (byte 217 bit 6, found by putting a cap on Szczesny in the game).
- Tested with the EDIT.bin made by the game itself (save folder): opens, 341 teams, saves byte-identical.

## 0.0.1
- First version. Opens the PES 2013 PC `EDIT.bin` (encrypted or decrypted), saves it encrypted again
  (byte-identical when nothing changed) with a `.bak-<date>` backup of the old file.
- Teams tab: team list with search; name (all Latin languages at once, or per language), short name;
  supporter, shirt and shorts colours of the 3 kits; squad with shirt numbers and squad order.
- Transfers tab: two lists (a team, the free agents or all players), move, swap and release players.
- Player window: names (incl. Japanese), nationality, age, height, weight, foot, side, positions,
  the 26 abilities, form, weak foot, injury, P/S/H cards, face/hair/boots ids, body sizes, accessories.
- Tools: export players to CSV; decrypt / encrypt any PES 2013 save file.
