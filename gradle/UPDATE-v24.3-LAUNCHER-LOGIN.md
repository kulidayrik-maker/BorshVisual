# BorshVisual v24.3 — Launcher login-only update

- Registration UI and activation-code entry were removed from the launcher.
- The home screen remains visible after startup.
- Play requires a valid Borsh account session and opens the login dialog when signed out.
- Login dialog contains username and password only, plus a link to the Borsh account website.
- API URL and website URL are in a collapsed one-time connection section, not in the account form.
- Python registration method was removed from the launcher API surface; account creation is website-only via Cloudflare Worker `POST /v1/register` with a one-time activation code.
- GitHub Actions embeds `BORSH_API_URL` and `BORSH_ACCOUNT_WEB_URL` from repository Variables into `build_config.json` in the EXE.

## GitHub repository variables

Settings → Secrets and variables → Actions → Variables:

- `BORSH_API_URL`: deployed Cloudflare Worker HTTPS origin.
- `BORSH_ACCOUNT_WEB_URL`: public website URL (set after publishing the account website).

`BORSH_ADMIN_KEY` stays as a Cloudflare Worker Secret and must not be added to the launcher or GitHub Actions variables.

## Purchase / activation / download policy

The intended flow is: purchase → receive one-time key → activate key on the website → create account → download launcher from the licensed account cabinet → sign in to launcher. The Cloudflare Worker already requires a valid key for `POST /v1/register`; a private download bucket and website UI still need to be deployed before downloads can be technically restricted at the file-storage layer. Do not expose a public GitHub artifact URL as a protected download.
