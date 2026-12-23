# Modrinth Release Package Guide

This file contains:
1. A **ready-to-paste Modrinth project description** (Summary + Body).
2. A **upload checklist** with exact metadata values for Modrinth.

---

## 1. Ready-to-Paste Modrinth Summary (short tagline, max 250 chars)

> Live Wynncraft mount training HUD bars, level-up completion sound, Mount Feeder timers, Feeding & Breeding calculator with server icons, and a Feeding TODO overlay.

---

## 2. Ready-to-Paste Modrinth Project Body

```markdown
**Wynn Mount Training Bars** is a client-side **Fabric** quality-of-life mod for **Wynncraft** that streamlines mount training, feeding, and breeding.

---

### Features

#### Live Mount Training HUD
- Shows compact, color-coded progress bars **only while you are riding a mount** and Wynncraft's **Mount Training** toggle is enabled.
- Displays **only unfilled stats** (`current < current limit`) and removes each bar automatically as soon as it reaches its limit.
- Auto-syncs `Mount Training` (`Enabled` / `Disabled`) directly from Wynncraft's **Mount Settings** menu.
- **Smart Silent Auto-Sync**: refreshes mount stats once per second in the background while riding **only when at least one stat still needs training** and no screen is open — no flashing inventory GUI.
- **Vanilla Level-Up Sound**: plays the classic Minecraft level-up fanfare when all mount stats finish training to their current limits (plus a subtle chime as individual stats cap out). Toggle anytime with `/mountbars sound`.

#### Mount Feeder Overlay & Quick Calculator Button
- Adds a **Calculator** button directly inside Wynncraft's **Mount Feeder** GUI.
- Shows clean **single-line live feeding timers and projected stat changes** (and breeding timers) to the left of every active mount row in the feeder.

#### Feeding & Breeding Calculator
- **Feeding Planner** (`/mountbars calc`): solves optimal material combinations across all 112 Wynncraft gathering materials (`Current Tier`, `Step by Step`, `Min Feeds`, optional tier cap, and optional inclusion of food already queued in the feeder).
- **Wynncraft Server Resource Pack Icons**: renders authentic material icons straight from Wynncraft's live server resource pack (with graceful vanilla fallbacks).
- **Breeding Estimator** (`/mountbars breed`): 5,000-run Monte Carlo offspring simulator predicting Potential and per-stat distributions (`Current Limits` or `If Maxed`).
- One-click export to **Clipboard**, **Chat**, or the on-screen **Feeding TODO** overlay.

#### Feeding TODO Overlay
- Displays your planned feeding materials with live `have / need` inventory counts right on your HUD and inside container menus (Bank, Trade Market, Mount Feeder).
- Move and resize both HUD panels freely via `/mountbars pos`, or hide/clear the list via `/mountbars todo hide|show|clear`.

#### Built-in Languages
- English (`en_us`)
- Русский (`ru_ru`)
- Français (`fr_fr`)
- Español (`es_es`)

---

### Commands (`/mountbars` or `/wmb`)

- `/mountbars pos` — drag & scroll-scale the Training HUD and Feeding TODO panels
- `/mountbars calc` / `/mountbars breed` — open the Feeding or Breeding calculator
- `/mountbars todo [hide|show|clear|scale]` — control the Feeding TODO overlay
- `/mountbars sound` — toggle the training completion sound
- `/mountbars autosync [0.5..10.0]` — toggle or adjust silent inventory sync interval
- `/mountbars status` — inspect current mount, unfilled stats, and toggle state
- `/mountbars preview` / `percent` / `header` / `scale <0.5..2.0>` / `toggle` / `reset`

---

### Requirements

- **Minecraft 26.4** (client-side only)
- **Fabric Loader** `0.18.0+`
- **Fabric API**
```

---

## 3. Modrinth Upload Checklist

- **File to upload**: `build/libs/wynn-mount-bars-1.6.0+mc26.4.jar`
- **Project Icon**: `src/main/resources/assets/wynnmountbars/icon.png` (256×256 PNG, also bundled inside the JAR)
- **Project Type**: Mod
- **Environment**: Client-side (`Client: Required`, `Server: Unsupported`)
- **Loader**: `Fabric`
- **Game Version**: `26.4`
- **Required Dependency**: `Fabric API` (`P7dR8mSH`)
- **Categories**: `Utility`, `Game Mechanics` (optional: `Optimization` — skip; `Quality of Life` / `Utility` fits best)
- **License**: `MIT`
- **Version Number**: `1.6.0+mc26.4`
- **Release Channel**: `Release`
- **Changelog**: copy the `[1.6.0+mc26.4]` section from `CHANGELOG.md`
- **Author**: `BAHE4KA1`
- **Source Code URL**: `https://github.com/BAHE4KA-work/WynnMount-bars`
- **Issues URL**: `https://github.com/BAHE4KA-work/WynnMount-bars/issues`
- **Gallery Screenshots (recommended)**:
  1. Training HUD while riding with unfilled bars visible
  2. Mount Feeder GUI showing left-side live feeding timers/changes + right-side Calculator button
  3. Feeding Calculator tab with Wynncraft material icons & multi-step plan
  4. Breeding Calculator tab with offspring forecast
  5. Feeding TODO overlay visible inside inventory/bank/Trade Market
