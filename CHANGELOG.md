# История изменений

Формат: у каждой версии — абзац описания и таблица изменений с коммитами.
Таблицу из этого файла подставляет в текст релиза `tools/render_release_notes.py`,
поэтому хеши коммитов здесь принято писать в обратных кавычках (`` `abc1234` ``).

## 7.2.2-4 — 2026-12-20

Убран спам `domain buildcraft is missing 2 textures` в логе клиента: иконки гейтовых триггеров
продублированы в старый домен `buildcraft`, который запрашивают аддоны из сборки.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | В 7.2.x иконки триггеров лежат в домене `buildcraftcore` (`buildcraftcore:triggers/trigger_machine_*`), а часть аддонов до сих пор просит старый путь `buildcraft:triggers/…` — клиент писал `domain buildcraft is missing 2 textures` и показывал пустые иконки | `PENDING` |
| 2 | В jar BuildCraft при сборке копируются те же два PNG в `assets/buildcraft/textures/items/triggers/` (сборка берёт их из стокового jar'а, дубликатов кода нет), CI проверяет наличие обеих копий и оригиналов | `PENDING` |

## 7.2.2-3 — 2026-12-20

Исправлен запуск: клиент и сервер падали в preInit с `NoSuchMethodError: ItemWrench.setFull3D`.
Причина — в собранных jar'ах наши классы оставались в MCP-именах, а игра работает с SRG-именами.
Добавлена обязательная реобфускация всех четырёх jar'ов и проверка в CI.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | Все четыре релизных jar'а теперь проходят реобфускацию MCP → SRG (`ReobfuscatedJar` из RFG); собранные классы сначала кладутся в `build/merged`, готовые jar'ы — в `build/dist` | `60a186d` |
| 2 | Причина падения `ItemWrench.<init> → Item.setFull3D()`: без реобфускации каждое обращение к Minecraft из пропатченного класса даёт `NoSuchMethodError` в preInit — и на клиенте, и на сервере | `60a186d` |
| 3 | CI проверяет, что в jar'ах нет MCP-имён и есть SRG-имена (`setFull3D` отсутствует, `func_*` присутствует), а `check_patches.py` падает, если из `build.gradle` пропала реобфускация | `e86a2a4` |

## 7.2.2-2 — 2026-12-20

Аудит всего кода патча: проверено соответствие 46 переопределённых классов API 7.2.2,
закрыты места, где действие выполнялось от имени модового игрока `[BuildCraft]` в обход
защиты регионов, восстановлен прозрачный проход рендера труб, сетевой разбор перестал
падать на битых пакетах.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | В `Protection.FakeOwner` добавлен `hasOwner()`, в `ModUtils` — `ownerPlayer()`: если владелец неизвестен, `get()` больше не подставляет `[BuildCraft]`, которого protection-плагины считают доверенным | `9eb8f6a` |
| 2 | `SchematicMask`, `BuildingItem`, `TileAutoWorkbench`, `AIRobotBreak`, `AIRobotUseToolOnBlock`, `AIRobotStripesHandler` действуют от владельца, а без владельца действие отклоняется (клиентская сборка сохраняет прежнее поведение) | `9eb8f6a` |
| 3 | `BptBuilderBase`, `BptBuilderBlueprint`, `BlockMiner` проверяют регион с `null` вместо модового фейка — теперь это действительно fail-closed, как и заявлено в `other.protection.denyUnattributedAction` | `9eb8f6a` |
| 4 | `AIRobotStripesHandler`: использование предмета роботом (установка блоков, вёдра) проходит через `cantBreak`/`cantInteract`, раньше проверки не было вообще | `9eb8f6a` |
| 5 | `BlockGenericPipe`: в конструкторе вызывается `setAlphaPass(true)` — в 7.2.2 прозрачный проход задаётся этим флагом, а не удалённым `canRenderInPass`; без правки не рисовались стеклянные трубы и их overlay | `9eb8f6a` |
| 6 | `NetworkUtils.readNBT`: проверка `readableBytes()` до `readBytes`, перехват `RuntimeException`, отказ для слишком коротких пакетов; `printStackTrace` заменён на сообщение в лог | `9eb8f6a` |
| 7 | `EventConfig`/`ItemBlockList`: из чёрного списка автокрафта убрана заглушка `modid:block_name@meta`, предупреждения о ненайденных записях больше не дублируются и не появляются на каждом старте | `9eb8f6a` |
| 8 | `EventHelperProtection`: координаты в сообщении об отказе считаются через `floor`, отрицательные значения больше не сдвигаются на блок | `9eb8f6a` |
| 9 | `Bootstrap`: сообщения ссылаются на актуальные имена jar'ов и на форк `Max-Haswell/EventHelper` | `9eb8f6a` |

## 7.2.2-1 — 2026-12-20

База обновлена до последних релизов GTNH: BuildCraft 7.2.2 и buildcraft-compat 7.2.0,
плюс автоматическая проверка версий зависимостей перед каждой сборкой.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | Патч собран на BuildCraft 7.2.2 и buildcraft-compat 7.2.0 (было 7.1.23 / 7.1.7) | `b07a195` |
| 2 | `cofh.api` больше не входит в jar 7.2.x (в 7.1.x лежал внутри BuildCraft): интерфейсы RF вынесены в отдельный `lib/CoFHAPI-1.7.10.jar` для компиляции, а на сервере теперь нужен мод **CoFH Core**. Если его нет, мод останавливается с понятным сообщением, а не с `NoClassDefFoundError` | `c353090` |
| 3 | Адаптация под API 7.2.x: `BlockHatched` переведён на `getIconForPass()`, у `BlockGenericPipe` убран `canRenderInPass()` (поле `PipeRendererWorld.renderPass` удалено), `BlockUtils` больше не использует `ThreadSafeUtils.getChunk()` | `b07a195` |
| 4 | В `BuildCraftCore` объявлены флаги `GTNH`, `alphaPassBugPresent`, `maxPaintedBlocks`, `experimentalContent`: их читают стоковые классы 7.2.x, без них был бы `NoSuchFieldError` | `ad26a8e` |
| 5 | `NEIIntegrationBC` переписан по раскладке buildcraft-compat 7.2.0 с нашим guard'ом на пустой список входов | `c353090` |
| 6 | EventHelper обновлён до 1.13.12, NotEnoughItems до 2.9.35-GTNH, CodeChickenCore до 1.5.3; `CodeChickenLib` убран (он входит в CodeChickenCore) | `ebaaa48` |
| 7 | Перед каждой сборкой `tools/fetch_dependencies.py` проверяет и скачивает последние версии, пишет `lib/versions.lock`; таблица версий попадает в текст релиза и в summary прогона | `ebaaa48` |
| 8 | Для переноса патча на новую базу добавлены `tools/port_patch.py` и диагностический workflow `Probe upstream` (компилирует патч поверх самой новой версии и показывает, что осталось поправить) | `8f5f26a` |
| 9 | Нумерация релизов стала сквозной: тег `v<номер>` и название `BuildCraft - v<номер>` (v1, v2, v3, …), номер считает сам пайплайн; версия мода осталась в имени jar'ов и в тексте релиза | `c2f8426` |
| 10 | Имена файлов: `BuildCraft-v7.2.2-GTNH-v3-client.jar` и `BuildCraft.Compat-v7.2.0-GTNH-v3-server.jar` — первая версия это релиз GTNH, вторая (`v3`) номер наших правок | `b1180ac` |
| 11 | Текст релиза приведён к общему виду форка (описание, таблица изменений с коммитами, нумерованная установка); `SHA256SUMS` больше не публикуется | `b1180ac` |

## 7.1.23-3 — 2026-12-20

Обновление зависимостей и автоматическая проверка их версий перед каждой сборкой.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | EventHelper обновлён до последнего релиза форка `Max-Haswell/EventHelper` — 1.13.12 (API совместим, `EventHelperProtection` не менялся) | `ebaaa48` |
| 2 | NotEnoughItems и CodeChickenCore обновлены до последних версий GTNH — 2.9.35-GTNH и 1.5.3 | `ebaaa48` |
| 3 | `CodeChickenLib` убран из `lib/` и из classpath: в GTNH он входит в состав CodeChickenCore | `ebaaa48` |
| 4 | Новый шаг `tools/fetch_dependencies.py`: перед компиляцией проверяет последние версии, скачивает их в `lib/` и пишет `lib/versions.lock`; версии попадают в текст релиза и в summary прогона | `ebaaa48` |
| 5 | Имена jar'ов в `lib/` приведены к виду `BuildCraft-<версия>[-dev|-sources].jar`, `build.gradle` больше не содержит версий — только маски | `ebaaa48` |
| 6 | BuildCraft и buildcraft-compat остаются на 7.1.23 и 7.1.7: это база для слияния 48 патченных классов, автоподъём до 7.1.66 / 7.2.2 требует порта; в логе сборки и в тексте релиза видно, что в upstream есть новее | `47caa27` |

## 7.1.23-2 — 2026-12-20

Первый публичный релиз после аудита: патч разделён на клиентскую и серверную сборки
(клиентской EventHelper больше не нужен), закрыты найденные дыры в защите и в сетевом
обмене, сборка переведена на Gradle 8 и автоматизирована в GitHub Actions.

| # | Описание изменения | Коммит |
|:--:|---|---|
| 1 | Четыре артефакта вместо одного: BuildCraft и buildcraft-compat, каждый в вариантах `-client` и `-server` | `8ef661e` |
| 2 | Общий код больше не ссылается на EventHelper: все проверки идут через фасад `Protection`, реализация подставляется в `src/client` / `src/server` | `8ef661e` |
| 3 | Серверная сборка падает с понятным сообщением, если EventHelper не установлен или если её поставили на клиент | `8ef661e` |
| 4 | Машины без известного владельца больше не действуют от имени модового игрока `[BuildCraft]` — по умолчанию запрет (fail-closed, `other.protection.denyUnattributedAction`) | `8ef661e` |
| 5 | Роботы выполняют действие от лица владельца, «использовать предмет» проверяется через `PlayerInteractEvent` (`Protection.cantInteract`) | `8ef661e` |
| 6 | Автоверстак крафтит от имени владельца; `ModUtils.removeItems` действительно удаляет предметы из NBT | `8ef661e` |
| 7 | Ограничение размера NBT, приходящего от клиента, — защита от OOM на кравченых пакетах (`other.maxPacketNbtSize`) | `8ef661e` |
| 8 | Кеш проверок региона в помпе, чтобы не дёргать Bukkit-события в горячем цикле (`performance.protectionCacheTicks`) | `8ef661e` |
| 9 | Мёртвый ForgeGradle `1.2-SNAPSHOT` заменён на Gradle 8.8 + RetroFuturaGradle 1.4.9, добавлен wrapper | `a9486d1`, `dcee06f`, `be4d013` |
| 10 | Конфиг стал обычным Forge `Configuration` (без зависимости от EventHelper) с автоматической миграцией старых ключей | `57e4e0e`, `81525b7` |
| 11 | Защита и наш конфиг инициализируются в самом начале `preInit`, а не в конце | `2a6f493` |
| 12 | CI распаковывает jar'ы и проверяет сборки: в клиентских нет EventHelper, в серверной есть, ассеты и `mcmod.info` на месте | `aeefe27`, `9e6ad03` |
| 13 | Удалён рецепт карьера (`BuildCraft\|Builders:machineBlock`), блок при этом работает | `48b290f` |
| 14 | Убраны автоматические nightly pre-release — версии публикуются только релизом | `855523c` |
| 15 | Вместо 18-строчного предупреждения BuildCraft про Cauldron — одна строка с названием реального ядра (Cauldron, Thermos, Magma, HaswellCore, …); старое поведение включается `other.cauldronBanner = true` | `1054266` |
| 16 | EventHelper обновлён до последнего релиза форка `Max-Haswell/EventHelper` (1.13.12); API совместим, `EventHelperProtection` не менялся | `ebaaa48` |
| 17 | NotEnoughItems и CodeChickenCore берутся из репозитория GTNH и обновляются до последних версий (2.9.35-GTNH и 1.5.3) | `ebaaa48` |
| 18 | `CodeChickenLib` убран из `lib/` и из classpath — в GTNH он входит в состав CodeChickenCore | `ebaaa48` |
| 19 | Перед каждой сборкой `tools/fetch_dependencies.py` проверяет обновления зависимостей, скачивает их и пишет `lib/versions.lock`; таблица версий попадает в текст релиза. BuildCraft и buildcraft-compat остаются закреплёнными: это база для слияния 48 патченных классов | `ebaaa48` |
