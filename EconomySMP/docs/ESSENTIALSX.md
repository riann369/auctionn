# EssentialsX: единая экономика через EconomySMP

EconomySMP — единственный источник баланса. Он регистрирует свой Vault Economy provider с приоритетом Highest. EssentialsX должен использовать сторонний Vault provider, а не собственную экономику; это штатный механизм EssentialsX при обнаружении совместимой Vault-экономики.

## Отключение конфликтующих команд EssentialsX

Открой `plugins/Essentials/config.yml` и добавь перечисленные ниже команды в уже существующий список `disabled-commands:`. Не создавай второй ключ `disabled-commands:`.

```yaml
disabled-commands:
  - balance
  - bal
  - pay
  - baltop
  - balancetop
  - money
  - sell
  - eco
  - economy
```

Если эти строки уже присутствуют, не дублируй их. `money` — это также алиас баланса EssentialsX; его отключение освобождает имя для EconomySMP. Для администрирования всё равно используй однозначную `/esmp`, чтобы не зависеть от разрешения конфликтов команд другими плагинами.

## Применение и проверка

1. Убедись, что в `plugins/` есть `EconomySMP`, `Vault` и EssentialsX.
2. Удали старые дубликаты JAR EconomySMP, оставь одну актуальную версию.
3. Полностью перезапусти сервер — не используй `/reload`.
4. Выполни `/vault-info` (если команда доступна) и проверь, что Economy provider — `EconomySMP`, а не EssentialsX.
5. Проверь `/balance`, `/pay <игрок> <сумма>`, `/baltop` и административную `/esmp give <игрок> <сумма>`.

Если Vault показывает EssentialsX как активный Economy provider, пришли стартовый лог Vault, EssentialsX и EconomySMP: не следует считать переключение состоявшимся, пока provider не проверен.

## Важно

Отключение команд не удаляет EssentialsX и не отключает его homes, warps, kits, spawn или другие функции. EssentialsX может оставаться установленным. Другие плагины, которые используют Vault, должны получать EconomySMP как provider после проверки через `/vault-info`.
