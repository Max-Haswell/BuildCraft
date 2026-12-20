# BuildCraft-FakePlayers

**Готовые jar'ы:** [последний релиз](https://github.com/Max-Haswell/BuildCraft/releases/latest)
(`-client` / `-server` для BuildCraft и buildcraft-compat).

Имя файла состоит из двух версий: `BuildCraft-v7.2.2-GTNH-v3-client.jar` — `v7.2.2` это
релиз GTNH, на котором собрано, `v3` это номер наших правок (тег релиза).

Патч-форк **BuildCraft 7.2.2** (Minecraft 1.7.10) для гибридных Bukkit+Forge серверов
(Cauldron / Thermos / Magma): машины BuildCraft начинают действовать от лица
игрока-владельца и стреляют настоящими Bukkit-событиями, поэтому региональная защита
(WorldGuard, GriefPrevention) на них распространяется.

Дополнительно патч несёт набор анти-дюп, анти-краш и анти-эксплойт исправлений и
несколько настроек производительности.

## Две версии каждого мода

Один и тот же код собирается в **две версии** — клиентскую и серверную:

| Jar | Куда | EventHelper | Bukkit-события / защита регионов |
|---|---|---|---|
| `BuildCraft-v<GTNH>-GTNH-v<N>-server.jar` | гибридный сервер | **обязателен** | да |
| `BuildCraft-v<GTNH>-GTNH-v<N>-client.jar` | клиент, одиночная игра | **не нужен** | нет (все остальные фиксы работают) |
| `BuildCraft.Compat-v<compat>-GTNH-v<N>-server.jar` | гибридный сервер | через BuildCraft | да |
| `BuildCraft.Compat-v<compat>-GTNH-v<N>-client.jar` | клиент | не нужен | нет |

Разница между версиями:

* **server** — проверки идут через EventHelper
  (`BlockBreakEvent`, `EntityDamageByEntityEvent`, `PlayerInteractEvent`).
  Без EventHelper мод намеренно падает в самом начале инициализации с понятным сообщением,
  а не с `NoClassDefFoundError` в середине загрузки.
* **client** — проверки выключены (машины ведут себя как в обычном BuildCraft), EventHelper
  не нужен и не должен быть установлен. Если клиентская сборка окажется на выделенном
  сервере, в лог пишется громкая ошибка: защиты регионов не будет.

Оба варианта — **полная замена** соответствующего стокового jar: ассеты, `mcmod.info` и
все остальные классы внутри, ставить поверх ничего не нужно (старый файл удалить).

`buildcraft-compat` собирается так же, в двух вариантах. Сам патч NEI от стороны не
зависит и в обоих jar одинаковый — варианты названы так, чтобы их было удобно ставить
парой к соответствующей версии BuildCraft. Защита регионов и все остальные правки живут
в jar BuildCraft: держите клиентский jar BuildCraft с клиентским compat, серверный с
серверным.

## Установка

1. Удалить из `mods/` стоковые `buildcraft-7.2.2.jar` / `buildcraft-compat-7.2.0.jar`.
   База 7.2.2 требует установленный мод **CoFH Core** (`cofh.api`): в 7.1.x эти классы
   лежали внутри BuildCraft, в 7.2.x их даёт отдельный мод. Без него мод останавливается
   с понятным сообщением.
2. Сервер (гибрид Cauldron/Thermos/Magma):
   * `mods/EventHelper-v1.13.12.jar` — обязателен (последний релиз форка
     `Max-Haswell/EventHelper`);
   * `mods/BuildCraft-v7.2.2-GTNH-v<номер>-server.jar`;
   * при необходимости `mods/BuildCraft.Compat-v7.2.0-GTNH-v<номер>-server.jar`.
3. Клиент:
   * `mods/BuildCraft-v7.2.2-GTNH-v<номер>-client.jar`;
   * при необходимости `mods/BuildCraft.Compat-v7.2.0-GTNH-v<номер>-client.jar`;
   * EventHelper клиенту не нужен.
4. В плагине защиты добавить «модового игрока» BuildCraft в доверенные, если на сервере
   остались машины без владельца (см. `denyUnattributedAction` ниже).

## Конфиг

`config/Events/BuildCraft.cfg` (старые ключи из секции `general` переносятся автоматически).

| Ключ | По умолчанию | Значение |
|---|---|---|
| `blacklists.autoCraft` | `minecraft:bedrock`, `modid:block_name@meta` | чёрный список результатов автоверстака (`ns:name` или `ns:name@meta`) |
| `blacklists.builderNbtTag` | пусто | NBT-теги, которые строитель вырезает у тайлов (путь через `/`) |
| `other.builder.nbtDebug` | `false` | логировать NBT тайлов строителя |
| `other.builder.nbtDisable` | `false` | не переносить NBT тайлов вообще |
| `other.builder.removeItems` | `false` | вычищать предметы из NBT тайлов и энтити |
| `other.laser.maxRecievedEnergyPerTick` | `0` (без лимита) | лимит приёма энергии сборочным столом |
| `other.laser.maxEnergyPerTick` | `40` | лимит передачи энергии лазером |
| `other.networkFix` | `true` | игнорировать серверные пакеты, присланные клиентом |
| `other.maxPacketNbtSize` | `262144` | максимальный размер NBT из пакета, байт (защита от OOM) |
| `other.cauldronBanner` | `false` | показывать баннер BuildCraft про «Cauldron detected»; по умолчанию в лог идёт одна строка с названием ядра |
| `other.protection.denyUnattributedAction` | `true` | запрещать машинам без известного владельца менять мир |
| `performance.pumpFullQueueCheck` | `false` | быстрый режим помпы |
| `performance.protectionCacheTicks` | `20` | сколько тиков кешировать проверку региона для одного блока |

## Изменённые рецепты

* **Карьер (`<BuildCraft|Builders:machineBlock>`, блок карьера) больше нельзя скрафтить.**
  Рецепт (`gearIron + redstone + gearGold + gearDiamond + diamond_pickaxe`) удалён из
  `BuildCraftBuilders.loadRecipes()`. Сам блок работает как раньше — выдавайте его через
  `/give`, кит-плагин или квест. Затронуты обе версии (client и server).
  Вернуть рецепт — раскомментировать одну строку в `BuildCraftBuilders.loadRecipes()`
  (помечена `TODO gamerforEA`).

## Что исправлено в этой версии

* Клиентская сборка больше не требует EventHelper (общий код не ссылается на него вообще,
  см. `src/main/java/com/gamerforea/buildcraft/Protection.java`).
* Серверная сборка объявляет зависимость от EventHelper и падает с понятным сообщением,
  если его нет (или если её поставили на клиент).
* Машины без известного владельца больше не действуют молча от имени «модового» игрока
  BuildCraft — по умолчанию действие запрещается (`denyUnattributedAction`).
* Роботы используют владельца и для самого действия, а не только для проверки;
  «использовать предмет» проверяется через `PlayerInteractEvent` (`cantInteract`).
* Автоверстак крафтит от имени владельца.
* `ModUtils.removeItems` действительно удаляет предметы из NBT, а не пишет `id=0/Count=0`.
* Ограничение размера NBT в пакетах (защита от OOM на кравченых пакетах).
* Кеш проверок региона в помпе (меньше вызовов Bukkit-событий в горячем цикле).
* Конфиг больше не зависит от EventHelper (обычный Forge `Configuration`), с миграцией
  старых ключей.
* Рабочая сборка: Gradle 8 + RetroFuturaGradle вместо мёртвого ForgeGradle `1.2-SNAPSHOT`,
  четыре jar-артефакта и статические проверки патча.

## Сборка

```bash
./gradlew assembleAll     # build/dist/*.jar
python3 tools/check_patches.py   # быстрые статические проверки (без JDK)
```

Требуется JDK 17 для Gradle (JDK 8 для компиляции подтягивается toolchain'ом).
Первый запуск скачивает Minecraft 1.7.10 / Forge 10.13.4.1614 через RetroFuturaGradle.

## Зависимости и их обновление

Перед каждой сборкой (и локальной, и в CI) выполняется `tools/fetch_dependencies.py`:
он спрашивает репозитории о последних версиях, скачивает нужные jar'ы в `lib/`
и пишет `lib/versions.lock` — по нему в текст релиза попадает таблица версий.

```bash
python3 tools/fetch_dependencies.py           # обновить lib/
python3 tools/fetch_dependencies.py --check    # только показать, что доступно
python3 tools/fetch_dependencies.py --only eventhelper
```

| Компонент | Откуда | Версия | Политика |
|---|---|---|---|
| EventHelper | GitHub Releases `Max-Haswell/EventHelper` | 1.13.12 | всегда последний релиз форка |
| BuildCraft | GTNH nexus | 7.2.2 | всегда последняя |
| buildcraft-compat | GTNH nexus | 7.2.0 | всегда последняя |
| NotEnoughItems | GTNH nexus | 2.9.35-GTNH | всегда последняя |
| CodeChickenCore | GTNH nexus | 1.5.3 | всегда последняя |

`CodeChickenLib` больше не используется: в GTNH-линии он лежит внутри
`CodeChickenCore`, отдельный jar не нужен.

`lib/CoFHAPI-1.7.10.jar` скрипт не скачивает — это только интерфейсы `cofh.api`,
которые нужны компилятору. В BuildCraft 7.1.x они лежали внутри dev-jar, в 7.2.x их там
нет (мод `CoFH Core` подключается отдельно), поэтому копия лежит в репозитории.

Всё остальное в `lib/` не хранится в git: jar'ы скачиваются при сборке, поэтому свежий
клон собирается только с доступом к `nexus.gtnewhorizons.com` и GitHub.

**Почему база — не просто библиотека.** 45 классов в `src/main/java` — это копии
классов BuildCraft с нашими правками (165 маркеров `TODO gamerforEA`, проверяются
`tools/check_patches.py`). Скачать новый jar мало: при подъёме версии эти классы нужно
перенести на новый исходник, иначе получится смесь двух версий. Для этого есть
`tools/port_patch.py` (переносит наши правки на новый апстрим, сравнивая код без учёта
форматирования — GTNH переформатировал весь код) и workflow `Probe upstream`, который
берёт самую новую версию и собирает патч поверх неё, показывая остаток работы:

```bash
gh workflow run probe-upstream.yml -f 'line=^7\.'
```

Порядок обновления базы: `Probe upstream` → `tools/port_patch.py` до нуля ошибок
компиляции → прогон сборки → релиз.

Если репозиторий недоступен, скрипт падает — сборка не выпускается с неполным набором
зависимостей. Артефакты без пометки `required` (NEI, CodeChickenCore) в этом случае
пропускаются с предупреждением.

## CI и релизы

* `.github/workflows/build.yml` — проверки + сборка на каждый push/PR, артефакты в Actions.
  После сборки отдельный шаг распаковывает jar'ы и проверяет, что клиентские не содержат
  `EventHelperProtection`/ссылок на EventHelper, серверный содержит, а ассеты и
  `mcmod.info` стокового jar на месте.
* Готовые сборки из ветки доступны артефактом `fakeplayers-jars` в каждом прогоне
  Actions (nightly pre-release отключён).
* `.github/workflows/release.yml` — обычный релиз: пуш тега `v<номер>` либо ручной запуск
  (`gh workflow run release.yml -f version=7.2.2-1`); собирает те же jar'ы и публикует их.
  У релиза два независимых номера:
  * **номер релиза** — сквозной счётчик форка: тег `v1`, `v2`, `v3`, … и название
    `BuildCraft - v<номер>`; следующий номер пайплайн считает сам (максимальный
    существующий `v<число>` + 1), поэтому руками его задавать не нужно;
  * **версия мода** (`7.2.2-1`) — она в имени jar'ов, в секции `CHANGELOG.md` и в тексте
    релиза (`Релиз: v3 · Версия: 7.2.2-1 · BuildCraft 7.2.2`).
* Текст релиза не пишется руками: `tools/render_release_notes.py` собирает его из
  `CHANGELOG.md` (секция нужной версии + таблица изменений со ссылками на коммиты),
  таблицы файлов, таблицы версий зависимостей, инструкции по установке и списка проверок
  после запуска. `tools/check_patches.py` падает, если для текущего `modVersion` нет секции
  в `CHANGELOG.md`.

```bash
python3 tools/render_release_notes.py --version 7.1.23-2   # посмотреть будущий текст релиза
```

## Частые сообщения в логе

| Сообщение | Кто пишет | Что делать |
|---|---|---|
| `Trait already registered for cofh/api/energy/IEnergyHandler` (и такие же для `net.minecraft.inventory.ISidedInventory`, `net.minecraftforge.fluids.IFluidHandler`, `buildcraft.api.power.IPowerReceptor`) | **ForgeMultipart** (`TraitRegistry`), не BuildCraft | ничего: это повторная регистрация одного и того же trait, вторая попытка игнорируется. Возникает, когда RF/жидкости для микроблоков регистрируют несколько модов сразу (CoFH, Extra Utilities, Mekanism, …) либо когда ForgeMultipart на гибридном ядре поднимается дважды |
| `Cauldron has been detected! …` | BuildCraft (стоковый баннер) | в этой сборке баннер заменён одной строкой с названием ядра; вернуть — `other.cauldronBanner = true` |
| `BuildCraft machine without a known owner tried to modify the world at [x, y, z]` | этот патч (`Protection`) | у машины нет владельца: поставьте её заново игроком либо включите `other.protection.denyUnattributedAction = false`, если такие машины должны работать от имени `[BuildCraft]` |
| `BuildCraft server build (FakePlayers) requires the EventHelper mod` | этот патч (`Bootstrap`) | на сервер не поставлен EventHelper, либо вместо `-server` забыт `-client` jar |

## Известные ограничения

* `networkFix` не покрывает пакеты, которые BuildCraft применяет ещё на этапе чтения
  (`readData`), — это ограничение архитектуры BuildCraft 7.1.x.
* Установка блоков строителем проверяется как «право строить» (`BlockBreakEvent`), а
  отдельный `BlockPlaceEvent` не вызывается: плагины-логгеры, реагирующие только на
  `BlockPlaceEvent`, установку машинами не увидят.
* Защита работает только для плагинов, перечисленных в конфиге EventHelper
  (`plugins`, по умолчанию WorldGuard и GriefPreventionPlus).
* Патч — форк 48 классов BuildCraft; при обновлении BuildCraft правки нужно переносить
  вручную (все точки помечены `TODO gamerforEA`).

## Лицензия

BuildCraft распространяется по MMPL 1.0 (см. заголовки файлов и `LICENSE.DEJAVU`
в стоковом jar). API-классы — MIT.
