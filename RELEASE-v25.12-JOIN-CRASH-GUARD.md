# BorshVisual v25.12 — Join Crash Guard

## Изменения

1. Удалено применение FPS-профиля в момент клика по модулю из меню. Переключение теперь только меняет флаг; фактическое применение выполняет tick handler после полной загрузки мира.
2. Видеонастройки применяются только когда `player`, `world` и `networkHandler` уже доступны и один `ClientWorld` остаётся стабильным 60 тиков.
3. Введена схема конфига v3: старые настройки v25.11 один раз переводятся в `BALANCED`; сохранённый снимок исходных настроек восстанавливается на главном экране до подключения. Extreme выбирается пользователем явно.
4. RuntimeException при применении настроек приводит к откату снимка, выключению FPS Boost и записи ошибки в лог.
5. Внешний world-render entry point изолирует RuntimeException, а MatrixStack гарантированно восстанавливается в `finally`.
6. Fabric mod version `1.8.32-v25.12`; GitHub workflow собирает JAR внутри и публикует только `BorshLauncher.exe`.

## Автоматические проверки

- `tools/test_join_crash_guard_v2512.py` — deferred world-ready apply, no silent EXTREME promotion, rollback path, render exception guard.
- Existing cosmetic replacement, model audit, animation parity, wing, Weather/FPS, v25.9 feature, click behavior and Extreme FPS tests.
- Python compileall and Node syntax checks.
- ZIP integrity check.

## Ограничения

Crash-report пользователя не был предоставлен. Поэтому это crash-hardening, не forensic root-cause confirmation. Gradle wrapper download is blocked here by `UnknownHostException: services.gradle.org`; JAR compilation and live Minecraft/Sodium verification remain unconfirmed.
