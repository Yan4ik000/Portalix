**Русский** | [English](../en/paper.md)

# Сервер Paper

У Portalix есть серверная версия для Paper. Игрокам всё равно нужен соответствующий клиентский мод Portalix на Fabric или NeoForge. Для Fabric также установите Fabric API. Версии Minecraft и Portalix на сервере и клиентах должны совпадать.

## Требования и совместимость

Используйте Horizon 1.0.0+93 и Java 25. Выберите сборку Paper для вашей версии Minecraft.

| Minecraft | Сборка Paper | Клиенты с Portalix |
| --- | --- | --- |
| 26.4.1 | 93 (beta) | Fabric |
| 26.3 | 278 | Fabric, NeoForge |
| 26.2 | 135 | Fabric, NeoForge |
| 26.1.2 | 74 | Fabric, NeoForge |
| 1.21.11 | 133 | Fabric, NeoForge |
| 1.21.1 | 133 | Fabric, NeoForge |

## Установка

1. Поместите [Paper](https://papermc.io/downloads/paper) и [Horizon](https://github.com/CraftCanvasMC/Horizon#readme) в каталог сервера. Назовите файлы `server.jar` и `horizon.jar` соответственно.
2. Скопируйте сборку `Portalix-paper-*.jar` для вашей версии Minecraft в папку `plugins`.
3. Из каталога сервера запустите `java -jar horizon.jar --nogui` с Java 25.
