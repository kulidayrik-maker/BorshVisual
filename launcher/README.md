# Borsh Launcher v24.3

## Account flow

- The launcher has **login only**: username + password. It contains no registration form and no activation-code field.
- The normal home screen remains visible when signed out. The user is prompted to sign in only when they click Play or the account button.
- Starting Minecraft is blocked unless `/v1/me` confirms a valid Borsh session.
- Account registration happens on the Borsh website after a one-time purchase key has been activated. The website calls the account API `POST /v1/register`; the launcher does not.
- The login dialog has a collapsed one-time connection section for the API URL and account website URL.

## Configure endpoints

Set GitHub repository variables before building the Windows launcher:

- `BORSH_API_URL` — the deployed Cloudflare Worker HTTPS origin (`https://...workers.dev`).
- `BORSH_ACCOUNT_WEB_URL` — the public account website URL (when the website is deployed).

The GitHub workflow writes these values into `launcher/build_config.json` and bundles that file into the EXE. For local development, set the same environment variables or enter the addresses once in the collapsed launcher connection settings.

The `BORSH_ADMIN_KEY` secret is never bundled into the launcher.
