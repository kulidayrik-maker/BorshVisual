# BorshVisual v24.4 — Official Website + FunPay-only purchase

- Added a responsive red/white marketing and account website in `site/`.
- Only payment route shown is the seller's FunPay page; SBP/card/other methods are not offered.
- Registration requires a one-time FunPay license code; login is username/password.
- Added existing-account license activation and license status to account endpoint.
- Added license-checked download endpoint backed by a PRIVATE Cloudflare R2 bucket.
- Added Cloudflare Pages deployment guide.

Configure `site/config.js` with the actual Worker URL and actual FunPay seller/product URL before publishing Pages. Create a private R2 bucket and bind it as `LAUNCHERS` on the Worker, then upload the actual Windows launcher release as `BorshVisual-Windows-Complete.zip`.

No checkout/payment processing was implemented on the website. FunPay remains the only purchase channel. A code is delivered by FunPay auto-delivery and redeemed on the site.
