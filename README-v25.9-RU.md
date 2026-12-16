# BorshVisual v25.9 — Media HUD, Visuals & Utilities

**Цель:** Minecraft Java 1.21.4 · Fabric · Java 21  
**Версия мода:** `1.8.29-v25.9`  
**Версия лаунчера:** `3.1.21-v25.9`

## Что изменилось

### Верхний HUD и музыка

- Главный Watermark перенесён в центральную верхнюю капсулу: скин игрока, ник, ping и FPS.
- Старый левый верхний Watermark/FPS-блок убран; больше не дублирует данные сбоку.
- Ниже располагается компактная media-плашка: обложка, название, исполнитель и текущая синхронизированная строка.
- Windows SMTC monitor получает метаданные активной медиасессии и обложку. Он не записывает звук и не загружает аудио.
- Лаунчер открывает официальный поиск YouTube, Spotify или SoundCloud во внешнем браузере.
- Синхронный текст ищется через LRCLIB. Автоприменение идёт только при совпадении названия и исполнителя; если у трека нет синхронизированного текста, строка не появится.
- Медиа-интеграция доступна, когда Windows-приложение или браузер публикует медиасессию. Это не гарантируется каждым плеером/видео.

### Weather

- Сохранён синий дождь с ограниченным количеством частиц.
- Лужи используют лёгкую геометрию: полупрозрачную тёмную водяную плёнку с неровным краем, деликатными бликами и рябью.
- Поверхность лужи берётся из фактической outline-формы блока, а не только из целочисленной высоты; это помогает на полублоках и ступенях.
- Мир/блоки не заменяются и не меняются. Это не полноценное shader-отражение.

### Категории и новые утилиты

- Категории Visuals, HUD и Utilities собраны в главном меню; сохранены отдельные страницы Particles, 3D, Party, FPS Boost и Weather.
- Weather доступен из Visuals, Optimization — из Utilities.
- Добавлен Auto Command: читает пользовательские строки из `config/borshvisual-autocommands.txt`, отправляет только на указанном адресе сервера (или `*`), максимум 5 команд, с задержкой после входа. По умолчанию выключен.
- Добавлен Command Safe: при включении блокирует ряд опасных административных корневых команд. По умолчанию выключен.
- Добавлен Sound Controller: меняет реальные локальные категории громкости Minecraft и сохраняет их через стандартные настройки игры.
- Добавлены новые HUD-компоненты: Arrow Nametag, Fall Damage estimate, Saturation HUD, Use Progress, Mace Helper и Hit Range.

## Что уже было и сохранено

Сохранены существующие системы косметики, 3D-модели, анимации, эффекты попаданий/убийств, частицы, Trails/Jump Circles, China Hat, Crosshair, Atmosphere, World Customizer, Target ESP/Hitbox/Block Overlay, Weather/FPS Boost, Armor HUD, Potions, Keystrokes, Target HUD, Inventory HUD, Totem Bar, TNT Timer, Hits, Item Highlighter, Healing Helper, Zoom, Chat Helper, Fast Swap, Lock Slot, PVP Safe и другие модули прежнего проекта.

## Честные границы функций из большого списка

Не помечаются готовыми только ради наличия переключателя: Custom Enchant, полноценный Font Blur, Item Physic, Motion Blur, Self Nametag, Fake Player, Free Look и отдельный Nimb. Custom Hand пока представлен существующими Hand Animations, а не полным редактором руки. Body Glow и Tab Customizer в текущем коде проще полноценного shader/глубокого UI-редактора; Totem Effect в этой версии не является полноценным отдельным набором анимаций. Эти части требуют следующих отдельных реализаций.

## Auto Command

При первом включении создаётся:

`<minecraft>/config/borshvisual-autocommands.txt`

Формат файла:

```text
# адрес сервера|команда без слеша
play.example.net|lobby
play.example.net|spawn
```

Адрес должен совпасть с адресом сервера в Minecraft. Строки с `*|команда` разрешены как wildcard, но включать их стоит только осознанно. Одно подключение не запускает команды повторно.

## GitHub: скачивается только лаунчер

Workflow выполняет следующие действия в одном Windows job:

1. Собирает Fabric JAR внутри CI.
2. Проверяет ID и точную версию JAR.
3. Встраивает JAR внутрь лаунчера.
4. Упаковывает `BorshLauncher.exe` через PyInstaller.
5. Загружает ровно один artifact: `BorshLauncher.exe`.

Отдельный JAR не публикуется как GitHub artifact и вручную скачивать его не нужно.

## Сборка вручную

Нужны Java 21, Python 3.12 и Node 22.

```powershell
.\gradlew.bat build --no-daemon
cd launcher/web-src
npm ci
npm run build
cd ../..
pip install -r launcher/requirements.txt pyinstaller==6.11.1
```

Полный упаковочный сценарий находится в `.github/workflows/build.yml`; для релиза следует использовать именно GitHub Actions, чтобы JAR был встроен в EXE.
