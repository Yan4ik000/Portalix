**Русский** | [English](../en/build-and-gradle.md)

# Сборка и Gradle

## Требования

- **JDK 25** - запуск Gradle, сборка версий `26.x` и всех серверных сборок Paper.
- **JDK 21** - дополнительно нужен для сборки `1.21.1` и `1.21.11`.

Gradle ищет установленные JDK через переменные окружения `JAVA_HOME`, `JAVA_21_HOME` и `JAVA_25_HOME` (указано в `gradle.properties`).

## Основные команды

По умолчанию задачи работают с версией из `default_minecraft_version` (сейчас `26.3`).

| Команда | Назначение |
| --- | --- |
| `./gradlew build` | Сборка всех поддерживаемых сочетаний версии Minecraft и загрузчика |
| `./gradlew build -PmcVersion=26.4.1` | Сборка Fabric и Paper для `26.4.1` |
| `./gradlew build -PmcVersion=26.2` | Сборка Fabric, NeoForge и Paper для `26.2` |
| `./gradlew :fabric:build -PmcVersion=26.3` | Сборка только Fabric для `26.3` |
| `./gradlew :neoforge:build -PmcVersion=26.3` | Сборка только NeoForge для `26.3` |
| `./gradlew :paper:jar -PmcVersion=26.1.2` | Сборка серверного модуля для Paper с Horizon |
| `./gradlew :paper:prepareServer -PmcVersion=26.1.2` | Подготовка локального сервера в `paper/build/26.1.2/server` |
| `./gradlew build26.3` | Отдельная задача сборки конкретной версии (создаётся для каждой папки в `versions/`) |
| `./gradlew test -PmcVersion=26.3` | Запуск юнит-тестов на `:fabric:test` и `:neoforge:test` |
| `./gradlew clean -PmcVersion=26.3` | Очистка сборки указанной версии |
| `./gradlew sourceOrigins -PsourceFile=...` | Показывает, из какой папки и версии берётся файл |

Готовые JAR копируются в `common/build/libs/`. Старые JAR с другим номером версии для того же загрузчика и версии Minecraft удаляются автоматически.

Начиная с Portalix 1.4.0, перед публикацией соберите все версии командой `./gradlew build` после последнего коммита. Приложите к релизу GitHub JAR для Fabric на каждую версию Minecraft из `versions/`. Проверьте `gradle.properties` каждой версии. Если задан `neoforge_version`, приложите также JAR для NeoForge. Если задан `paper_dev_bundle`, приложите JAR для Paper.

Скрипт публикации сверяет метаданные и поле `Portalix-Revision` в манифесте каждого архива с коммитом тега. Локальные сборки с незакоммиченными изменениями входных файлов получают отметку `dirty`, сборки без Git - `unknown`. Для публикации такие архивы нужно пересобрать из чистого репозитория.

При публикации релиза на GitHub скрипт отправляет все JAR в один проект Modrinth. На CurseForge он сначала загружает Fabric и NeoForge в проект модов (`1786970`), затем Paper в проект плагина (`1914758`). Токен `CURSEFORGE_TOKEN` должен разрешать загрузку в оба проекта.

Если одна площадка уже приняла файлы, при ручном запуске `Publish release to mod platforms` выберите в `platform` только вторую площадку. Выбирайте `Both` только для отправки на обе площадки. Для продолжения прерванной загрузки на CurseForge укажите в `curseforge_start_at` имя первого ещё не загруженного JAR из лога. Если загрузка прервалась на Paper, укажите соответствующий JAR Paper, чтобы не отправлять моды повторно.

## Собственный Gradle wrapper (`PortalixGradle.java`)

В `gradle/wrapper/PortalixGradle.java` обёртка перед вызовом `GradleWrapperMain` подставляет аргумент `--project-cache-dir=.gradle/minecraft/<версия>`.

Причина в том, что Gradle открывает кэш истории выполнения задач ещё до запуска `settings.gradle` и `build.gradle`. При сборке разных версий Minecraft через один общий `.gradle/` кэши начинают конфликтовать и перезаписывать результаты.

`settings.gradle` проверяет это правило: при запуске Gradle в обход обёртки без `--project-cache-dir` или с кэшем от другой версии сборка остановится с ошибкой.

Когда `./gradlew build` собирает несколько версий за раз, для остальных версий запускается вложенный Gradle через `JavaExec` с нужным `--project-cache-dir` и `-PmcVersion=<target>`.

## Как устроены `versions/` и ссылки

Логика подключения исходников под выбранную версию находится в `gradle/minecraft-sources.gradle`:

- Папка считается поддерживаемой версией Minecraft, если внутри `versions/<имя>` есть `gradle.properties`.
- В `versions/<версия>/gradle.properties` задаются `java_version` (если отличается от значения по умолчанию), `minecraft_remap` (`true` для `1.21.1` и `1.21.11`, `false` для `26.x`), а также версии Fabric Loader, Fabric API, NeoForge, Sodium, Iris и AsyncParticles.
- Если файл в новой версии совпадает со старой, используется прямая относительная ссылка на **оригинал** в более ранней версии (цепочки ссылок запрещены).
- На Windows при клонировании с `core.symlinks=false` Git создаёт текстовые файлы с относительным путём `../...` вместо симлинков. Скрипт обрабатывает это через задачу `resolveMinecraftSources`, собирая рабочую копию в `build/<версия>/resolved-sources` без изменения исходной папки.

Перед переносом или правкой файла в `versions/` проверьте, какие версии на него ссылаются:

```sh
./gradlew sourceOrigins -PsourceFile=MyClass.java
```

Без `-PmcVersion` выводится сравнение по всем версиям (`original` или `26.3 -> 26.2`). С `-PmcVersion=26.3` выводятся точные входы для этой версии и список всех версий, использующих тот же файл.

## Генерация конфигов миксинов

Задача `processResources` подставляет параметры в `fabric.mod.json`, `META-INF/neoforge.mods.toml`, `horizon.plugin.json` и `*.mixins.json`.

- `compat-mixins.json` - группы миксинов совместимости.
- `client-mixins.json` - список клиентских миксинов. Если в версии это map, записи добавляются после якорей из `client-mixins-base.json`. Если это обычный список (в старых версиях, где рендер сильно отличается), он заменяет список целиком.

Дубликаты и неизвестные якоря вызывают ошибку сборки.

## Модуль `common` и JAR

`common` компилирует общий код и контракты, но собственные задачи `jar` и `remapJar` у него отключены. Итоговые архивы собирают `:fabric`, `:neoforge` и `:paper` для доступных платформ.

Модуль `:paper` компилирует серверную часть `common/src/main` через Weaver. Параметр `paper_dev_bundle` задаёт версию API, `paper_build` и `paper_sha256` выбирают сервер для тестов. При наличии `portalix.at` Weaver и Horizon применяют одни и те же правила доступа при компиляции и запуске.

На `1.21.1` и `1.21.11` (`minecraft_remap=true`) Fabric формирует релизный JAR задачей `remapJar`, на `26.x` - обычной `jar`. На NeoForge везде используется `jar`.

У Fabric после упаковки в `META-INF/MANIFEST.MF` сортируется `Fabric-Loom-Client-Only-Entries` для воспроизводимости сборки (вместе с `reproducibleFileOrder = true` и `preserveFileTimestamps = false`).

## Адаптеры Sodium и Iris (`gradle/render-compat.gradle`)

Из-за изменений API между версиями Sodium и Iris не весь код из `common/src/compat` можно скомпилировать против одной версии зависимости.

`gradle/render-compat.gradle` исключает такие файлы из `compileClientJava` и компилирует их отдельными задачами против нужной версии мода (`sodiumRegionArena`, `sodiumAsyncMap`, `sodiumSectionCollectors`, `irisNativeBackend`), после чего добавляет скомпилированные классы в выход `client`.

На NeoForge у Sodium 0.7+ основные классы находятся внутри вложенного JarJar-архива (jar-in-jar, описан в `META-INF/jarjar/metadata.json`), поэтому `neoforge/build.gradle` использует `extractSodiumCompileJar` и извлекает `net.caffeinemc:neoforge` в `build/.../compile-libraries/`. В Sodium 0.6 классы находятся во внешнем JAR, поэтому он подключается напрямую.

## Подпись релизных JAR (`gradle/signing.gradle`)

Если в корне проекта есть `signing.properties`, релизные JAR подписываются через `jarsigner` (`SHA256withRSA` / `SHA-256`) и сразу проверяются с `-verify -strict`.

В `signing.properties` задаются три поля:
- `storeFile` - путь к хранилищу ключей.
- `passwordFile` - файл с паролем.
- `alias` - алиас ключа.

Без `signing.properties` подпись пропускается, поэтому для обычной разработки дополнительная настройка не нужна. Кэширование подписанных архивов отключено, чтобы локальные ключи не сохранялись в кэше.
