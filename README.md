# Essential Utils

![Java](https://img.shields.io/badge/Java-25-orange)
![Gradle](https://img.shields.io/badge/Gradle-9.9+-brightgreen)
![PaperMC](https://img.shields.io/badge/PaperMC-26.4.1-blue)
![Folia](https://img.shields.io/badge/Folia-26.3-success)

> A **Folia-optimized survival utilities plugin** for Paper 26.1+ (26.4.1) and Folia 26.1.2+ (26.3).
> Provides intuitive tree felling, vein mining, auto-farming, chunk loading, and a customizable tab menu with Adventure/MiniMessage actionbar feedback.

---

## Features

### Tree Feller

Break entire trees with a single swing! Activated by **crouching while using an axe**.

- Breaks all connected logs AND natural leaves (including tall trees)
- Calculates proper **sapling, apple, and stick drops** based on vanilla mechanics
- **Auto-replants saplings** at the stump with a green sparkle effect
- Shows active indicator in actionbar while crouching with an axe (and updates on hotbar swap)
- Displays configurable summary of harvested items when complete

### Vein Miner

Mine connected ore veins effortlessly. **Always active** when using a pickaxe.

- Mines all connected ores including **diagonal blocks** (3x3x3 search)
- Full **Fortune enchantment** support with accurate vanilla drop rates (`ore_drops` for coal/diamond/emerald/quartz/iron/gold/lapis/copper/nether gold, `uniform_bonus_count` for redstone)
- **Silk Touch** support - drops ore blocks directly
- Respects tool tier requirements via Paper's `isPreferredTool` API (supports Copper pickaxes and future tiers)
- Protects tools from shattering on the last durability point using Paper's Data Component API
- **XP drops** at the original ore location

### Auto Farm

Harvest crops in an area with your hoe. **Always active** when using a hoe on mature crops.

- Harvests all mature crops in a configurable radius (safe across chunk/region boundaries)
- **Auto-replants** seeds automatically
- Harvests **sweet berry bushes** properly (drops berries and resets to age 1 without destroying the bush)
- Supports wheat, carrots, potatoes, beetroots, nether wart, cocoa, melons, pumpkins, and sweet berry bushes

### Chunk Loader

Keep your farm chunks loaded even when offline. Activated by **crouching + breaking a crop** or via `/chunk claim`.

- Claims chunks to keep them loaded using Folia-safe `RegionScheduler` chunk tickets
- Configurable per-player chunk limit (default: 9 chunks / 3x3 area), bypassable via `essentialutils.chunkloader.bypass`
- Persists claims in `plugins/EssentialUtils/chunks.yml` using async atomic writes (auto-migrates legacy `config.yml` claims)
- Periodic validation ensures chunks stay loaded

### Tab Menu

Animated player list header and footer with server stats.

- Rainbow gradient animated server logo (precomputed once per frame)
- Real-time stats: players, ping, TPS (automatically omitted on Folia), memory, and claimed chunks
- Fully configurable header/footer with compact and expanded display modes

---

## Activation

| Feature | Activation | Indicator |
|---------|------------|-----------|
| **Tree Feller** | Crouch + break log with axe | Shows active message while crouching with axe |
| **Vein Miner** | Break ore with pickaxe | Summary shown after mining completes |
| **Auto Farm** | Break mature crop with hoe | No indicator (silent) |
| **Chunk Loader** | Crouch + break crop with hoe (or `/chunk claim`) | Shows claim confirmation on claim |

---

## Commands

### Admin Commands (`/eutils`, `/eu`, `/essentialutils`)

```bash
/eutils status                               # View all module states
/eutils enable <module>                      # Enable a module (live)
/eutils disable <module>                     # Disable a module (live)
/eutils reload                               # Reload configuration and services
/eutils chunks list [player]                 # List all or a player's claimed chunks
/eutils chunks unclaim <world> <x> <z>       # Force unclaim a chunk
/eutils chunks stats                         # View chunk loader statistics
/eutils update                               # Check for updates
/eutils update download                      # Download the latest verified release JAR
```

**Modules:** `treefeller`, `veinminer`, `autofarm`, `chunkloader`, `tabmenu`

### Player Commands (`/chunk`, `/chunks`, `/farmchunk`)

```bash
/chunk claim                                 # Claim current chunk
/chunk unclaim                               # Unclaim current chunk
/chunk list                                  # List your claimed chunks
/chunk info                                  # View info for the current chunk
```

---

## Permissions

| Permission | Description | Default |
|------------|-------------|---------|
| `essentialutils.admin` | Access to admin commands | OP |
| `essentialutils.use` | Use all EssentialUtils features | true |
| `essentialutils.treefeller` | Use Tree Feller | true |
| `essentialutils.veinminer` | Use Vein Miner | true |
| `essentialutils.autofarm` | Use Auto Farm | true |
| `essentialutils.chunkloader` | Use Chunk Loader | true |
| `essentialutils.chunkloader.bypass` | Bypass chunk limits | OP |

---

## Configuration

Actionbar messages support both **MiniMessage** tags (e.g. `<green>Tree Feller Active`) and legacy `&` color codes (including hex).

Chunk claims are stored separately in `plugins/EssentialUtils/chunks.yml` so `config.yml` stays clean. Legacy `chunkloader.claims` entries in `config.yml` are migrated automatically on startup.

See [`src/main/resources/config.yml`](src/main/resources/config.yml) for all configuration options and defaults.

---

## Auto-Updater

The plugin checks for updates via GitHub Releases using Java's `HttpClient`:

- Checks for updates on server startup (on Paper/Folia's `AsyncScheduler`)
- Notifies admins on join via their entity scheduler with a clickable link
- Validates GitHub repository identifiers, version strings, HTTPS GitHub download URLs, download path containment, and max artifact size (50 MB)
- Writes downloads atomically to `plugins/update/`

---

## Project Structure

```
src/main/java/org/cryptofyre/essentialUtils/
├── EssentialUtils.java           # Main plugin class & live reload coordination
├── config/
│   ├── PluginConfig.java         # Bounds-checked configuration wrapper
│   └── ConfigMigrator.java       # Config version migration & smart merge
├── command/
│   └── AdminCommands.java        # Brigadier commands with Adventure Components
├── features/
│   ├── Feature.java              # Feature interface
│   ├── tree/TreeAssistFeature.java
│   ├── vein/VeinMineFeature.java
│   ├── farm/AutoFarmFeature.java
│   └── chunkloader/ChunkLoaderFeature.java
├── indicator/
│   ├── ActionBarService.java     # Timed/persistent Adventure actionbars
│   └── TabMenuService.java       # Animated tab menu (shared frame rendering)
├── listener/
│   └── ActivationListener.java   # Event & permission handling
├── state/
│   ├── PlayerState.java          # Player state enum
│   └── StateManager.java         # Thread-safe session tracking
├── updater/
│   └── UpdateChecker.java        # Hardened GitHub release checker
├── util/
│   ├── BlockUtil.java            # Coordinate packing & region safety checks
│   ├── FortuneUtil.java          # Vanilla Fortune/XP calculations
│   ├── HarvestUtil.java          # Tool tier & isPreferredTool checks
│   ├── LeafDropUtil.java         # Sapling/apple/stick drop rates
│   ├── Materials.java            # Tag-backed log/leaf/tool checks
│   ├── Protection.java           # GameMode & world border checks
│   └── TextUtil.java             # Adventure / MiniMessage / legacy parser
└── work/
    ├── WorkService.java          # Folia-safe work processing & durability
    ├── WorkQueue.java            # Thread-safe per-player work queue
    ├── WorkItem.java             # Work unit definition
    └── VeinMineResult.java       # Mining session tracking
```

---

## Build & Test

Requires:
- JDK **25** (automatically provisioned via Gradle toolchain if not installed)
- Gradle **9.9+** (wrapper included)

```bash
./gradlew clean build
```

Run a local test server:

```bash
./gradlew runServer   # Paper 26.4.1
./gradlew runFolia    # Folia 26.3
```

---

## Folia Compatibility

- Uses `player.getScheduler()` for per-player work, notifications, and actionbars
- Uses `Bukkit.getRegionScheduler()` for plugin chunk tickets, cross-region XP/drops, and validation
- Uses `Bukkit.getAsyncScheduler()` for HTTP update checks and atomic `chunks.yml` writes
- Guards all BFS/radius scans with `BlockUtil.isAccessible()` (`isChunkLoaded` + `isOwnedByCurrentRegion`)
- Thread-safe state with `ConcurrentHashMap`, `ConcurrentLinkedDeque`, and `ThreadLocalRandom`
- Detects unsupported `Bukkit.getTPS()` once on startup without throwing per-tick exceptions

---

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines on how to contribute to this project.

---

## License

MIT © 2025 cryptofyre
