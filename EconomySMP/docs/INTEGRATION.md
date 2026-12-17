# Plugin integration contract

EconomySMP is the single source of truth for player money. The public facade is `ru.riann369.economysmp.EconomySMPAPI`. Dependent plugins should declare EconomySMP in `depend` when money operations are mandatory, or `softdepend` when integration is optional.

## API example

```java
OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
double cash = EconomySMPAPI.cash(player);
if (!EconomySMPAPI.withdraw(player, 250.0, "Clan upgrade")) {
    // insufficient funds or storage failure
    return;
}
```

All amounts use the same currency. The bank is not the Vault account. Call the API on the server thread. The API records transactions in EconomySMP's SQLite ledger.

## Clans

The `riann369/Clans` repository has been switched to require EconomySMP. Its economy adapter loads `EconomySMPAPI` from the EconomySMP plugin classloader and routes clan creation costs, clan-bank deposits and withdrawals through the cash account. Clans' own PvP cash rewards are disabled by default; EconomySMP owns PvP rewards and cooldowns.

Install EconomySMP before Clans and restart the server. Clans JAR version is `0.7.0`.

## Vault and EssentialsX

EconomySMP registers a Vault Economy provider for the cash account only. The separate bank remains available through EconomySMP commands/API. EssentialsX can remain installed; when a compatible external Vault provider is registered, EssentialsX routes economy integration through Vault. Disable conflicting EssentialsX economy commands as described in [ESSENTIALSX.md](ESSENTIALSX.md), then verify the active provider with `/vault-info`.

## Auction

The Auction JAR in the repository is a compiled binary and is not accompanied by its Java source or a published integration API. Its internal CurrencyManager cannot safely be patched based on class names alone. If Auction uses Vault Economy, it should see EconomySMP as the provider after the Vault check. If it stores or mutates money in its own database, that part is not yet integrated: the Auction source or a documented public API is required before it can be safely converted. Do not remove the existing Auction JAR or assume its balances have migrated.
