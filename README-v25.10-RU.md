# BorshVisual v25.10 — PowerShell CI & Module Click Fix

**Minecraft:** Java Edition 1.21.4  
**Loader:** Fabric  
**Java:** 21  
**Fabric API:** 0.119.2+1.21.4  
**Fabric mod:** `1.8.30-v25.10`  
**Launcher:** `3.1.22-v25.10`

## Исправление GitHub Actions

В Windows job workflow выполнялся через PowerShell, но проверка ES-модуля была записана с Bash-перенаправлением stdin:

```text
node --input-type=module --check < launcher/web-src/viewer.src.js
```

Символ `<` PowerShell не воспринимает как перенаправление stdin и выдаёт `ParserError`. Теперь workflow копирует исходник во временный файл `.mjs` и запускает:

```powershell
$viewerCheck = Join-Path $env:RUNNER_TEMP 'borsh-viewer-check.mjs'
Copy-Item launcher/web-src/viewer.src.js $viewerCheck -Force
node --check $viewerCheck
if ($LASTEXITCODE -ne 0) { throw 'ES module viewer source syntax check failed.' }
```

Node проверяет содержимое как ES module по расширению `.mjs`; PowerShell не разбирает символ `<` как оператор.

## Поведение кликов в меню

- **Левая кнопка мыши (ЛКМ)** по любой части строки функции, включая `•••` и переключатель: включить/выключить.
- **Правая кнопка мыши (ПКМ)** по любой части строки: открыть параметры.
- Больше нет скрытой правой области строки, которая открывает настройки при левом клике.
- Состояние сохраняется сразу после переключения.

Специальные настройки открываются так:

- `Sound Controller` → микшер громкости.
- `FPS Boost` → профили Balanced / Performance / Competitive / Ultra и Smart Performance.
- `Weather` → синий дождь, мокрые поверхности и интенсивность.

## FPS Boost — отдельная функция

`FPS Boost` находится в `Utilities` как обычный модуль. ЛКМ включает и выключает оптимизацию. ПКМ открывает экран профилей. При выключенной функции коэффициенты качества возвращаются к `1.0`, обычная дальность косметики — к 64 блокам, адаптивное снижение качества не работает. Телеметрия frame-time продолжает собираться для отображения статистики.

Профиль по умолчанию — `Performance`, чтобы включение FPS Boost реально уменьшало бюджеты декоративной геометрии, частиц и некоторых собственных рендереров BorshVisual. Настройки Minecraft или сервера автоматически не меняются.

## Weather — отдельная функция

`Weather` находится в `Visuals` как обычный модуль. ЛКМ включает или выключает дождь и мокрые поверхности. ПКМ открывает экран настроек. Состояние главного переключателя синхронизировано с отдельным weather properties-файлом; настройки луж и интенсивности сохраняются отдельно.

## Проверки

В проект добавлен `tools/test_click_behavior_v2510.py`. Он проверяет:

- шесть обычных вкладок вместо отдельных вкладок Weather/FPS Boost;
- ЛКМ → общий toggle и ПКМ → специализированный экран настроек;
- синхронизацию Weather с конфигом;
- отключение оптимизационных коэффициентов при выключенном FPS Boost;
- отсутствие POSIX stdin-перенаправления в PowerShell workflow.

Сохранены остальные регрессионные тесты, полный аудит 84 моделей/анимаций и сборка одного downloadable artifact — `BorshLauncher.exe`.

## Статус сборки

Локальные Python/JavaScript и модельные проверки проходят. Полная Gradle-сборка в данной среде не стартовала: wrapper не смог разрешить `services.gradle.org` (`UnknownHostException`). Поэтому готовый JAR и игровой запуск в Minecraft здесь не заявляются как проверенные. GitHub Actions должен выполнить Gradle build и публиковать только `BorshLauncher.exe`.
