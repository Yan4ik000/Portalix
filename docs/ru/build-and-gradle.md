**Русский** | [English](../en/build-and-gradle.md)

# Сборка и Gradle

## Требования

- **JDK 25** - запуск Gradle и сборка версий `26.1.2`, `26.2`, `26.3`.
- **JDK 21** - дополнительно нужен для сборки `1.21.1` и `1.21.11`.

Gradle ищет установленные JDK через переменные окружения `JAVA_HOME`, `JAVA_21_HOME` и `JAVA_25_HOME` (указано в `gradle.properties`).

## Основные команды

По умолчанию задачи работают с версией из `default_minecraft_version` (сейчас `26.3`).

| Команда | Назначение |
| --- | --- |
| `./gradlew build` | Сборка Fabric и NeoForge для всех поддерживаемых версий Minecraft |
| `./gradlew build -PmcVersion=26.2` | Сборка обоих загрузчиков только для `26.2` |
| `./gradlew :fabric:build -PmcVersion=26.3` | Сборка только Fabric для `26.3` |
| `./gradlew :neoforge:build -PmcVersion=26.3` | Сборка только NeoForge для `26.3` |
| `./gradlew build26.3` | Отдельная задача сборки конкретной версии (создаётся для каждой папки в `versions/`) |
| `./gradlew test -PmcVersion=26.3` | Запуск юнит-тестов на `:fabric:test` и `:neoforge:test` |
| `./gradlew clean -PmcVersion=26.3` | Очистка сборки указанной версии |
| `./gradlew sourceOrigins -PsourceFile=...` | Показывает, из какой папки и версии берётся файл |

Готовые JAR копируются в `common/build/libs/`. Старые JAR с другим номером версии для того же загрузчика и версии Minecraft удаляются автоматически.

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

На этапе `processResources` в `build.gradle` подставляются шаблоны в `fabric.mod.json`, `META-INF/neoforge.mods.toml` и `*.mixins.json`:

- `compat-mixins.json` - группы миксинов совместимости.
- `client-mixins.json` - список клиентских миксинов. Если в версии это map, записи добавляются после якорей из `client-mixins-base.json`. Если это обычный список (в старых версиях, где рендер сильно отличается), он заменяет список целиком.

Дубликаты и неизвестные якоря вызывают ошибку сборки.

## Модуль `common` и JAR

`common` компилирует общий код и контракты, но собственные задачи `jar` и `remapJar` у него отключены. Итоговые архивы собирают `:fabric` и `:neoforge`.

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
