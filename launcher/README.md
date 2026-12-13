# Borsh Launcher

Окно в стиле Pulse: 3D-скин, питомцы, кнопка «Играть». Сам находит `.minecraft`, докачивает Minecraft 1.21.4 + Fabric 0.16.10 + Fabric API,
кладёт мод в `.minecraft/borsh/mods` и запускает игру (офлайн-режим, ник из лаунчера).

* Готовый `BorshLauncher.exe` — артефакт GitHub Actions (вкладка Actions → build → BorshLauncher).
* Из исходников: `pip install -r requirements.txt && python borsh_launcher.py` (нужен `mod/borshvisual.jar` или `../build/libs/*.jar`).
* Интерфейс без лаунчера (демо): открой `web/index.html` в браузере.
* Пересобрать 3D-вьюер: `cd web-src && npm i && npm run build`.
* Данные лаунчера: `%APPDATA%\BorshLauncher` (ник, питомец, скин, лог).
