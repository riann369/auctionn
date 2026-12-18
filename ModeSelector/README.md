# ModeSelector 2.1.0

Плагин выбора режима для Paper 1.21.11 / Java 21.

## Сборка

Из корня репозитория:

```bash
cd ModeSelector
mvn clean package
```

Готовый файл: `ModeSelector/target/ModeSelector-2.1.0.jar`.

## Установка

Скопируйте JAR в `plugins/`, запустите сервер и настройте `plugins/ModeSelector/menus.yml`.

## Текстурированные головы

В `menus.yml` у нужного предмета укажите `material: PLAYER_HEAD` и поле `texture` — это **полное Base64 значение свойства textures** (Value), а не URL картинки.

```yaml
items:
  13:
    material: PLAYER_HEAD
    texture: 'eyJ0ZXh0dXJlcyI6ey...'
    name: '&aМой режим'
    lore:
      - '&7Нажми для подключения'
    action: 'server:survival'
```

## Действия

- `server:survival` — выполнить команду `/server survival` от имени игрока (для прокси).
- `command:spawn` — выполнить команду игроком.
- `console:say {player} выбрал режим` — выполнить от консоли.
- `message:Привет, {player}!` — отправить сообщение.
- `close` — закрыть меню.

Команды: `/ms help`, `/ms reload`, `/ms open <menu>`, `/ms give [player]`.

Существующие папки `EconomySMP` и JAR аукциона в корне репозитория не затрагиваются.
