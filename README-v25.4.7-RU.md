# BorshVisual v25.4.7 — Full Model Audit

**Minecraft:** 1.21.4  
**Fabric Loader:** 0.16.10  
**Fabric API:** 0.119.2+1.21.4  
**Java:** 21  
**Launcher:** Pulse-inspired red/white theme

## Что изменено

- Проведён структурный аудит всех 84 косметических 3D-моделей: 20 крыльев, 25 головных аксессуаров, 15 предметов на спину и 24 питомца. Превью-импортёр построил все 84 рига: 789 костей и 4 170 куб-мешей.
- Исправлена обработка именованных клипов Pulse/Bedrock, составных состояний, Angel bone aliases, `pre/post`, `step`, Catmull-Rom и `easeInOutQuad`.
- Исправлены длительности 7 клипов, у которых ключевые кадры находились позже объявленного конца.
- Лаунчерное 3D-превью предпочитает позу `gui`, если модель её содержит.
- Исправления направления питомца «Смерть» остаются только в превью; игровой рендер не разворачивает его.
- Версия лаунчера и мода синхронизирована с v25.4.7; Minecraft 1.21.4 сохранён.

## Проверки

```bash
python tools/audit_cosmetics.py
node tools/test_cosmetic_animations.js
node --check launcher/web/viewer.js
node --input-type=module --check < launcher/web-src/viewer.src.js
python -m py_compile launcher/borsh_launcher.py tools/audit_cosmetics.py
```

Полный отчёт по всем моделям: `MODEL-AUDIT-v25.4.7-RU.md`.

## Сборка

Для мода установите Java 21, затем запустите:

```bash
./gradlew build
```

На Windows:

```bat
gradlew.bat build
```

Для Windows EXE используется workflow `.github/workflows/build.yml`; он сначала собирает JAR, затем включает соответствующий JAR в лаунчер. Не смешивайте EXE и JAR из разных запусков GitHub Actions.

**Ограничение текущего аудита:** в среде подготовки не удалось загрузить Gradle 8.12 и запустить клиент Minecraft. ZIP содержит исходный проект, а не подтверждённые готовые JAR/EXE.
