# Unified SMP plugin — migration plan

## Target
Build one Paper plugin JAR with three internal modules:
- **economy** — EconomySMP remains the only source of player cash and bank balances, transaction ledger, Vault provider, rewards and shops.
- **auction** — AcAuction listing/search/GUI/bounty features are migrated into the same plugin and use the economy service for every escrow, listing fee, purchase, refund and seller payout.
- **clans** — Clans commands, storage, territory, chat, wars and Telegram features become an internal module and call the economy service directly for clan creation/territory costs.

The final server installation should have one plugin entry (final name to be selected after the migration), one plugin.yml, and one shared lifecycle. No module should register a second Vault provider.

## What repository inspection confirms
- EconomySMP is source-available under EconomySMP/, Java 21 / Paper 1.21.11.
- Clans is source-available in the separate riann369/Clans repository, Java 21 / Paper 1.21.11.
- The AcAuction binary is present as acauction-1.1.1 (1).jar (14,371,956 bytes). Its archive contains application classes under dev/acauction/, including AuctionService, CurrencyManager, MoneyCommand, BountyManager, GUI classes and an embedded SQLite JDBC driver. This is not just a dependency JAR; it contains the auction plugin implementation and a currency subsystem.
- The AcAuction archive also embeds its own config.yml and plugin.yml. The actual currency backend and database schema must be verified from the decompiled CurrencyManager before migrating balances or replacing money calls.

## Non-negotiable migration rules
1. Do not delete or overwrite the three working source repositories during migration.
2. Do not blindly merge plugin.yml files. Bukkit/Paper loads one plugin main class and one descriptor; module startup/shutdown must be refactored into that host.
3. Do not keep AcAuction's currency as a second wallet. All auction debits/credits must call the central EconomyService.
4. Preserve old auction and clan data. Add explicit import/migration code and backups before changing schemas; never reset player balances or listings.
5. Keep existing commands as compatibility aliases where they do not conflict. Resolve collisions deliberately (especially /money).
6. Keep Vault registration in the economy module only. EssentialsX may remain installed for non-economy features, but its money commands should stay disabled and Vault should resolve to the unified plugin.
7. Do not ship the unified JAR until module lifecycle, commands, migrations and clean Paper startup have passed CI and a server smoke test.

## Planned implementation order
1. Decompile and inspect AcAuction currency and persistence code (inspection workflow writes only selected source excerpts to CI logs; it does not publish decompiled source files).
2. Build the new host plugin and move EconomySMP source into an internal economy module without changing its data model.
3. Move Clans source into an internal module; replace the current reflection bridge with direct calls to the shared economy service.
4. Port AcAuction source into an internal auction module; replace all currency operations with the shared economy service and migrate existing auction data.
5. Consolidate descriptors, commands, permissions, configs, dependencies and shading.
6. Run Maven/CI tests, then provide a staged migration guide and rollback path.

## Current status
This branch is a safe migration workspace. The three original projects remain untouched. The AcAuction bytecode inspection workflow is being used to determine whether its currency implementation can be safely ported; no claim is made yet that the auction is integrated or that balances have been migrated.


The inspection workflow extracts plugin.yml and config.yml directly from the JAR archive, then prints decompiled currency and auction classes for review.

The AcAuction inspection has confirmed a standalone money wallet in ac_balances, a /money command, a configurable starting-money grant and daily reward, and a 5% auction commission. Before unifying, these money flows and the existing wallet data must be reconciled with EconomySMP.

The decompiler review is also checking join-time grants and bounty escrow so the compatibility layer does not accidentally mint duplicate starting/daily money when it is switched to the central wallet.
