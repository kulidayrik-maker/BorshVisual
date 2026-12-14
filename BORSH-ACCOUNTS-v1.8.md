# Borsh owner accounts v1.8

## Built-in launcher accounts
- Yarika
- Artyra

The launcher contains salted PBKDF2-HMAC-SHA256 password verifiers (600,000 rounds, unique salts). Plaintext passwords are not included in the repository or launcher configuration. Login is required each time the launcher starts. The account session lives only in the running process.

## Minecraft nick profiles
Each Borsh account has its own list of offline Minecraft nick profiles. Create/select profiles in Accounts. This does not replace Microsoft/Xbox authentication: servers configured with `online-mode=true` still require a real Microsoft account with Minecraft Java Edition.

## Friend code
The launcher displays a profile-specific `BV1-...` friend code. Paste a friend's code in the Friends screen. For two-way cosmetic visibility, both players must add each other's current profile code. The code includes the Borsh account label and Minecraft profile nick, plus a typo-detection checksum.

**Important limitation:** this is a shareable identity code and a local friend-list helper, not a hosted account registry, online request service, or anti-cheat-proof identity. The friend's profile nick is stored in the local `config/borshfriends.txt`. Incoming/sent request delivery and global online presence need a real backend/server and are not claimed as implemented here.

## Paid access
The two built-in accounts are a local launcher gate for development/testing. This client-side check is not a secure paid-license system: a user who can modify the source can bypass it. Production payment/subscription enforcement requires a server-side licensing API with revocable licenses and account management.

## Change password
Open Accounts → Безопасность аккаунта. Enter the current password and a new password of 10–128 characters. The new salted PBKDF2 verifier is stored in the local launcher config; it is not synchronized to other PCs.
