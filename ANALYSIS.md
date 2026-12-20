# Анализ мода BuildCraft-FakePlayers

> **Статус:** проблемы, перечисленные в разделе 5, исправлены в версии `7.1.23-2`
> (клиентская/серверная сборки, отказ от EventHelper в общем коде, fail-closed для машин
> без владельца, переработанный конфиг, сборка на Gradle 8 + RFG, CI и автоматические
> релизы). Что именно изменилось — см. `README.md` и список задач в `build.gradle`.
> Этот документ оставлен как исходный аудит.

> Репозиторий: `Max-Haswell/BuildCraft`, ветка `arena/30280bb6-buildcraft`, базовый коммит `5cbe72b` («Small fixes and new config options», gamerforEA, 10.03.2019).
> Анализ сделан по исходникам, `build.gradle` и бинарным зависимостям в `lib/` (в т.ч. сравнением с `lib/buildcraft-7.1.23-dev-sources.jar` и `buildcraft-compat-7.1.7-dev-sources.jar`).

---

## 1. Что это на самом деле

Это **не отдельный мод-аддон и не «мод про фейк-игроков» в бытовом смысле**, а **патч-форк (overlay) самого BuildCraft 7.1.23** для гибридных серверов Bukkit+Forge (Cauldron / Thermos / Magma) эпохи 1.7.10.

Идея: BuildCraft-машины (карьер, строитель, помпа, буровая, лазер, роботы, трубы, верстак) выполняют действия в мире «от себя», и плагины защиты (WorldGuard, GriefPrevention) их не видят. Патч заставляет каждую машину действовать **от лица игрока-владельца** (через fake-player'ов библиотеки [EventHelper](https://github.com/gamerforEA/EventHelper)) и стрелять настоящими Bukkit-событиями (`BlockBreakEvent`, `EntityDamageByEntityEvent`, …), чтобы региональная защита работала.

Дополнительно патч несёт большой блок **анти-дюп / анти-краш / анти-эксплойт** фиксов и несколько настроек производительности.

Фактически это пересобранный BuildCraft: 48 классов имеют те же имена и пакеты, что и в оригинале, и должны **подменять** классы стокового BuildCraft в jar.

---

## 2. Технические характеристики

| Параметр | Значение |
|---|---|
| Платформа | Minecraft 1.7.10, Forge 10.13.4.1614 |
| Целевой сервер | гибрид Bukkit+Forge (Cauldron-форк), обязательно с плагинами защиты |
| Обязательные зависимости | EventHelper 1.11; BuildCraft 7.1.23; buildcraft-compat 7.1.7; (compile-only) NEI 1.0.5.120, CodeChickenLib/Core |
| Java | 8 (`sourceCompatibility = 1.8`) |
| Сборка | Gradle 2.0 (wrapper), ForgeGradle `1.2-SNAPSHOT` |
| Объём исходников | 48 файлов, 14 552 строки; собственный код патча — 2 файла (159 строк) + ~815 строк внутри маркеров `gamerforea` |
| Маркеров в коде | 150 (`// TODO gamerforEA code start/end/replace/clear`) |
| Покрытие апстрима | 48 из 1031 файла BuildCraft (~4,7 %) |
| Тесты / CI | отсутствуют полностью |
| Бинарники в репозитории | 14 jar-файлов, 8,2 МБ в `lib/` (включая NEI/CCC/CCL и готовый `buildcraft-7.1.23.jar`) |

Распределение патченных файлов:

| Пакет | Файлов | Строк |
|---|---:|---:|
| `buildcraft.core` | 15 | 4 140 |
| `buildcraft.transport` | 5 | 3 166 |
| `buildcraft.factory` | 5 | 1 680 |
| `buildcraft.builders` | 3 | 1 518 |
| `buildcraft` (корень) | 2 | 1 234 |
| `buildcraft.robotics` | 8 | 1 095 |
| `buildcraft.api` | 5 | 867 |
| `buildcraft.silicon` | 2 | 659 |
| `com.gamerforea` | 2 | 159 |
| `buildcraft.compat` | 1 | 34 |

Модуль `buildcraft.energy` (двигатели, топливо, энергосеть) **не патчился вообще**.

---

## 3. Архитектура решения

### 3.1 Три «кирпича» EventHelper

1. **`ModNexus` / `ModNexusFactory`** — `com/gamerforea/buildcraft/ModUtils.java:13-19`:
   ```java
   @ModNexus(name = "BuildCraft", uuid = "77456a1f-b9f9-3f84-8863-ddef5b8e2209")
   public static final ModNexusFactory NEXUS_FACTORY = NexusUtils.getFactory();
   ```
   Даёт «модового» fake-player'а (`getModFake(world)`) и фабрику контейнеров владельца для тайлов/энтити.

2. **`FakePlayerContainer`** — «кошелёк» владельца, который кладётся в каждый объект:
   - `TileBuildCraft.java:53-55` — `public final FakePlayerContainer fake = …wrapFake(this)` → **все** машины BuildCraft (карьер, строитель, помпа, буровая, верстак, лазер, стол и т.д., т.к. они наследуют `TileBuildCraft`);
   - `TileGenericPipe.java:85-87` — все трубы;
   - `EntityRobotBase.java:32-48` — все роботы (+запись/чтение в NBT).

3. **`EventUtils.cantBreak / cantDamage`** — обёртки над Bukkit-событиями. Создаётся `BlockBreakEvent` и прогоняется через зарегистрированные слушатели плагинов (EventHelper берёт `HandlerList.getRegisteredListeners(plugin)` для плагинов из своего конфига — по умолчанию WorldGuard, GriefPreventionPlus).

### 3.2 Как машина узнаёт владельца

`TileBuildCraft.java:114-116` — в `onBlockPlacedBy(EntityLivingBase entity, …)`:
```java
this.fake.setProfile(entity);
```
Профиль (name/UUID) сохраняется в NBT тайла (`:173-175`, `:189-191`) и переживает рестарт. При установке машины строителем/роботом владельцем становится fake-player строителя, т.е. **права наследуются по цепочке** «игрок → машина → машина». Для труб аналогично — `BlockGenericPipe.java:635-641`.

Там, где объект-исполнитель неизвестен (строитель раскладывает блоки через `Schematic*`), используется ThreadLocal:
```java
ModUtils.CURRENT_PLAYER            // :20
BuildingItem.build()               // :186-215 — выставляет/снимает в try/finally
BuildingSlotBlock.writeToWorld()   // :66-75  — читает
SchematicMask.placeInWorld()       // :62-75  — читает
BlockUtils.breakBlock(...)         // :151-157 — читает
```
Если `CURRENT_PLAYER == null` — фолбэк на модового fake-player'а (`ModUtils.getModFake`/`CoreProxy.getBuildCraftPlayer`).

### 3.3 Точки контроля (где реально проверяются права)

| Место | Файл:строка | Что проверяется |
|---|---|---|
| Карьер / буровая (ломание блока) | `core/lib/utils/BlockMiner.java:100-120` | `eventutils.cantBreak` вместо ручного `BreakEvent` |
| Строитель, шаблоны, чертежи | `core/blueprints/BptBuilderBase.java:127`, `BptBuilderBlueprint.java:197,427,457`, `BptBuilderTemplate.java:180,218`, `core/builders/BuildingSlotBlock.java:66` | ломание + установка |
| Помпа | `factory/TilePump.java:111-114` | каждый блок жидкости |
| Буровая (труба-заглушка) | `factory/TileMiningWell.java:95-97` | установка |
| Заливка жидкости | `factory/TileFloodGate.java:106-109` | установка |
| Трубы-«полоски» (stripes) | `transport/pipes/PipeItemsStripes.java:90-93` | ломание |
| Роботы | `robotics/ai/*` (`Break`, `Harvest`, `PumpBlock`, `SearchStation`, `Attack`, `StripesHandler`) | ломание/урон |
| Гаечный ключ | `core/ItemWrench.java:54-57, 82-85` | ломание/демонтаж |
| Все машины при установке/сносе | `core/lib/block/TileBuildCraft` | через fake-профиль |

---

## 4. Что именно исправлено (по категориям)

### 4.1 Защита от гриферства машинами
- fake-player'ы с реальным профилем владельца для тайлов, труб, роботов, NBT-персистентность;
- проверки `cantBreak` во всех «разрушающих» и «устанавливающих» путях (таблица выше);
- `cantDamage` для атаки роботов (`AIRobotAttack.java:71-74`);
- защита от «потери прав» после смены хозяина: `include` в NBT + `WeakReference` на реального игрока (внутри EventHelper).

### 4.2 Анти-дюп / анти-эксплойт
| Патч | Файл:строка | Суть |
|---|---|---|
| Fortune-дюп из чертежа руды | `api/blueprints/SchematicBlock.java:73-79` | для `BlockOre` требование всегда `new ItemStack(block)` (1 шт.), без учёта Fortune |
| Предметы внутри NBT сущностей | `api/blueprints/SchematicEntity.java:56-75` | перед созданием энтити чистит `ItemStack`-теги |
| NBT тайлов + чёрный список тегов | `api/blueprints/SchematicTile.java:74-125` | удаление тегов по списку `builderNbtTag` (с путями через `/`), опция полного отключения NBT, отладочный лог |
| Автоверстак | `factory/TileAutoWorkbench.java:382-386, 432-441` | не подставляет ингредиенты с другим NBT; запрещает результат из чёрного списка; не сливает результат с чужим NBT в выходном слоте |
| Кривой ItemStack в пакете | `core/lib/utils/NetworkUtils.java:98-110` | `readStack` возвращает `null`, если `Item.itemById == null` (раньше — NPE/дюп на кравченом пакете) |
| Пакеты клиент→сервер | `core/lib/network/PacketHandler.java:77,86,99`; `transport/network/PacketHandlerTransport.java:56,67` | при `networkFix` сервер игнорирует `TILE_UPDATE`, `ENTITY_UPDATE`, `STATE_UPDATE`, `PIPE_POWER`, `PIPE_TRAVELER` |
| Данные маркера с клиента | `builders/TileConstructionMarker.java:276-279` | на сервере `readData()` не применяется |
| Чертежи вагонеток | `BuildCraftBuilders.java:393-398` | регистрация схематик для minecart'ов закомментирована (иначе — дюп содержимого) |

### 4.3 Анти-краш
- `TileQuarry.java:586-590, 919-923` — если игрок, поставивший карьер, вышел (`playerNetServerHandler == null`), `placedBy` обнуляется вместо NPE (типичный краш на гибридах).
- `core/TileMarker.java:212, 254, 273` — `instanceof TileMarker` перед кастом (чужой тайл на блоке маркера).
- `compat/nei/NEIIntegrationBC.java:21-24` — рецепт с пустым списком входов больше не роняет NEI.
- `core/AchievementManager.java:29-33` — null-guard в `onCrafting`.
- `@SideOnly(Side.CLIENT)` на `registerBlockIcons` в `BlockBuildTool`, `BlockFrame`, `BlockHatched`, `BlockPlainPipe` — клиентские методы не дёргаются на сервере.
- `transport/stripes/PipeExtensionListener.java:37-40, 107-124` — если труба между тиками была заменена/удалена, предмет возвращается в сеть вместо потери и `ClassCastException`.

### 4.4 Производительность
- `factory/TilePump.java:245-248` — `ArrayDeque`/`ArrayList`/`Collection` вместо `LinkedList` и `Deque`, проверка радиуса 64 блока перенесена в начало `queueForPumping`;
- `EventConfig.pumpFullQueueCheck` — вместо полной перестройки очереди проверять уже известные координаты;
- `transport/stripes/PipeExtensionListener.java:37` — `WeakHashMap<World, …>` вместо `HashMap` (не течёт при перезагрузке миров).

### 4.5 Конфиг (`config/Events/BuildCraft.cfg`, русские комментарии)

| Секция | Ключ | По умолчанию | Назначение |
|---|---|---|---|
| `blacklists` | `autoCraft` | список с дефолтами | чёрный список результатов автоверстака |
| `blacklists` | `builderNbtTag` | пусто | NBT-теги, вырезаемые строителем (поддерживается путь `a/b/c`) |
| `other.builder` | `nbtDebug` | `false` | лог NBT тайлов строителя |
| `other.builder` | `nbtDisable` | `false` | вообще не переносить NBT тайлов |
| `other.builder` | `removeItems` | `false` | вычищать предметы из NBT тайлов/энтити |
| `other.laser` | `maxRecievedEnergyPerTick` | `0` (без лимита) | лимит приёма энергии сборочным столом |
| `other.laser` | `maxEnergyPerTick` | `40` | лимит передачи энергии лазером |
| `other` | `networkFix` | `true` | блокировка «серверных» пакетов от клиента |
| `performance` | `pumpFullQueueCheck` | `false` | быстрый режим помпы |

Есть поддержка миграции старых ключей (`oldName`/`oldCategory`).

---

## 5. Найденные проблемы и риски

### 5.1 Функциональные / логические

1. **Двойная идентичность у роботов.** В `AIRobotUseToolOnBlock.java:57-62` проверка идёт от `robot.fake` (владелец), а само действие — от общего `CoreProxy.getBuildCraftPlayer(...)`. То есть плагин проверяет одного «игрока», а лог/эвенты получения предметов увидит другого. Плюс используется `cantBreak` вместо `cantInteract` — семантика «использовать блок» подменена «разрешением строить».
2. **Автоверстак не использует `this.fake`:** `TileAutoWorkbench.getInternalPlayer()` (`:209-212`) по-прежнему возвращает модового fake-player'а. Крафт не атрибутируется владельцу (для мира это почти безвредно, но для статистики/логов — нет).
3. **`ModUtils.removeItems` зануляет, а не удаляет:** `ModUtils.java:38-44` выставляет `id=0, Count=0, Damage=0` и убирает `tag`. В инвентарях/списках остаются «пустые» ItemStack с id=0 — источник логов «Item id 0», а в некоторых модах и NPE. Корректнее вырезать сам элемент из `NBTTagList`/убирать ключ из компаунда.
4. **Чертежи вагонеток отключены целиком** (`BuildCraftBuilders.java:393-398`) вместо санитизации NBT. Это потеря функциональности, которую нельзя вернуть конфигом.
5. **`networkFix` неполон:** комментарии в самом BuildCraft говорят, что часть пакетов (`GUI_RETURN`, `GUI_WIDGET`, `PIPE_ITEMSTACK`) применяет действие **ещё на этапе чтения** пакета (`readData`), т.е. до `switch` в `channelRead0`. Значит фикс закрывает не все векторы подделки пакетов.
6. **Нет `BlockPlaceEvent`.** Строитель и заливка проверяют только `cantBreak` (≈ право строить в регионе). Плагины, которые слушают именно `BlockPlaceEvent` (логирование, анти-дюп-плагины, «сундук-шопы»), установку блоков машинами не увидят. То же и для `PlayerInteractEvent`.
7. **Фолбэк на модового fake-player'а.** Если `CURRENT_PLAYER` не выставлен (новый код, другой путь вызова), проверка идёт от `BuildCraft` с UUID `77456a1f-…` — а такого «игрока» админы обычно заносят в белый список (или он вообще не матчится ни одному региону). Это и «дырка», и «тихая поломка защиты» одновременно: поведение зависит от конфигурации плагина, а не от кода.
8. **Дубль-инициализация конфига:** `EventConfig` имеет и `static { init(); }` (`:81-84`), и явный вызов `EventConfig.init()` из `BuildCraftCore.preInit` (`BuildCraftCore.java:321`). Чтение конфига до готовности FML-конфига (статический инициализатор может сработать раньше preInit) — риск «конфиг создался не там/не тогда».
9. **Нет объявленной зависимости от EventHelper.** `@Mod`-аннотация BuildCraft не тронута, `mcmod.info` — стоковый. Если EventHelper не загрузится/загрузится позже, получим `NoClassDefFoundError` в глубине preInit вместо внятного сообщения. Плюс сам EventHelper помечен `@SideOnly(Side.SERVER)` — на клиенте/в одиночной игре эта сборка работать не будет вообще (это серверный мод, но README об этом не говорит).

### 5.2 Производительность
10. **Событие на каждый блок.** `TilePump` вызывает `BlockBreakEvent` каждые 16 тиков на каждый блок жидкости; `PipeItemsStripes` — на каждое срабатывание; строитель — на каждый слот. При сотнях машин и включённом WorldGuard это заметная нагрузка (WorldGuard-проверки не бесплатны), а `EventUtils` ещё и строит Bukkit-объекты (`getBlockAt`, конвертация игрока).
11. **`TileGenericPipe.fake`** создаётся для **каждой** трубы: объект-контейнер на миллионы тайлов (сам FakePlayer кэшируется, но контейнеры — нет).
12. **`WeakHashMap` в `PipeExtensionListener`** — ключ `World` живёт всё время работы сервера, так что выигрыш только при перезагрузке мира в том же JVM.

### 5.3 Архитектура и сопровождение
13. **Форк вместо патчей.** 150 маркеров в 48 файлах, наложенных на реформатированный код апстрима. Любое обновление BuildCraft = ручное переприменение всех правок; сравнение с апстримом затруднено (файлы переформатированы целиком: скобки на новой строке, wildcard-импорты, `this.`). Гораздо устойчивее — ASM/миксины или patch-файлы (`git format-patch` поверх вендоренной копии).
14. **Правки в `buildcraft.api`** (`SchematicBlock/SchematicEntity/SchematicMask/SchematicTile/EntityRobotBase`) — меняется публичный API: сторонние моды, читающие эти классы, получают неожиданное поведение (например, `SchematicBlock.storeRequirements` больше не учитывает Fortune).
15. **Нет тестов, нет CI, нет скрипта проверки, что все правки на месте.** Регрессии ловятся только на живом сервере.

### 5.4 Сборка и дистрибуция
16. **Сборка сегодня нерабочая:** `build.gradle` тянет ForgeGradle `1.2-SNAPSHOT` из `http://files.minecraftforge.net/maven` (домёр, http, снапшоты удалены), wrapper — Gradle 2.0 (на современных JDK не запускается). Java 8 + Gradle 2.0 + FG 1.2 — это нужно собирать в старом окружении.
17. **Пустая задача `jar`:** весь блок `from zipTree(...)` закомментирован («Temp fix for gates»), ресурсов (`mcmod.info`, `assets/`) в `src/main/resources` нет. Значит **собранный jar содержит только 48 классов и не загружается standalone** — его нужно вручную распаковать поверх стокового `buildcraft-7.1.23.jar`. При этом `archivesBaseName = "buildcraft"` и `version = 7.1.23` дают имя, идентичное стоковому, — гарантированный источник путаницы.
18. **Бинарники в git:** 14 jar-файлов, 8,2 МБ, включая NEI/CodeChickenCore (закрытые лицензии) и готовый `buildcraft-7.1.23.jar`. Лучше — локальный maven-репозиторий/`libs/` с проверяемыми зависимостями или внешний артефакт-стор.
19. **Версии зависимостей разъезжаются:** `buildcraft-compat 7.1.7` компилируется против `BuildCraft 7.1.23` — API-несоответствия возможны и не проверяются.
20. **Лицензирование:** заголовки MMPL 1.0 в файлах сохранены (хорошо), но текста лицензии в репозитории нет, а README — 4 строки без инструкции по установке, порядку загрузки и настройке плагинов защиты.

---

## 6. Рекомендации (по приоритету)

**Блокеры корректности**
1. Явно объявить зависимость: `dependencies = "required-after:Forge@[…);required-after:EventHelper"` в `@Mod` + строка в `mcmod.info`; использовать `@Mod.EventHandler`-проверку `Loader.isModLoaded("EventHelper")` с внятным сообщением.
2. Убрать «тихий» фолбэк на модового fake-player'а в защитных путях: если владельца нет — блокировать действие (fail-closed) или логировать это, а не подменять личность.
3. Привести роботам и автоверстаку единую идентичность (`robot.fake` / `this.fake`) во всех действиях; в `AIRobotUseToolOnBlock` использовать `cantInteract`.
4. Переписать `ModUtils.removeItems` на реальное удаление элементов (`NBTTagList.removeTag`, `NBTTagCompound.removeTag`) и добавить опцию «удалять контейнеры целиком».

**Сопровождение**
5. Отказаться от форка в пользу миксинов/ASM-трансформера или, как минимум, хранить апстрим в отдельной ветке и накладывать патчи `git format-patch`, а не переформатированный код (сейчас diff с апстримом ≈ 14 тыс. строк шума).
6. Добавить регрессионный чек-лист/скрипт, проверяющий наличие всех 150 маркеров и ключевых вызовов `cantBreak`/`cantDamage`.
7. Ввести конфиг-флаги для спорных фиксов (отключение схематик вагонеток, Fortune-фикс) — сейчас это жёстко зашито.

**Сборка/дистрибуция**
8. Обновить сборку: ForgeGradle 1.2 нельзя достать — либо вендорить зависимости в `libs/`, либо перейти на современный `ForgeGradle 1.2`-форк/`RetroGradle`-подобный шаблон; зафиксировать Gradle 2.x + JDK 8 в README/Docker-образе.
9. Включить `from zipTree('lib/buildcraft-7.1.23.jar')` (или отдельный `mergeJar`-таск) и **переименовать артефакт** в `BuildCraft-FakePlayers-7.1.23`, чтобы итоговый jar был самодостаточным и не притворялся стоковым BuildCraft.
10. Убрать бинарники из git (кроме, возможно, `EventHelper`), добавить `LICENSE`/MMPL-1.0.txt и нормальный README (порядок загрузки, обязательные плагины, whitelisting UUID `77456a1f-…` в WorldGuard, список известных ограничений).

**Производительность**
11. Кэшировать результат проверки региона на тайл/чанк с TTL (или проверять «центр масс» помпы один раз на N тиков, а не каждый блок), вынести проверку за пределы горячего цикла `TilePump`.
12. Не хранить `FakePlayerContainer` там, где он не нужен (или сделать ленивым), чтобы не плодить объекты на каждую трубу.

---

## 7. Итоговая оценка

| Критерий | Оценка | Комментарий |
|---|---|---|
| Идея и решаемая проблема | ★★★★★ | Единственный в своём роде способ подружить BuildCraft с WorldGuard/GriefPrevention на 1.7.10 |
| Полнота покрытия защиты | ★★★★☆ | Покрыты все «разрушающие» машины, роботы, трубы, строитель; нет `BlockPlaceEvent` и `PlayerInteractEvent` |
| Анти-дюп/анти-краш | ★★★★☆ | Много точных фиксов, но часть — «заглушки» (вагонетки), `removeItems` сомнителен |
| Качество кода | ★★★☆☆ | Аккуратные маркеры и try/finally, но фолбэки на «модового» игрока, смешение идентичностей, мёртвые проверки |
| Сопровождаемость | ★★☆☆☆ | Форк 48 файлов с переформатированием, нет тестов/CI, нет объявленных зависимостей |
| Сборка/дистрибуция | ★★☆☆☆ | Нерабочий `build.gradle` (мёртвые репозитории), пустая задача `jar`, бинарники в git, имя артефакта как у стокового мода |
| Документация | ★☆☆☆☆ | README из 4 строк, конфиг описан только комментариями в коде (на русском) |

**Вывод:** технически грамотный и полезный для своего узкого сценария патч (сервер 1.7.10 + Cauldron + WorldGuard), с хорошим набором анти-эксплойт фиксов, но в состоянии «личный проект»: нет воспроизводимой сборки, нет объявленных зависимостей, нет документации и есть несколько мест, где защита может молча не сработать (фолбэк на модового fake-player'а, отсутствие `BlockPlaceEvent`, неполный `networkFix`). Для использования «как есть» — рабочий вариант; для сопровождения и передачи другим — требует переупаковки (миксины/патчи, самодостаточный jar, README, CI).

---

### Приложение: как воспроизвести анализ

```bash
# 1) распаковать апстрим-исходники из lib и сравнить
unzip -oq lib/buildcraft-7.1.23-dev-sources.jar -d /tmp/bcsrc
diff --strip-trailing-cr -u /tmp/bcsrc/buildcraft/factory/TilePump.java \
     src/main/java/buildcraft/factory/TilePump.java | grep -A3 -B3 gamerforEA

# 2) все точки вмешательства
grep -rn "TODO gamerforEA" src --include=*.java

# 3) кто использует fake-player'ов и EventHelper
grep -rn "fake\.\|getModFake\|EventUtils\.\|CURRENT_PLAYER" src --include=*.java
```

---

## Аудит версии 7.2.2-2 (2026-12-20)

Проверены все 53 файла патча: 49 общих, 2 серверных, 1 клиентский, 1 для buildcraft-compat,
плюс `build.gradle`, workflow'ы и `tools/*.py`. Отдельно сверено соответствие 46
переопределённых классов API стокового BuildCraft 7.2.2 (набор методов и полей, которые
вызывают не наши классы) — потерянных членов нет, поэтому `NoSuchMethodError`/`NoSuchFieldError`
при подмене классов не будет.

Найденное и исправленное (подробности — в `CHANGELOG.md`, раздел `7.2.2-2`):

| # | Находка | Риск | Как решено |
|:--:|---|---|---|
| 1 | `FakePlayerContainer.get()` на сервере никогда не возвращает `null`: при неизвестном владельце он отдаёт модового игрока `[BuildCraft]`, которого protection-плагины считают доверенным | обход защиты регионов | `FakeOwner.hasOwner()` + `ModUtils.ownerPlayer()`; без владельца действие отклоняется |
| 2 | `SchematicMask` подставлял `getModFake()` вместо неизвестного игрока | карьер/архитектор обходили защиту | проверка получает `null` → `denyUnattributed` |
| 3 | `BptBuilderBase`, `BptBuilderBlueprint`, `BlockMiner` тоже передавали модового фейка в проверку | fail-closed не работал | то же |
| 4 | `BuildingItem` назначал модового фейка текущим игроком (`ModUtils.CURRENT_PLAYER`) | все вложенные проверки шли от `[BuildCraft]` | выставляется только реальный владелец |
| 5 | `AIRobotStripesHandler` (использование предмета роботом) не проверял защиту вообще | установка блоков/вёдра в чужих регионах | добавлены `cantBreak` + `cantInteract`, без владельца — отказ |
| 6 | `AIRobotUseToolOnBlock`, `AIRobotBreak`, `TileAutoWorkbench` полагались на модового фейка | действие от `[BuildCraft]` | `ownerPlayer()`; клиентская сборка сохраняет прежнее поведение |
| 7 | `BlockGenericPipe` не включал прозрачный проход: в 7.1.x его включал удалённый в 7.2.2 `canRenderInPass` | не рисовались стеклянные трубы и overlay | `setAlphaPass(true)` в конструкторе |
| 8 | `NetworkUtils.readNBT` вызывал `readBytes` без проверки `readableBytes`, ловил только `IOException`, писал `printStackTrace` | падение обработчика сети на битом пакете | проверки длины и `readableBytes`, перехват `RuntimeException`, логгер |
| 9 | В дефолтном чёрном списке автокрафта была заглушка `modid:block_name@meta`, предупреждения дублировались (список парсится дважды) | шум в логе на каждом старте | заглушка убрана, предупреждение один раз и только для предметов |

Проверено и в порядке: сохранение/чтение владельца в NBT (`TileBuildCraft.writeToNBT`/
`readFromNBT`), кеш проверок помпы (`performance.protectionCacheTicks`), ограничение
`other.maxPacketNbtSize`, `EventConfig` (миграция старых ключей, диапазоны значений),
регистрация рендера труб (`getRenderType()` = `TransportProxy.pipeModel`, поля
`renderState`/`pluggableState` совпадают со стоковыми), `Bootstrap` сервера и клиента
(порядок `EventConfig.init()` → `Protection.install()`, проверки EventHelper и CoFH Core),
имена и содержимое релизных jar'ов (проверяет CI), `tools/render_release_notes.py`.

### Найдено после аудита: jar'ы не проходили реобфускацию (исправлено в 7.2.2-3)

Клиент и сервер падали в preInit с `java.lang.NoSuchMethodError:
buildcraft.core.ItemWrench.setFull3D()Lnet/minecraft/item/Item;`.

Причина: патч собирался обычными `JavaCompile` + `Jar`, поэтому **наши** классы попадали в
релизный jar с именами MCP (`setFull3D`, `worldObj`), тогда как игра 1.7.10 работает с
именами SRG (`func_77630_h`, `field_147967_...`). Стоковые классы из базового jar'а уже
SRG, они и работали; первое же обращение к Minecraft из пропатченного класса давало
`NoSuchMethodError`. Ошибка была во всех релизах v1–v4.

Исправление:

* каждый из четырёх jar'ов проходит `ReobfuscatedJar` (RFG), промежуточные сборки лежат в
  `build/merged`, релизные — в `build/dist`;
* rule-задачи RFG подключаются к `assembleAll` **по имени** (провайдеры rule-задач дают
  `Could not determine the dependencies of task ':assembleAll'`);
* в CI добавлен canary: в `ItemWrench.class` не должно быть `setFull3D` и должен быть `func_`;
* `check_patches.py` падает, если реобфускация исчезла из `build.gradle`.
