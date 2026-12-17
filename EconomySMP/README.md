# EconomySMP

Standalone Paper 1.21.11 / Java 21 economy plugin for the auctionn server.

## Build
Run `mvn clean package` from this directory. The shaded jar is written to `target/economysmp-1.0.0.jar`.

## Install
1. Put the jar in `plugins/`.
2. Keep Vault installed if other plugins need a Vault economy provider. EconomySMP exposes **cash** as Vault's single balance; the separate bank is available through EconomySMP commands/API only.
3. Restart once to generate the SQLite database and configuration.
4. Configure prices and rewards in `plugins/EconomySMP/`.

## NPC commands
The shop command can be run as the player: `/shop farmer`, `/shop fisherman`, `/shop miner`, `/shop hunter`, `/shop all`. This is suitable for NPC plugins configured to execute commands as the clicking player. For console execution use `shop <player> <type>`.

## Commands
- `/balance`, `/bal`
- `/bank`, `/bank deposit <amount>`, `/bank withdraw <amount>`
- `/pay <player> <amount>`, `/paytoggle`, `/baltop`
- `/money help`, `/money history`, `/money info <player>`
- Admin: `/money give|take|set <player> <amount>` or conflict-free `/esmp give|take|set <player> <amount>`, `/esmp bank give|take|set <player> <amount>`, `/esmp reset <player>`, `/esmp reload`
- `/shop <farmer|fisherman|miner|hunter|all>`
- NPC-friendly: `/npcshop <farmer|fisherman|miner|hunter|all>`; for Citizens, add a player-executed NPC command such as `/npc command add -p npcshop farmer` while the intended NPC is selected.

## Integration notes
Vault is a one-account interface, so it maps to cash. Bank funds remain separate. Existing Auction binary is present in the parent repository, but its source/API is not present there; no unsupported direct calls into its internal classes are made. To make Auction transactions use EconomySMP as their sole backend, its source or a documented public API is required. Do not delete the existing Auction jar.
