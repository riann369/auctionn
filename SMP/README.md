# SMP — единый Paper-плагин

В одном JAR объединены:
- EconomySMP: cash, bank, переводы, Vault, награды, магазины и SQLite ledger;
- AcAuction: аукцион, хранилище лотов, bounty и SMP spawn;
- Clans: кланы, территория, войны, чат, хранилище и Telegram.

## Установка на тестовый сервер
1. Останови сервер.
2. Убери старые JAR EconomySMP, Clans и AcAuction из папки plugins. Их папки данных не удаляй.
3. Положи только SMP-1.0.0.jar в plugins.
4. Оставь Vault и PlaceholderAPI, если используешь их. EssentialsX можно оставить для homes/warps/kits.
5. В plugins/Essentials/config.yml добавь в существующий disabled-commands список: balance, bal, pay, baltop, balancetop, money, sell, eco, economy.
6. Запусти сервер. SMP перенесёт economy.db/config.yml/shops.yml в plugins/SMP, продолжит использовать plugins/Clans/clans.db и plugins/AcAuction/auction.db, а старые AcAuction MONEY-балансы импортирует в общий кошелёк однократно.

## Команды
Экономика: /balance, /bank, /pay, /paytoggle, /baltop, /money, /esmp, /shop, /npcshop.
Аукцион: /ac, /auction, /ah, /bounty, /smpspawnset.
Кланы: /clan, /clans, /clanadmin.

Не запускай старые JAR одновременно с SMP: это вызовет повторную регистрацию команд и событий.
Это тестовая сборка; перед постоянным использованием проверь запуск Paper, Vault provider, баланс, покупку/продажу лота, bounty и операции кланового банка.
