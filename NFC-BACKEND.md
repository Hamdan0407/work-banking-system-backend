# NFC backend foundation

This is a local mock issuer/catalog integration. No NFC hardware, bank, card network or payment network is connected. A future Android/iOS client will read NFC and submit only opaque, tokenized metadata; the mobile scanner is outside this phase.

Set `AURUM_NFC_HMAC_KEY` to a randomly generated base64 value containing at least 32 bytes, through local secret configuration. If absent, preview returns 503. Never commit or print this key. Keep the key stable across restarts; rotating it changes duplicate detection and requires a controlled migration.

`POST /api/v1/nfc/cards/preview` accepts exactly `technology`, `network`, `cardType`, `issuerIdentifier`, `lastFour`, `tokenReference`, `nonce`, and `clientTimestamp`. Token references start with `tok_`; nonces start with `nfc_` and both require at least 24 opaque characters after the prefix. Timestamps must be within five minutes. Unknown fields, PAN, CVV, PIN, raw payloads, tokens in request bodies and oversize requests are rejected. The preview expires after two minutes and does not activate a card. `POST /confirm` consumes the preview once and requires the same Firebase workspace. Other endpoints list, retrieve, refresh catalog details, and soft-remove active links.

The server derives the workspace from the verified Firebase JWT. NFC requests have a separate 30-per-minute credential/IP API limit. Fingerprints and nonce digests use keyed HMAC-SHA256 and never appear in responses. Catalog image match type is `VERIFIED` only for an explicit verified mock catalog tuple; otherwise the response uses a generic image. The catalog contains mock data only. Card responses expose masked digits and catalog metadata, never token references or fingerprints.

The HMAC provides correlation and replay protection within this backend, not proof that a physical card was read or that the client token is genuine. Real card linking needs an approved issuer/tokenization provider, device attestation, consent and compliance review. Apply `docker/runtime-grants.sql` after the new migration when using the separated runtime role.
