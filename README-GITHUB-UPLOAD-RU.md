# BorshVisual v25.8 — GitHub upload package

## Важно: GitHub публикует только лаунчер

Актуальный workflow `.github/workflows/build.yml` собирает мод как внутренний шаг, встраивает его JAR в ресурсы лаунчера и публикует **ровно один artifact: `BorshLauncher.exe`**. Отдельных скачиваний JAR, Modrinth pack, полного ZIP или Account API artifact больше нет. Сам лаунчер устанавливает Minecraft 1.21.4, Fabric, Fabric API и встроенный BorshVisual.

Для обновления GitHub Desktop используй содержимое этого проекта: замени файлы в своей папке репозитория, проверь изменения, затем commit/push. После успешного Actions workflow скачивай только `BorshLauncher.exe` из artifact `BorshLauncher`.

This folder combines the current project with the site account-download button, the configured public URLs, and the FunPay key generator recovery fixes.

## Public site settings

`site/config.js` is configured with the current BorshVisual Worker URL, FunPay profile, and Google Drive launcher link. The account dashboard only reveals the launcher button after the Worker reports an active license. The Google Drive link itself is shareable, so it is not DRM; anyone who obtains the link may open it if Google Drive sharing is set to “Anyone with the link”.

## Worker deployment

The Worker source is in `cloudflare-worker/src/index.js`. PBKDF2 uses 100,000 iterations because the current Cloudflare Workers WebCrypto runtime rejects a larger iteration count. Deploy this Worker from the `cloudflare-worker` directory (or with the existing Cloudflare Workers deployment settings). Do not change the D1 database ID or expose `BORSH_ADMIN_KEY`.

**Existing-account note:** accounts whose password hashes were generated with 600,000 iterations may need a password reset/re-registration because WebCrypto in this Worker runtime cannot verify that old count. Test an existing account after deploying before opening sales.

## FunPay key generator

Run `issue_funpay_codes.bat`. Select the extracted project folder if asked. If `funpay-delivery-items-PENDING.txt` exists, the script will offer to retry the same batch; choose `Y` only after deploying the updated Worker. The same saved codes are retried and are not regenerated. When the Worker confirms the batch, the pending file is renamed to `funpay-delivery-items.txt`.

The generator saves plaintext keys locally before sending them to the Worker. Keep `funpay-delivery-items*.txt` private. These files are excluded by `.gitignore` and must never be committed to GitHub. Keep `BORSH_ADMIN_KEY` out of the repository.

## GitHub Desktop

Use this folder as the project contents for your existing local repository. Copy/replace its contents into the repository directory, review the changed files in GitHub Desktop, and commit/push. Do not add generated key files, `.env`, or `.dev.vars`.


## v25 — Discord Presence и HUD

Для Discord Rich Presence см. `DISCORD-RICH-PRESENCE-SETUP-RU.md`. Создай GitHub Actions variable `BORSH_DISCORD_APP_ID`, затем пересобери лаунчер. Список перенесённых и ещё адаптируемых систем Pulse см. `PULSE-MIGRATION-v25-RU.md`.


## v25.2.0 — строгий слот косметики
В каждый момент времени активен только один предмет: новый выбор снимает предыдущий. Исправлен предпросмотр крупных моделей, отключено наложение старых крыльев/питомцев/эффектов поверх выбранной 3D-модели.


## v25.2.1 — исправление одной косметики и координат
- Одновременно можно надеть только один предмет: 3D-модель, питомец или старый эффект.
- Исправлен порядок трансформаций по исходному Pulse: pivot игрока → поворот Z 180° → смещение модели.
- Уменьшены предельные размеры крыльев, шапок, рюкзаков и питомцев.
- Исправлен реальный `viewer.js`, который загружает EXE.


## v25.2.2 — Single Cosmetic / Preview Coordinate Fix
- Одновременно можно надеть только один предмет: новая косметика заменяет предыдущую.
- Каталог больше не надевает первую модель автоматически при открытии.
- Исправлено преобразование координат preview и повороты костей/кубов по порядку Pulse.
- Уменьшены пределы размера крыльев, шапок, рюкзаков и питомцев.
- Убрано наложение старых эффектов на выбранную 3D-косметику.


## v25.2.3 — исправление точек крепления косметики
- Убрана лишняя вертикальная прибавка +6px в предпросмотре аксессуаров корпуса.
- В игре предметы корпуса теперь крепятся на высоте 0.75 блока, головные аксессуары — на 1.5 блока.
- Скорректированы безопасные пределы размера моделей, без чрезмерного уменьшения обычных крыльев и рюкзаков.
- Один общий слот экипировки: новый предмет заменяет старый.


## v25.4.4 — дополнительные исправления после аудита

- Исправлено определение занятого слота косметики: невалидный JSON больше не блокирует остальные визуальные эффекты.
- Лаунчер сохраняет настройку процедурных крыльев, если слот косметики пуст.
- Матрицы костей и кубов гарантированно закрываются при ошибках данных модели.
- Версии лаунчера и мода синхронизированы: `3.1.13-v25.4.4` и `1.8.20-v25.4.4`.

## v25.4.3 — исправление дублирующихся/застрявших крыльев и слота косметики

- Мод перечитывает файл выбранной 3D-косметики каждые 5 тиков (4 раза в секунду).
- Смена предмета определяется по полному содержимому JSON и уникальному nonce, а не только по времени/размеру файла.
- Если новая модель повреждена или не загрузилась, старый предмет очищается, а не остаётся висеть в игре.
- Питомцы и legacy-косметика перечитываются из активной папки `config` во время игры, а не только при запуске Minecraft.
- Старые процедурные крылья отключаются по умолчанию и при любом выборе/снятии предмета через лаунчер, чтобы не наслаиваться на импортированную 3D-модель.
- Версии лаунчера и мода синхронизированы: `3.1.12-v25.4.3` и `1.8.19-v25.4.3`.

**Важно после обновления:** пересобери лаунчер и мод в одном GitHub Actions запуске и используй `BorshLauncher.exe` вместе с JAR из того же запуска. Не смешивай EXE и JAR от разных сборок. При запуске лаунчер убирает из `mods` старые/переименованные копии с Fabric mod id `borshvisual`.

## Актуально с v25.8 — один файл для скачивания

Старые инструкции выше, где требовалось скачивать EXE и JAR одной сборки, относятся к прошлым версиям. В v25.8 совпадающий Fabric JAR встраивается в EXE автоматически. GitHub Actions публикует только `BorshLauncher.exe`; JAR, Modrinth pack и служебные файлы отдельно не скачиваются.
