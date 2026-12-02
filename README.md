# DOOM: Hell Invasion — Space Haven Mod (`v1.1.0`)

![DOOM Hell Invasion Preview](preview.png)

Standalone demonic faction & contagious infestation mod (`modid=926000`) for **Space Haven (`1.0.4`)** powered by **Space Haven Mod Loader (`0.12.5+`)** and **AspectJ Load-Time Weaving**.

Brings the **Demonic Legions of DOOM** into Space Haven alongside vanilla Aliens, introducing **6 custom demonic entities**, **85 isometric pixel-art sprites**, real-time fireballs and plasma projectiles, **cross-ship Hell Portal contagion**, live interior telemetry on infested vessels, and **Argent Energy** loot drops.

---

## Key Features

| Feature | Details |
|---|---|
| **6 Custom Demonic Entities** | • **Infernal Imp (`cid=926011`, ~115 HP):** Agile stalker with flaming claws and ranged **Hell Fireballs**.<br>• **Pinky Demon (`cid=926012`, ~185 HP):** Heavy assault tank with high-speed **Bull-Rush Dash**.<br>• **Cacodemon (`cid=926013`, ~210 HP):** Iconic floating one-eyed crimson sphere firing **Crimson Lightning Orbs**.<br>• **Baron of Hell (`cid=926014`, ~340 HP):** Towering minotaur elite hurling **Emerald Hell Plasma**.<br>• **Hell Gore Nest (`cid=926015`, ~280 HP):** Pulsing demonic altar that corrupts decks, spawns waves, and launches **Cross-Ship Hell Rifts**.<br>• **Hell Portal (`cid=926016`, ~165 HP):** Dimensional vortex opened inside invaded ships; if not destroyed within `50s`, **matures into a permanent Gore Nest**. |
| **Contagious Cross-Ship Infestation** | Derelicts and active NPC ships can harbor a live **Hell Infestation** anchored by a Gore Nest. Living Gore Nests periodically fire visible **Hell Rift Orbs** across space (and on the Tactical Map) into other ships in the sector — opening an interior **Hell Portal** without depressurizing the hull. If an NPC crew falls, their ship becomes a new Infested Derelict spreading portals to the rest of the sector! |
| **Custom Isometric Pixel-Art & Hellish Decor** | 85 custom isometric sprites with Space Haven outlines, full-lit emissive fire/plasma glow, 5-angle walk animations, plus **Floor Pentagram Seals (`mid=926040`)** and **Skull & Brimstone Totems (`mid=926041`)** bathing infested decks in crimson light even without power. |
| **Zero Hull-Breach Projectiles & Argent Loot** | Demonic fireballs and plasma bolts burn and injure units without breaching exterior ship hulls. Slaying demons and closing Gore Nests/Portals drops **Hyperium, Energium, Energy Cells, Energy Rods/Blocks, Hyperfuel, and Biomass** (plus dissectable corpses at the Autopsy Table). |

---

## Installation (Plug & Play)

1. Ensure **[Space Haven Mod Loader `v0.12.5+`](https://github.com/CyanBlob/spacehaven-modloader)** (with AspectJ weaving support) is installed for Space Haven `1.0.4`.
2. Copy the [`mod/`](mod/) folder from this repository into your Space Haven `mods` directory and rename it to `DoomHellInvasion`:
   ```text
   SpaceHaven/
   └── mods/
       └── DoomHellInvasion/
           ├── info.xml
           ├── DoomHellInvasion.jar
           ├── preview.png
           ├── library/
           ├── patches/
           └── textures/
   ```
3. Launch Space Haven via the Mod Loader and enable **DOOM: Hell Invasion**.

---

## Building & Installing from Source (Windows / PowerShell)

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build_and_install.ps1
```

---

## Mod Configuration (`info.xml` / Mod Loader UI)

- `{ConvertAlienDerelictChance}` — % of Alien Derelicts converted into DOOM Hell Infestations *(Default: `38`)*
- `{EmptyDerelictHellChance}` — % of unexplored empty Derelicts starting with a Gore Nest *(Default: `32`)*
- `{NpcShipInfestationChance}` — % of active NPC ships in a sector starting with an onboard Hell outbreak *(Default: `4`)*
- `{MaxDemonsPerGoreNest}` — Maximum simultaneous demons per infested ship *(Default: `7`)*
- `{CrossShipPortalIntervalSec}` — Average interval (seconds) for an infested ship to launch a Hell Portal at another ship (`0` = Disable; *Default: `150`*)
- `{PortalToGoreNestSec}` — Seconds until an unclosed Hell Portal matures into a new Gore Nest *(Default: `50`)*
- `{OccupiedNpcPortalChance}` — % chance a Cross-Ship Portal targets an occupied NPC ship *(Default: `8`)*
- `{AllowPortalsToPlayerShip}` — Allow Infested Ships to open Hell Portals aboard the player's ship (`1` = Yes, `0` = No; *Default: `1`*)
- `{PlayerShipPortalWeight}` — % weight for targeting the player's ship when enabled *(Default: `5`)*
- `{HellRiftIntervalSec}` — Spontaneous rift interval (seconds) if no Gore Nest exists in the sector (`0` = Gore Nests only; *Default: `420`*)
- `{EnableDemonFireballs}` — Enable ranged fireballs & plasma attacks for Imps, Cacodemons, and Barons *(Default: `1`)*
- `{EnableArgentLootDrops}` — Drop Argent Energy resources when eliminating demons, Portals, and Gore Nests *(Default: `1`)*

---

## Technical Architecture

- **`src/mod/doomhell/DoomHellAspect.java`** — AspectJ weaving hooks integrating demonic AI, ranged projectile attacks, Bull-Rush charges, loot drops, and cross-ship Hell Rift launches into the main simulation loop.
- **`src/mod/doomhell/DoomHellManager.java`** — Core infestation director managing Derelict/NPC conversion, Gore Nest spawning, Portal-to-Gore-Nest maturation, and sector-wide contagion.
- **`src/mod/doomhell/HellVisionTracker.java`** — Real-time interior visibility tracker revealing ongoing demonic battles aboard infested ships.
- **`src/mod/doomhell/DoomHellConfig.java`** — Runtime configuration loader for `info.xml` Mod Loader parameters.
