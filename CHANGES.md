## v69 (tests)
- Tests: new `ServerCheckerTest` (8 cases: phone offline, no ping, phone offline mid-check never punishes the server, ping-only mode, fast server, slow server, slow phone connection, speed not enforced) and a scorer test that pins the stale-speed contract the v65 selector fix relies on.
- No production code changed.

## v68 (lint fix)
- Fix: `lintDebug` StartActivityAndCollapseDeprecated in `KestrelTileService`. The code already uses the PendingIntent overload on API 34+; the Intent overload stays for older Android (the only one there), so the check is suppressed on that function.

## v67 (lint fix)
- Fix: `lintDebug` NewApi: `Constructor/Method#getParameterCount` is API 26 (minSdk is 24). Replaced by `parameterTypes.isEmpty()` / `parameterTypes.size` in `LibboxContract` and `PlatformNetwork` (same behaviour, works on Android 7).
- Release-notes: v66 (guard for `createNotificationChannel`) is included.

## v66 (lint fix)
- Fix: `lintDebug` failed with NewApi in `KestrelApp.onCreate`: `createNotificationChannel` does not exist before Android 8 (minSdk is 24), so the app would also have crashed at startup on Android 7.x. The channels are now created only on API 26+.
- No other change. v65 already passed the unit tests; lint was the only failing step.

## v65 (fixes from an independent review, each checked against the source first)
- Fix: auto-connect could pick a server by a speed measured in an older test. A ping-only re-test keeps the old speed for display but marks `testedWithSpeed = false`; `ServerSelector.isEligible()` now requires a speed from the latest test, and `SmartConnectEngine.speedTestTopWithoutSpeed()` re-measures servers whose latest test had no speed.
- Fix: the stage-0 TCP/TLS prefilter used an unprotected socket, so while the VPN was up (e.g. testing a server picked from the list) it could go through the active tunnel. It now uses the same `protect()` as the probe cores; if protection fails the prefilter is skipped (inconclusive) instead of marking the server dead.
- Fix: a crashing health probe was counted as HEALTHY (reset the failure streak, cleared the offline flag). New `TunnelHealthOutcome.PROBE_ERROR` changes neither; the error is logged.
- Fix: `ChunkedTestScheduler` kept keys claimed after a cancel/crash (the one being probed was never released) and could report "nothing left" when claimed keys filled the whole first batch. In-flight keys are released on every abnormal exit, and the candidate fetch widens until enough free keys are found or the list really ends.
- Crash trace is redacted before it is stored and is removed from disk once it has been moved into the diagnostics log.
- Tests: stale-speed eligibility, PROBE_ERROR in the tracker, claim release after cancel.
- Reviewed and NOT changed (see notes in the chat): CI `release` job dependency, adaptive-concurrency ceiling, Room destructive migration (DB is still v1), NetworkKey wifi/ethernet grouping, isRunning().
- Left for you: pin `SINGBOX_COMMIT` and `LIBBOX_SHA256` in CI (needs the real values from a trusted build).

## v64 (test compile fixes)
- Fix: `:app:compileDebugUnitTestKotlin` failed in two old test files:
  - `SingBoxConfigBuilderTest`: `vless()` was private to the first class but used by `SingBoxConfigMigrationTest`; now a file-level helper.
  - `PeriodicConnectivityGateTest`: `checker { ... }` bound the trailing lambda to the last parameter; `answers` is now last.
- No production code changed.

## v63 (big-file split, no behaviour change)
- UI files split along their natural seams (pure code moves, nothing rewritten; verified line-by-line that no code was lost):
  - `HomeScreen` 822 -> 378 lines: `HomeHeader`, `HomeConnectionControls` (server picker, protection chips, connect button), `HomeStatusSections` (connected stats, scan strip), `HuntProgressSheet`.
  - `SettingsScreen` 677 -> 293 lines: one file per section (`Appearance`, `DataUsage`, `RoutingPrivacy`, `HuntMode`, `ServerTesting`); state that is edited (URL draft, clear-cache dialog) stays in the screen.
  - `ServerListScreen` 560 -> 323 lines: `ServerRow`, `BestServerCard`, `ServerListDialogs`.
  - `CommonComponents` (678 lines) -> `Backgrounds`, `Cards`, `Buttons`, `Indicators`, `KestrelColors`.
- Former `private` composables that moved are now `internal` (same module only).
- `scripts/preflight.py`: new rule, no production Kotlin file over 600 lines.
- Not compiled here: the first CI run is the compile check for this refactor; if it fails it can only be a missing import or a visibility error in one of the moved files.

## v62 (cancellation fix, tooling, tests)
- **Fix: a cancelled scan could be recorded as a failed server.** In `ProxyProbePipeline` the ping and speed stages caught `Throwable` around `coreLock.withLock {}` (a cancellable suspension point), so cancelling a scan while a probe waited for the core lock turned the cancellation into a "core start failed" outcome. `CancellationException` is now re-thrown before the generic catch.
- `KestrelVpnService`: notification building/posting moved into `VpnNotifications` (no behaviour change); this is step 1 of the refactor plan in docs/ARCHITECTURE.md.
- `scripts/preflight.py` gained five checks: coroutine safety (the bug above would now fail CI), no `!!`/`GlobalScope`/`runBlocking` in production code, every `R.string.*` exists, `versionPatch` matches the newest CHANGES entry, manifest hygiene (backup off, only the launcher activity and the tile are exported). New `scripts/test_preflight.py` tests the checks themselves.
- CI: separate jobs (static checks -> unit tests + lint + debug APK, and a minified R8 release build), pull-request trigger, concurrency cancel, read-only token, test/lint reports uploaded, Gradle distribution checksum taken from gradle.org and enforced (`KESTREL_REQUIRE_SHA=1`). Shared setup lives in `.github/actions/setup-android-build`.
- `versionName`/`versionCode` now follow the release (1.0.62); before they were stuck at 1.0.0.
- New tests: AdaptiveConcurrencyControllerTest, LocaleFormattersTest, ConnectionSnapshotTest (20 cases; 171 unit tests in total).
- Repo hygiene: dependabot (Gradle + Actions), PR template, `.editorconfig`, stricter `.gitignore`, `docs/RELEASING.md`.
- Not compiled here (no Kotlin compiler / Android SDK in this environment): preflight and its self-tests pass, but please run `./gradlew testDebugUnitTest lintDebug assembleRelease` once.

## v61 (tests, failover, tooling)
- FailoverPolicy: a server the last scan marked DEAD is now only a last resort; untested/alive candidates further down the list are tried first.
- New `TunReusePolicy` (extracted from KestrelVpnService, behaviour unchanged): the rule "keep the TUN open on failover, reuse it on manual switch only if the split plan is unchanged" is now unit-tested.
- FingerprintHints: learned hints (400) and exhausted marks (2000) are bounded in memory and SharedPreferences.
- New `scripts/preflight.py`: static check (balanced brackets with string/template awareness, package vs directory, project imports that resolve, duplicate types). CI runs it first and now also runs `testDebugUnitTest` before assembling the APK.
- New tests: FingerprintHintsTest, TunReusePolicyTest, ConfigNormalizerTest, SingBoxConfigBuilderHelpersTest, extra FailoverPolicy cases.
- SECURITY.md and ARCHITECTURE.md updated (hardening notes, concrete refactor plan for the big files).
- Not compiled here (no Kotlin compiler in this environment): preflight passes on all 113 Kotlin files, but please run `./gradlew testDebugUnitTest` once.

## v60 (weak-spot hardening)
- ServerAddressResolver: bounded worker pool (8 daemon threads instead of an unbounded cached pool), identical concurrent lookups share one task, results are cached in a size-limited LRU (`ResolveCache`, 2048 entries) and FAILED lookups are cached for 60 s. Before, every probe of a dead/blocked domain waited for the full 3 s timeout again, which dominated scan time on large lists. All physical networks are tried (validated first) before the system resolver; a late answer still fills the cache after a caller timed out.
- TunnelHealthProbe: the three 204 endpoints are probed in parallel and the first success wins (was sequential: one filtered host delayed every health verdict and failover by a full timeout). Losing calls are cancelled. "Device offline" now means NO validated physical network (was: only the first network found, which mis-reported Wi-Fi-without-internet + working mobile data).
- DiagnosticsLog: file mirror keeps one open stream (no open/close per line), is capped at ~192 KB and rewritten from the ring buffer when it grows (it was unbounded during a session). IPv6 redaction no longer eats clock times / MAC-like strings and now catches compressed forms such as `::1`. New `detachFile()`.
- SubscriptionFetcher: blank bodies and HTML pages served as text/plain (captive portals) are rejected like HTML content-types, so a login page can never be parsed as a subscription.
- Parser / normalizer (links that can never work in sing-box are dropped at import instead of showing up as dead servers):
  - REALITY public key: standard-base64 alphabet and "=" padding are converted to the unpadded URL-safe form sing-box requires.
  - REALITY short id must be 0-16 hex characters in whole bytes.
  - TCP + HTTP header obfuscation (`headerType=http`, vmess `type=http`) and VLESS `encryption` other than `none` are rejected.
  - Shadowsocks `chacha20-poly1305` / `xchacha20-poly1305` are mapped to `chacha20-ietf-poly1305` / `xchacha20-ietf-poly1305`.
  - Canonical keys of the few links affected by key/cipher normalisation change once (their old test history is dropped on the next refresh).
- Tests: ResolveCacheTest, DiagnosticsLogHardeningTest, HtmlSniffTest, ProxyLinkParserHardeningTest.
- Not compiled here (no Kotlin compiler/Android SDK in this environment): please build once and run `./gradlew testDebugUnitTest`.

## v55
- Default minimum speed is now 0.2 Mbit/s (was 0.05). The slider has 25 steps (0.05 / 0.1 / 0.15 / 0.2 ... 10 Mbit/s) with fine steps at the low end. Saved values keep working; only fresh installs get the new default.
- Speed test size is 0.2 - 0.5 MB (was 0.2 - 0.3) in 10 KB steps (31 positions). The probe clamps to the same range (SPEED_PAYLOAD_MIN_KB / MAX_KB).
- "Check before connecting" now defaults to Ping + Speed (was Auto).
- Settings: both sliders keep the drag position locally and save once when the finger lifts (was one DataStore write per tick, which made the thumb jump). Mobile / Wi-Fi test-mode chips read the current stored value instead of a possibly stale StateFlow, so tapping one can no longer overwrite the other.
- Min speed label shows two decimals below 10 Mbit/s (1.25 / 1.75 were rounded).
- Not compiled here (no Android SDK/network): please build once.

## v54
- Fix: a REALITY server that works in v2rayN/v2rayNG showed "disconnected" here (log: `reality verification failed` ~250 ms after connect). sing-box's `chrome` uTLS fingerprint sends a post-quantum hybrid key share that some Xray servers cannot authenticate; v2rayN's older `chrome` does not.
- New `FingerprintHints`: when a REALITY server fails fast with that error, the prober retries with `firefox`/`ios`/`android` (patient single-server check: all three; bulk scans: two), remembers the working one per server (SharedPreferences) and uses it for speed test, smart connect and the real TUN start. An explicit fingerprint in Settings disables the automatic retry.

# v52
- Hunt rounds 1 and 2 now use a worker pool (like Quick Scan) instead of lock-step waves: one slow server no longer stalls the whole wave. Progress is saved every few keys and on cancel, so resume still skips finished work.
- Network epoch guard: NetworkKeyProvider.networkEpoch() counts network changes (appear/lost/validated flip). A probe that failed while the epoch changed (Wi-Fi <-> mobile, short drop) is not recorded against the server and is re-tested.
- Hunt round 2: a failed download with no internet is measured again instead of silently skipped.
- Not changed on purpose: coreLock (native core is not safe for parallel create/close; a multi-outbound instance needs on-device testing) and splitting KestrelVpnService/HomeScreen (pure refactor, too risky without a compiler).

# v51
- Penalty fix: a failed probe is written to the database ONLY if the phone itself has internet (PeriodicConnectivityGate.confirmServerFault). During an outage nothing is saved, workers wait, and the server is re-tested. Applies to Quick Scan, Hunt (rounds 1 and 3), "Connect" benchmark and failover. Old scheme wrote up to 9 wrong DEAD results before noticing and double-counted them on re-test.
- Phone internet test: online check is cached 2 s (fewer HTTPS probes); new direct download measurement of the phone itself. If a server looks "too slow" but the phone's own link is below the minimum, the server is accepted.
- Defaults: mobile test mode now PING_AND_SPEED too (the stored-value fallback was PING_ONLY).
- Perf: end-of-scan tier counts via COUNT query (was loading every alive server); Home radar observes only the top 14 (was every server on every DB write); server-list mapping moved off the main thread; IPv4 regex hoisted.
- Tests: gate test + scheduler outage test.

# v50 (pre-connect check, adjustable min speed, uTLS override, Mbit units)
- Settings > Speed: new "Check before connecting" (Auto / Ping only / Ping + Speed) for the server you tap. Auto follows Wi-Fi/mobile test mode and Data saver.
- New "Minimum speed" switch + slider (0.05 / 0.1 / 0.25 / 0.5 / 1 / 2 / 5 Mbit/s, default 0.05). Off = no minimum (tapped server and auto-pick accept any speed).
- New "TLS fingerprint (uTLS)" setting: force chrome/firefox/safari/ios/android/edge/random for REALITY/TLS servers (default: use the link's).
- Diagnostics log now records the REALITY parameters really used (sni, fp + source, flow, sid, short pbk) on tap-check and VPN start.
- Speeds in the server list and home card are now shown in Mbit/s (they were MB/s).
- Not compiled here (no Android SDK/network): please build once and watch for import/typing errors.

# v35 (device-log driven fix)
- Root cause of "connected but nothing loads": sing-box logged `no available network interface` for every DNS query and outbound connection. On Android 11+ the core cannot enumerate interfaces itself, and the bridge answered `false` to usePlatformDefaultInterfaceMonitor / usePlatformInterfaceGetter.
- New `PlatformNetwork` / `AndroidPlatformNetwork`: reports the default physical network (ConnectivityManager) to libbox and implements getInterfaces.
- sing-box log lines are now written to DiagnosticsLog with tag `singbox` (they were dropped); network events use tag `net`.
- Still NOT compiled here: libbox method names are matched by reflection and any mismatch is logged with tag `net`.

# v16 (final polish)
- Service logic extracted and tested: `TunnelHealthTracker` (failover rule) and `SplitTunnelPlan`. Fix: "exclude" split mode can no longer exclude this app itself (that made the health probe test the direct network).
- `LibboxContract` now pins exact signatures (`setup(SetupOptions)`, `newService(String, PlatformInterface)`, setters) and the SetupOptions no-arg constructor.
- Parser: 6 more tests (Reality, allowInsecure scope, case-insensitive schemes, comments/invalid counting, remark cap).
- Backup/transfer rules now exclude every data domain (DataStore holds the subscription URL and favourites).
- New docs/ARCHITECTURE.md; Persian README summary; extended device checklist.

# v15 (quality pass)
- libbox bridge: `PlatformBridge` extracted and unit-tested; java.lang.Object methods (equals/hashCode/toString) now behave normally; unknown libbox methods are logged once to DiagnosticsLog.
- Probe: local SOCKS start retries on a fresh port (port race), instead of marking the server dead.
- Scoring: weights and tier thresholds are named constants; new boundary/monotonicity tests.
- Subscription fetch: https->http redirects refused (client + check), HTML (captive portal) responses rejected.
- UI: "Reduce visual effects" setting (also forced on low-RAM devices): no backdrop blur, no ambient animation; film grain moved to its own layer so it is no longer redrawn on every orb frame.
- Tests: 52 -> 68 (PlatformBridge, TUN/DNS/Iran-bypass JSON, scorer, subscription config).
- Build: gradlew verifies `distributionSha256Sum` when present (KESTREL_REQUIRE_SHA=1 makes it mandatory); build-libbox.sh supports SINGBOX_COMMIT / LIBBOX_SHA256 pins; Go pinned to 1.24.x; job timeouts; .editorconfig/.gitattributes.
- i18n check now compares format placeholders too.
- Formatting: 59 flat (un-indented) Kotlin/Gradle files re-indented (whitespace only; verified token-identical).
- Still NOT compiled or device-tested here.

# v14 (final polish)
- Exit-IP check moved from the UI into SettingsViewModel (uses the tunnel client); privacy text discloses all contacted endpoints.
- Added docs/DEVICE_TEST_CHECKLIST.md; README status section.
- Server list search + favorites-first; Settings rows have roles and 48dp targets.

# v12 changes
- Stage-0 prefilter no longer uses the system resolver (IP literals only); local probe core resolves via encrypted DNS.
- FailoverPolicy extracted + tested; probe concurrency capped at 8 sing-box instances.
- i18n parity script in CI, gradlew.bat, CONTRIBUTING.md, DAO/Socks5/migration tests.

# v9 changes
- Always-on VPN: system/null-intent starts now connect to the best cached server (START_STICKY).
- Failover failure keeps the TUN open (traffic blocked, alert shown) instead of leaking.
- Failover guarded against concurrent runs; failed-key set is thread-safe; health check every 10 s.
- libbox PlatformInterface bridge: explicit defaults for monitor/getter/notification methods.
- CI uses setup-gradle (no gradlew in zip); notification channels localized; schemas dir added.
- Corrected v8 claim: dead-core detection is the health probe, not isRunning().
- New tests: ConfigRepositoryImplTest, ConnectionManager-independent contract checks.

# v8 changes
- Hardening: LibboxContract (+tests) fails fast on incompatible libbox; TunLeakInvariantsTest; redacted DiagnosticsLog + Settings copy; CI assembleRelease job.
- Haze 1.6.0 added: real backdrop blur behind every liquidGlass surface (AuroraBackground is the hazeSource).
- Polish: liquidGlass adapts to light theme (frosted white), brace/paren sanity-checked.
- Background rebuilt (calm mesh + grain + halos), glass lens, chips with checks, data totals, glass hunt button.
- UI v3 "Liquid Glass": translucent rim-lit glass surfaces, vivid drifting orbs, glow progress ring, glass slide control.
- UI v2 "Falcon HUD": telemetry tick ring, HUD corner-bracket panels, mono numerics.
- Icon/theme colors moved to Ember palette; Settings: exit-IP check.
- Leak fixes: health probe no longer sends direct requests over the physical network; direct DNS now DoH; dead-core detection triggers failover; Always-on/lockdown shortcut in Settings.
- UI: Obsidian & Ember theme, dot-grid background, bento cards, tracked typography, protection chips.

# Fixes applied

Static fixes only — nothing was compiled here (no Android SDK / network). Build once and run the unit tests.

## Critical
1. Added `KestrelApp.kt` (@HiltAndroidApp, notification channels, WorkManager `Configuration.Provider`).
2. Added `di/Qualifiers.kt` + `di/CoroutinesModule.kt` (`@IoDispatcher`, `@DefaultDispatcher`, `@ApplicationScope`).
3. `libbox.aar` and the Gradle wrapper jar still must be produced locally (see "You still need to").
4. TUN DNS: rule `outbound:any -> dns-direct` so proxy-server domains are never resolved through the proxy; removed the invalid `detour: direct`; direct resolver is now 8.8.8.8.
5. Reality now always gets uTLS (`chrome` fallback).

## Logic
6. EMA is updated once per probe (`updateEma=false` for speed stage, Hunt rounds 2 and 3).
7. Ping/jitter: every sample uses a fresh connection; ping is the lower median; jitter = max-min of comparable samples.
8. Dead servers (stage-0 failure) no longer count as "timeouts" for AIMD; AIMD floor is 4.
9. Stage-0 timeout 3 s; DEAD cooldown 15 min -> 1 h -> 6 h -> 24 h.
10. Hunt uses `getHuntCandidates` (includes recently-tested alive servers).
11. Quick Scan uses a worker pool; no new probe after the deadline; ping stage has a 10 s budget; speed stage has its own 12 s box.
12. One scoring formula (unmeasured speed = neutral 50); speed clock starts at the first byte.
13. OfflineDetector: only a clean 204 (or Apple "Success") counts, returns on the first success.

## Security / stability
14. IPv6 address + `::/0` route in the VPN interface and TUN config.
15. MTU 1400; TUN stays open during failover (kill-switch); libbox gets its own dup'ed fd.
16. See 4.
17. `allowInsecure` from links is ignored unless the new Settings switch "Allow invalid TLS certificates" is on.
18. Inactive configs older than 7 days (and orphan results) are deleted; `importedAtMs` is preserved.
19. Home observes a single best server (`observeBestServer`) instead of the whole list.
20. Network key looks through the VPN to the physical network.
21. Probe clients use a private non-keeping connection pool.
22. Added `httpupgrade` and `h2` transports; subscription cap raised to 16 MB. Still unsupported: xhttp, SS plugins (sing-box limitation).
23. `startForeground()` is always called before `stopSelf()`.

## UI redesign (Aurora)
- Theme: deep-ink dark palette + teal/violet accents, refined light theme, rounded shape scale.
- New components: AuroraBackground, GlassCard, GlassIconButton, StatTile, GradientButton.
- PowerButton: canvas-drawn orb with glow, rings and rotating progress arc.
- Home and Server list redesigned. ViewModels and logic untouched.

## Fast connect / auto scan
- Power button connects instantly to the cached best server (unchanged). If nothing is cached it now scans in ping-only 20 s chunks (max 4) and connects as soon as the first EXCELLENT/GOOD server appears (`QuickScanRequest.stopAfterUsableTarget`), then connects to the best available.
- After every subscription refresh/app open a silent ping-only Quick Scan runs (max 3 chunks), skipped when connected, offline, or Data Saver is on.
- Set `SubscriptionConfig.DEFAULT_SUBSCRIPTION_URL` to your own repo.

## Project hardening
- Parser/Base64/mirror-URL unit tests, CI (build libbox, unit tests, lint), Dependabot, SECURITY.md, README, issue template.
- `scripts/validate_subscription.py` + `docs/config-repo-workflow.yml`: clean the config repo before publishing.

## UI v2 – "Falcon Radar"
- Home: live radar of REAL tested servers (distance = latency, colour = tier), sweep while idle/connecting, ripples when connected.
- Slide-to-connect control (RTL-aware, accessible) replaces the power button; live throughput sparkline + latency/time tiles.

## UI polish pass
- Settings, Privacy, Onboarding, Server list empty state now use the Aurora/Glass design system; section titles accented; privacy text split into cards.
- Screen transitions: fade + subtle scale (direction-neutral, fine for RTL).
