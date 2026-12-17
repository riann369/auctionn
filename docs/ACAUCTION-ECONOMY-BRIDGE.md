# AcAuction → EconomySMP wallet bridge

This branch contains a compatibility build for AcAuction 1.1.1.

## What the bridge changes
- AcAuction MONEY balance reads now use EconomySMP cash.
- AcAuction auction purchases debit EconomySMP cash; seller payouts and bounty payouts credit EconomySMP cash.
- Bounty contributions/refunds also use EconomySMP cash.
- The old AcAuction /money command is removed from the patched plugin descriptor; EconomySMP owns money commands.
- AcAuction no longer grants its own 1000 starting-money on join. New-account starting cash is controlled only by EconomySMP.
- The old ac_balances rows are imported into EconomySMP once per UUID using an idempotency key stored in EconomySMP's external_operations table. The old rows remain in auction.db as a rollback/reference copy.
- The original JAR is not overwritten. CI creates a separate acauction-economysmp.jar artifact.

## Build and installation
1. Stop the server and back up plugins/AcAuction/auction.db and plugins/EconomySMP/economy.db.
2. Build/download the acauction-1.1.2-economysmp artifact from the Actions run for this branch.
3. Keep EconomySMP installed and replace only the old AcAuction JAR with the patched artifact. Do not leave both AcAuction JARs in plugins/.
4. Start the server and confirm EconomySMP loads before AcAuction.
5. Check /vault-info; the Vault provider should be EconomySMP. Check balances before/after a test auction and bounty.
6. Keep the backups until import totals and auction/bounty behavior are verified.

## Important
- The bridge artifact is still a separate AcAuction plugin JAR. It is an intermediate compatibility step, not yet the final single-JAR consolidation.
- Clans already calls the EconomySMP API, but remains a separate JAR in this stage.
- A true single plugin requires moving the source modules under one Paper JavaPlugin lifecycle and consolidating plugin.yml, commands, configs, listeners and data folders. Do not simply shade the existing plugin JARs together.
- Existing AcAuction wallet amounts are added to current EconomySMP cash once. They are not copied over repeatedly on restart.

The patched JAR retains its original module-info.class; the build updates only the wallet adapter class and plugin.yml resources.
