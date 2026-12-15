# BorshVisual v25.4.8 — Precision Audit Fixes

**Minecraft:** 1.21.4  
**Fabric Loader:** 0.16.10  
**Fabric API:** 0.119.2+1.21.4  
**Java:** 21  
**Launcher:** Pulse-inspired red/white theme

## Исправления этого ревью

- Catmull-Rom в launcher preview теперь использует кубический член `alpha³`; численный регрессионный тест проверяет точный результат `5.625`.
- `viewer.src.js` и собранный `viewer.js` одинаково обрабатывают одноточечные `pre/post`-ключи.
- Обработка Bedrock `loop` синхронизирована с Java, включая `hold_on_last_frame`.
- Исправлена посадка головных аксессуаров ID 175, 176 и 177 по вычисленным pivot/rotation/cube bounds.
- Усилена проверка текстур: CRC PNG-чанков и полная декомпрессия IDAT.
- Сохранено независимое направление питомца «Смерть»: поворот 180° применяется только в лаунчерном превью, не в игровом рендере.
- Осталась целевая версия Minecraft 1.21.4 и красно-белая тема Pulse Visual.

## Повторный аудит

```bash
python tools/audit_cosmetics.py
node tools/test_cosmetic_animations.js
node --check launcher/web/viewer.js
node --check launcher/web-src/viewer.src.js
python -m py_compile launcher/borsh_launcher.py tools/audit_cosmetics.py
```

Результат текущего локального прогона: 84/84 модели импортируются, 789 костей и 4 170 куб-мешей построены, 84/84 PNG-потока прошли CRC/IDAT проверку. Для 47 анимированных моделей и 227 клипов сравнены 124 185 пар значений между source и bundled player — расхождений нет. Численные Catmull-Rom, одиночные pre/post и Bedrock `hold_on_last_frame` regression tests пройдены.

Полный список моделей и ограничения проверки: `MODEL-AUDIT-v25.4.8-RU.md`.

## Сборка

Требуется Java 21. На Windows запустите `gradlew.bat build`; на macOS/Linux — `./gradlew build`.

В этой среде Gradle 8.12 не удалось скачать: `services.gradle.org` не разрешился (`UnknownHostException`). Поэтому этот ZIP содержит исходный проект, а не готовый проверенный JAR или EXE. Запуск клиента Minecraft 1.21.4 и визуальная проверка игровых позиций здесь не выполнялись.
