# BorshVisual v25.0 — GitHub upload package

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
