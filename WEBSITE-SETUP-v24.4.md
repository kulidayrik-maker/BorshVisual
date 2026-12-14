# BorshVisual Website v24.4 — deployment checklist

## Required before publication
1. In `site/config.js`, set the actual Worker URL in `API_BASE_URL`.
2. In `site/config.js`, set your actual FunPay seller/product URL in `FUNPAY_URL` (only purchase method).
3. Commit/push the project to GitHub.

## Cloudflare Pages
Create a separate Pages project connected to the same GitHub repository:
- Production branch: `main`
- Framework preset: None
- Build command: empty
- Build output directory: `site`
The Worker project remains a separate Workers Builds project with Root directory `cloudflare-worker`.

## Secure launcher file
1. Create a PRIVATE Cloudflare R2 bucket named `borshvisual-downloads`.
2. Upload the real Windows launcher package from a successful GitHub Actions build with object key `BorshVisual-Windows-Complete.zip`.
3. Add R2 binding to Worker: variable `LAUNCHERS` → bucket `borshvisual-downloads`.
4. Redeploy Worker. Do not enable public access to the bucket.

## Purchase and delivery
- Website offers FunPay only.
- FunPay auto-delivery gives buyer a single-use `BV-XXXX-XXXX-XXXX` code.
- Buyer creates an account using the code on the website.
- The website account dashboard checks `/v1/me`; download button only works when license.active=true.
- Download route `/v1/download` checks the same D1 license record before streaming the R2 object.

## Endpoint changes in this version
- `GET /v1/me` returns `license.active` and `license.count`.
- `POST /v1/activate` activates a new unused code on an existing account.
- `GET /v1/download` requires account token + active license + private R2 binding.

Do not publish `BORSH_ADMIN_KEY` or `funpay-delivery-items.txt` to GitHub. Do not put an R2 public URL into the website.
