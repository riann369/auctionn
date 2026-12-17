# Plugin integration contract

Use the public facade `ru.riann369.economysmp.EconomySMPAPI` from dependent plugins. Add `EconomySMP` to `depend` (hard dependency) or `softdepend` (optional integration) in the dependent plugin's plugin.yml.

Example:
```java
OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
double cash = EconomySMPAPI.cash(player);
if (!EconomySMPAPI.withdraw(player, 250.0, "Clan upgrade")) {
    // insufficient funds or storage failure
    return;
}
```

All amounts are in the same server currency. The bank is not the Vault account. Call the API on the server thread. The API records transactions in EconomySMP's SQLite ledger.

The Auction binary currently committed in this repository is not accompanied by its Java source or a published integration API. Its internal CurrencyManager cannot safely be patched based on class names alone. The bridge above is ready for an Auction source integration, but the existing Auction jar has not yet been converted to use it.
