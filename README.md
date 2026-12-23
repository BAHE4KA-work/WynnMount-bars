# Wynn Mount Training Bars

Client-side **Fabric** quality-of-life mod for **Minecraft 26.4** tailored to **Wynncraft** mounts: live HUD training progress bars, completion sound cues, Mount Feeder overlays, a Feeding & Breeding calculator, and an interactive Feeding TODO tracker.

## Features

- **Live Mount Training HUD**
  - Displays clean progress bars **only while riding a mount** with Wynncraft's **Mount Training** toggle enabled.
  - Shows **only unfilled stats** (`current < current limit`) and automatically removes each stat bar the instant it reaches its limit.
  - Auto-syncs the `Mount Training` toggle (`Enabled` / `Disabled`) directly from Wynncraft's **Mount Settings** menu.
  - **Smart Silent Auto-Sync**: refreshes mount stats once per second while riding **only when at least one stat is still unfilled** and no GUI is open — without flashing your inventory screen.
  - **Training Completion Sound**: plays the vanilla Minecraft level-up fanfare (`entity.player.levelup`) when all stats reach their current limits (plus a subtle XP orb chime when individual stats cap out while others remain). Toggleable via `/mountbars sound`.

- **Mount Feeder Enhancements**
  - Adds a **Calculator** button directly inside Wynncraft's **Mount Feeder** GUI.
  - Displays compact **single-line live feeding timers and projected stat changes** (including breeding timers) next to every active mount row on the left side of the Mount Feeder.

- **Feeding & Breeding Calculator (`/mountbars calc`, `/mountbars breed`)**
  - **Feeding Tab**: computes optimal material plans across all 112 Wynncraft gathering materials (`Current Tier`, `Step by Step`, `Min Feeds`, optional tier cap, automatic inclusion of items already queued in the Mount Feeder), rendered with **live Wynncraft server resource pack icons** (with vanilla fallbacks).
  - **Breeding Tab**: 5,000-run Monte Carlo offspring estimator predicting potential, average, and 25–75% / min–max stat distributions for any two mounts (`Current Limits` or `If Maxed`).
  - Export plans to clipboard, chat, or straight to the on-screen **Feeding TODO** overlay.

- **Feeding TODO Overlay (`/mountbars todo`)**
  - Keeps your required feeding materials visible on the HUD and inside container screens (bank, Trade Market, Mount Feeder).
  - Tracks live `have / need` counts directly from your inventory using Wynncraft resource pack icons.
  - Easily hide, show, clear, or reposition/scale independently from the training HUD via `/mountbars pos`.

- **Multilingual Support**
  - Built-in localizations for **English (`en_us`)**, **Russian (`ru_ru`)**, **French (`fr_fr`)**, and **Spanish (`es_es`)**.

## Commands

All commands work under `/mountbars` (or alias `/wmb`):

| Command | Description |
|---|---|
| `/mountbars status` | Show mod state, Mount Training sync state, active mount, and unfilled stats |
| `/mountbars pos` | Drag and scroll-scale both the Training HUD and Feeding TODO overlays |
| `/mountbars calc` | Open the Mount Feeding Calculator |
| `/mountbars breed` | Open the Mount Breeding Calculator |
| `/mountbars todo [hide\|show\|clear\|scale]` | Control the Feeding TODO overlay |
| `/mountbars sound` | Toggle the training completion sound |
| `/mountbars preview` | Toggle preview mode for positioning the training HUD |
| `/mountbars scale <0.5..2.0>` | Set Training HUD scale |
| `/mountbars percent` / `header` | Toggle percentages or header on the Training HUD |
| `/mountbars training <on\|off>` | Manually override Mount Training state (auto-syncs with Mount Settings) |
| `/mountbars autosync [0.5..10.0]` | Toggle or set silent inventory sync interval (seconds) |
| `/mountbars toggle` / `debug` / `reset` | Toggle mod, PowerUP debug logging, or reset HUD layout |

## Requirements

- **Minecraft**: `26.4`
- **Mod Loader**: Fabric Loader `>= 0.18.0`
- **Dependencies**: [Fabric API](https://modrinth.com/mod/fabric-api)
- **Environment**: Client-side only

## Building from Source

Requires **JDK 25**.

```bash
./gradlew clean test build
```

The built JAR is written to `build/libs/wynn-mount-bars-<version>+mc26.4.jar`.

## License

[MIT](LICENSE) © 2026 BAHE4KA1

- Source: https://github.com/BAHE4KA-work/WynnMount-bars
- Issues: https://github.com/BAHE4KA-work/WynnMount-bars/issues
