# Handoff: Vantuz (Fabric 1.21.11)

Актуально на 2026-12-19. Проект — клиентский Fabric-мод для Minecraft Java 1.21.11,
Java 21, Yarn 1.21.11+build.6, Gradle wrapper в корне рабочей копии.

## 1. Что сейчас в дереве

- Версия мода: `1.1.0` (`gradle.properties`; релиз с мостом от 1.0.98).
- Mod id, namespace, assets namespace: `vantuz`. `rootProject.name = 'vantuz'`,
  `archives_base_name = vantuz`.
- Java-пакет: `com.he.vantuz` (был `com.he.cheatclient`). Главный класс:
  `src/main/java/com/he/vantuz/VantuzClient.java`; entrypoint в `fabric.mod.json` —
  `com.he.vantuz.VantuzClient`; mixin-конфиги — `vantuz.mixins.json` и
  `vantuz.xaero.mixins.json` (package `com.he.vantuz.mixin`).
- Ресурсы: `src/main/resources/assets/vantuz/**` (шрифты с namespace `vantuz:...`),
  `src/main/resources/resourcepacks/pvp/pack.mcmeta` — описание «Vantuz PvP: ...».
- Сборка: `.\gradlew.bat build --console=plain` → `build/libs/vantuz-1.1.0.jar`
  (и `vantuz-1.1.0-sources.jar`) и `build/update-helper/vantuz-update-helper.jar`.
  Helper встраивается в мод-JAR как `vantuz-update-helper.jar`, его `Main-Class` —
  `com.he.vantuz.util.update.UpdateHelper`.
- Обновление: `Kpa6ov/vantuz` — `raw.githubusercontent.com/Kpa6ov/vantuz/main/dist/latest.json`,
  артефакты `vantuz-<version>.jar`. Старый фид `Kpa6ov/cheatclient` остаётся жив
  **всегда** и отдаёт только мост `cheatclient 1.0.99`; Vantuz в нём не публикуется.
  Старый официальный URL манифеста в мигрированном `AutoUpdate.Manifest` —
  **алиас** нового фида: `Updater.canonicalManifest()` (старый URL → `DEFAULT_MANIFEST`)
  применяется в `checkForVersion` (через `check`), `download(String)` и
  `readRelease`, поэтому выпуск, `Release.source`, сравнение при установке и
  `changelog.json` всегда относятся к `Kpa6ov/vantuz`. `isOfficialManifest()` true
  для обоих официальных URL; `validate(official=true)` по-прежнему принимает
  префиксы обоих каналов (raw/dist и releases/download) и
  `release-assets.githubusercontent.com`; посторонние URL отклоняются.
- Конфиг: `config/vantuz.json`, каталог `config/vantuz/` (profiles, hud,
  crosshair-v1.json, media и остальное), `config/vantuz-favorites.txt`,
  `config/vantuz-packets.log`. В корне папки игры: `.vantuz-update`. Индекс
  галереи и его sidecar-файлы лежат в `screenshots/`: `.vantuz-gallery-v1`,
  `.vantuz-gallery-v1.bak`, `.vantuz-gallery-v1.move`, `.vantuz-gallery-v1.lock`
  (`GalleryLibrary` использует `gameDir/screenshots` как корень).
- Внутренние имена: потоки `vantuz-*`, env-переменные `VANTUZ_MEDIA_FILTER/OWNER/TIMEOUT`,
  имена временных каталогов тестов и classpath-проверок — с `vantuz`.

Подробности ренейма — `build/rename-vantuz/REPORT.md`; релиза 1.1.0 и моста —
`build/release-vantuz-1.1.0/REPORT.md`. История решений — `DEVLOG.md` (записи от 19.12).

## 2. Миграция старого состояния

`com.he.vantuz.config.LegacyVantuzMigration` вызывается **первой строкой**
`VantuzClient.onInitializeClient()` — до регистрации ресурс-пака, до
`new ConfigManager()`/`load()`, до `Statistics.init()`, `GalleryCapture.install()`,
`CrosshairStore.get().start()` и до любых обращений к путям обновления.

Переносит (только если старый путь есть, а нового ещё нет):

| Старый путь | Новый путь |
| --- | --- |
| `config/cheatclient.json` | `config/vantuz.json` |
| `config/cheatclient/` (рекурсивно весь каталог) | `config/vantuz/` |
| `config/cheatclient-favorites.txt` | `config/vantuz-favorites.txt` |
| `config/cheatclient-packets.log` | `config/vantuz-packets.log` |
| `<gameDir>/.cheatclient-update` | `<gameDir>/.vantuz-update` |
| `<gameDir>/screenshots/.cheatclient-gallery-v1` | `<gameDir>/screenshots/.vantuz-gallery-v1` |
| `<gameDir>/screenshots/.cheatclient-gallery-v1.bak` | `<gameDir>/screenshots/.vantuz-gallery-v1.bak` |
| `<gameDir>/screenshots/.cheatclient-gallery-v1.move` | `<gameDir>/screenshots/.vantuz-gallery-v1.move` |
| `<gameDir>/screenshots/.cheatclient-gallery-v1.lock` | `<gameDir>/screenshots/.vantuz-gallery-v1.lock` |

Правила: при существующем новом пути старый не трогается (оба остаются, новый не
перезаписывается); старого нет — no-op; ошибка `IOException`/`RuntimeException`
логируется `warn` и не роняет клиент; после переноса старого нет, повторный запуск
ничего не делает. `migrate(Path configDir, Path gameDir)` возвращает число
перенесённых записей и пригоден для временных каталогов без игры.

У только что перенесённых `config/vantuz.json` и `config/vantuz/profiles/*.json`
значение `modules.ClientChat.settings.Room`, равное ровно `cheatclient`, меняется
на `vantuz`; файлы с другим значением, без `ClientChat` или некорректным JSON не
переписываются (последний случай только логируется `warn`). Уже существующие
новые файлы при конфликте не изменяются. `AutoUpdate.Manifest` не переписывается:
старый официальный URL принимает `Updater` (см. §1).

Проверка: `LegacyVantuzMigrationCheck` (JavaExec-задача
`legacyVantuzMigrationCheck`, подключена к `check`) — только временные каталоги
и Gson для чтения JSON; проверяет old-only (все девять записей: 4 в config, updater
в корне игры, 4 файла галереи в `screenshots/`, вложенные файлы и содержимое,
переписывание `Room` в конфиге и профиле, сохранение прочих настроек и
`Manifest`), both-exist (ничего не перезаписано/не слито и новые `Room` не
переписаны), пустой no-op, повторный запуск и то, что файл-двойник галереи в
корне игры и `.bak/.move/.lock` в корне не ищутся и не переносятся.

**Реальные `run/config/cheatclient*` не мигрировались** в рамках этой правки — они
перенесутся при первом запуске клиента на `run/`. Для проверки без влияния на
рабочий `run/` используйте копию каталога игры (см. §5).

## 3. Сборка и проверки

```powershell
# из корня рабочей копии
.\gradlew.bat build --console=plain
```

- Лог релиза 1.1.0: `build/release-vantuz-1.1.0/build.log` (`build --console=plain`);
  итог `BUILD SUCCESSFUL`, `72 actionable tasks: 67 executed, 5 up-to-date`;
  62 JavaExec-проверки `*Check` — все 62 исполнены, ни одной
  `UP-TO-DATE`/`SKIPPED`. Более ранние логи — `build/rename-vantuz/fix-build.log`
  (`--rerun-tasks`, 72 executed) и `build/rename-vantuz/build.log`.
  В исходном `HEAD` было 61 JavaExec-проверка; новая миграционная — 62-я, ни одна
  не удалена. Все 62 печатают `PASS`/успешный итог.
- Jar-проверки: `build/libs/vantuz-1.1.0.jar` — 3 373 816 байт, SHA-256
  `93a17cf8675a155ac104cbf38d999d7e3de4ed2e146e59eb20e1d9ffe434de82`;
  `fabric.mod.json` внутри JAR — id `vantuz`, name `Vantuz`, version `1.1.0`,
  icon `assets/vantuz/icon.png`, entrypoint `com.he.vantuz.VantuzClient`, mixins
  `vantuz.mixins.json` и `vantuz.xaero.mixins.json`; в JAR есть
  `com/he/vantuz/VantuzClient.class`, `com/he/vantuz/gui/VantuzLogo.class`,
  `assets/vantuz/**` (61 запись, включая `textures/gui/vantuz_logo.png` и
  `icon.png`), helper; все 52 + 1 mixin-классов из конфигов найдены в JAR.
- `dist/` подготовлен под фид 1.1.0: `dist/vantuz-1.1.0.jar`, `dist/latest.json`
  (version 1.1.0, url нового фида, sha256 совпадает с JAR), `dist/changelog.json`
  с записью 1.1.0 в начале; старый `dist/cheatclient-1.0.98.jar` удалён.
- Остаточные вхождения старого имени в рабочем дереве намеренные: константы
  миграции и её тест, legacy-фильтры очистки в `install.ps1`/`publish.ps1`,
  исторические разделы `DEVLOG.md`/`UPDATER-RECOVERY.md`/`NOTES-mace-vulcan.md`,
  внешний скилл `cheatclient-ui` в `AGENTS.md`, а также нетронутые `build/`,
  `run/`, `design/`, логи.

## 4. install.ps1 и publish.ps1

- `install.ps1`: копирует `build\libs\vantuz-<version>.jar` в
  `<mods>\vantuz-<version>.jar`, удаляет прежние `vantuz-*.jar` и legacy
  `cheatclient-*.jar`. **Не запускать в этой задаче** — скрипт закрывает Minecraft.
- `publish.ps1`: `rawBase` и URL манифеста — `Kpa6ov/vantuz`; копирует
  `dist\vantuz-<version>.jar`, чистит старые `vantuz-*.jar` и legacy
  `cheatclient-*.jar` в `dist`. Перед commit проверяет, что `src/`,
  `build.gradle`, `settings.gradle` закоммичены; перед push требует, чтобы
  `origin` вёл на `Kpa6ov/vantuz`, и отказывается пушить, если URL содержит
  `Kpa6ov/cheatclient`. Скрипт коммитит только `dist` и `gradle.properties`,
  поэтому первый полный релиз 1.1.0 публикуется по шагам из `PUBLISH.md`
  (явный `git add` исходников/скриптов/доков/`dist`, commit, проверки, push).
  **Не запускать** (делает коммит и push).
- Переход пользователей со старого имени — через мост: старый фид
  `Kpa6ov/cheatclient` всегда отдаёт `cheatclient 1.0.99`, который обновляется до
  Vantuz 1.1.0 из нового фида `Kpa6ov/vantuz`. Если автообновление не сработало —
  вручную скачать `vantuz-1.1.0.jar`, сверить SHA-256, убрать старый JAR из
  `mods`, положить новый. Детали — `UPDATER-RECOVERY.md`.

## 5. GUI-приёмка: что не сделано и как продолжить

В этой задаче **in-game приёмка не выполнялась**: готового изолированного
headless-стенда под актуальные экраны и новый пакет нет (`build/combat-review98/duel-qa`
сделан под старый пакет и более ранний набор экранов; его `VisualProbe` к тому же
намеренно падает при наличии `StatisticsCenterScreen`). Запускать обычный
`runClient` на рабочем `run/` нельзя без нужды: он выполнит миграцию реального
`run/config`, а оконный клиент перехватил бы фокус пользователя.

Мокап и эталон в `design\mockup.html` / `.playwright-mcp\` обновляет параллельный
агент; в этой задаче они не трогались. Для следующего шага:

1. Дождаться обновления мокапа (бренд «Vantuz») и свежего эталонного рендера.
2. Поднять отдельный экземпляр в изолированном каталоге игры: скопировать нужный
   профиль/`run` в `build\rename-vantuz\run-isolated`, положить туда
   `build\libs\vantuz-1.1.0.jar` (и при необходимости Fabric API), запустить
   именно этот экземпляр, не закрывая и не переключая Minecraft пользователя
   (PID 27252). Альтернатива — адаптировать `duel-qa\src\visualprobe` под
   `com.he.vantuz` и текущие экраны и запускать через его `launch.py`
   (off-screen, `HiddenWindow`, без ввода в окно пользователя).
3. На изолированном клиенте проверить: загрузку без ошибок миксинов, перенос
   legacy-состояния при первом запуске (сравнить `config/cheatclient*` и
   `config/vantuz*`, `screenshots/.cheatclient-gallery-v1*` и
   `screenshots/.vantuz-gallery-v1*`, `Room` в мигрированных конфиге/профилях),
   затем RightShift → ClickGUI, экраны CrosshairEditor,
   Gallery, StatisticsCenter; снять F2-скриншоты и сравнить через
   `C:\Users\wwwKp\.config\opencode\skills\cheatclient-ui\scripts\compare.py`.
4. Проверить окна 1264×681@2, 1920×1080@2, 980×600@1; приложить side-by-side
   980×600 (макет | игра | diff). Без этого GUI-приёмка по `AGENTS.md` не закрыта.

## 6. Ограничения и правила

- Не коммитить, не пушить, не публиковать, не запускать `install.ps1`/`publish.ps1`.
- Не закрывать/не трогать запущенные Minecraft и Modrinth App; не запускать
  `tools/gui-drive.ps1`; не перехватывать игровые окна пользователя.
- `design/mockup.html` и `.playwright-mcp` — зона параллельного агента.
- `DEVLOG.md`, `DOTS_TASK.md`, `DOTS_REPORT.md`, `REVIEW.md` — исторические, их
  старые записи не переписываются (в `DEVLOG.md` только добавлена запись о ренейме).
- `PROJECT_STATE.md` — регламент и история; актуальная отметка о ренейме вверху.
- Исходная папка рабочей копии на диске сохраняет прежнее имя. Модель GitHub:
  старый `Kpa6ov/cheatclient` **навсегда** остаётся фидом моста `cheatclient 1.0.99`
  (не переименовывать и не удалять), новый `Kpa6ov/vantuz` — отдельный фид для
  Vantuz 1.1.0 и следующих версий. Публикация выполнена 19.12.2026: мост
  `cheatclient 1.0.99` — коммит `430957d` в `Kpa6ov/cheatclient`; Vantuz 1.1.0 —
  коммит `de0e7ef` в `Kpa6ov/vantuz`. `origin` рабочего дерева указывает на
  `Kpa6ov/vantuz`. Неотслеживаемые `DOTS_*`/`REVIEW.md`/`logs/` в релиз не входили.
