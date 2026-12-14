# Security policy
Report vulnerabilities privately (GitHub "Report a vulnerability"), not in public issues.

Design rules this project follows:
- The local SOCKS proxy used for benchmarking binds to 127.0.0.1 on a random port and requires random per-instance credentials, so other apps cannot use or fingerprint it.
- In VPN mode traffic goes through a TUN inbound; no unauthenticated local proxy is exposed.
- Subscriptions are fetched over HTTPS only (redirects to HTTP are refused), size-capped, HTML responses rejected, and parsed defensively.
- `allowBackup=false` and every data domain is excluded from cloud backup and device transfer; configs never leave the device. No analytics.

## Threat model: public subscriptions
The default subscription is a third-party public list. Its server operators can observe (and the list owner can alter) traffic that is not end-to-end encrypted. Treat it as untrusted: use HTTPS sites only, avoid logins on sensitive accounts, and prefer your own subscription URL (Settings).

## Hardening notes (v60-v62)
- Proxy-host DNS lookups run on a bounded pool, are bound to the physical network, and are cached (hits 5 min, misses 1 min, 2048 entries max): a hostile or broken resolver cannot exhaust threads or memory.
- The diagnostics log is redacted on write (IPv4, IPv6 incl. compressed forms, UUIDs, long tokens), size-capped on disk, and never uploaded.
- Subscription bodies that are empty or look like an HTML page are rejected even when served as text/plain.
- Import-time validation drops links sing-box cannot honour (bad REALITY short id, unsupported VLESS encryption, TCP header obfuscation) so they never reach the probe stage.
- The tunnel health probe only talks through the tunnel; the physical network is queried via ConnectivityManager flags, never with our own requests (no IP leak).
- `scripts/preflight.py` runs in CI before the build (it also rejects `!!`, `GlobalScope`, `runBlocking`, undefined string resources, unexpected exported components and swallowed coroutine cancellation).
- CI verifies the Gradle distribution against the checksum published by gradle.org and runs with a read-only token.
- v62: a cancelled scan can no longer be recorded as a failed server (it used to lower a healthy server's score).

## Known limits
- Always-on VPN is supported (system start connects to the best cached server); "Block connections without VPN" (lockdown) is enforced by Android, not the app.
- If a failover cannot start, the TUN stays open and traffic is blocked (never leaked) until the user reconnects or disconnects.
- Dead-core detection relies on the tunnel health probe (~30 s), not on a libbox callback.
- The sing-box JSON uses fields deprecated in 1.12+ (sniff, dns-out, legacy DNS address); the build is pinned to v1.11.15. Migrate before bumping.
- The Stage-0 prefilter resolves proxy host names with the system resolver (visible to the ISP resolver).
