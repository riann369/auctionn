# EssentialsX command ownership

EconomySMP owns player balances and payments. In `plugins/Essentials/config.yml`, add these entries under the existing `disabled-commands:` list (do not create a second key):

```yaml
disabled-commands:
  - balance
  - bal
  - pay
  - baltop
  - eco
```

If another plugin currently owns `/money`, disable that plugin's money command too. EssentialsX does not need to be removed. Restart the server after editing the configuration and verify `/balance`, `/pay`, `/baltop` and `/money help` resolve to EconomySMP.

Do not disable EssentialsX unrelated commands. `/bank` is provided by EconomySMP; check for another plugin registering that label if it resolves elsewhere.
