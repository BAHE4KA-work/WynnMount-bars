# Changelog

All notable changes to **Wynn Mount Training Bars** are documented in this file.

## [1.6.0+mc26.4] - 2026-12-23

### Added
- **Training completion sound**: plays the vanilla big level-up sound (`entity.player.levelup`) when all mount stats finish training to their current limits, plus a subtle XP orb chime when individual stats finish while others remain. Toggleable with `/mountbars sound`.
- **Full multilingual support**: added **English (`en_us`)**, **French (`fr_fr`)**, and **Spanish (`es_es`)** localizations alongside **Russian (`ru_ru`)** across all HUDs, screens, overlays, and commands.
- **Mod icon & Modrinth release metadata**: added crisp pixel-art `icon.png`, updated `fabric.mod.json`, added `README.md`, `CHANGELOG.md`, `MODRINTH.md`, and localization integrity unit tests.

### Changed
- Standardized pure-Java duration formatting fallbacks and localized all UI durations per Minecraft client language.

## [1.5.0+mc26.4]

### Added
- **Breeding Calculator tab** (`/mountbars breed` and `Breeding` tab inside the calculator) using a 5,000-run Monte Carlo offspring estimator (`Current Limits` / `If Maxed`, parent auto-fill, swap/copy, clipboard & chat export).

## [1.4.0+mc26.4]

### Added
- **Feeding TODO overlay** (`/mountbars todo`) with live inventory progress (`have/need`) rendered on HUD and inside container GUIs, plus dual-panel dragging & scaling in `/mountbars pos`.
- **Wynncraft server resource pack material icons** for all 112 gathering materials (including animated sprite-sheet frame cropping and vanilla fallbacks).

### Changed
- **Smart Silent Auto-Sync**: auto-sync now runs only when at least one mount stat is still unfilled (`current < cap`).

## [1.3.0+mc26.4]

### Added
- Material icons inside the Feeding Calculator material breakdown.
- Single-line live feeding timers & projected stat change previews on the left side of the Mount Feeder GUI.

## [1.2.0+mc26.4]

### Added
- Silent background inventory sync once per second while riding with Mount Training active (suppresses inventory GUI flash).

## [1.1.0+mc26.4]

### Added
- Live PowerUP / EXP-bar tracking while riding.
- Standalone **Mount Feeding Calculator** with a shortcut button directly inside Wynncraft's Mount Feeder.

## [1.0.0+mc26.4]

### Added
- Initial Fabric 26.4 release: live mount training progress bars while riding with Mount Training enabled, hiding filled stats automatically and syncing state from Mount Settings.
