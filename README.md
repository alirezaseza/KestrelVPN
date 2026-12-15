<div align="center">

# KestrelVPN

### Android VPN client with staged proxy discovery, network-aware benchmarking and an embedded sing-box data plane

**Imports public subscriptions → measures every candidate on *your* current network in cheap-to-expensive stages → connects to the best one → keeps the tunnel alive with health-checked failover that never leaks.**

[![Build](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml/badge.svg)](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![sing-box](https://img.shields.io/badge/sing--box-v1.11.15%20(libbox)-orange)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-lightgrey)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

English · [فارسی](README.fa.md)

[Overview](#1-overview) · [Architecture](#3-architecture) · [Discovery & ranking](#4-server-discovery-and-ranking) · [VPN runtime](#5-vpn-runtime-routing-and-failover) · [Security](#7-security-and-privacy) · [Build](#10-build-from-source) · [Tests & CI](#11-tests-quality-gates-and-ci)

</div>

---

## Table of contents

1. [Overview](#1-overview)
2. [Feature summary](#2-feature-summary)
3. [Architecture](#3-architecture)
4. [Server discovery and ranking](#4-server-discovery-and-ranking)
5. [VPN runtime, routing and failover](#5-vpn-runtime-routing-and-failover)
6. [Network and failure semantics](#6-network-and-failure-semantics)
7. [Security and privacy](#7-security-and-privacy)
8. [Technology stack](#8-technology-stack)
9. [Repository map](#9-repository-map)
10. [Build from source](#10-build-from-source)
11. [Tests, quality gates and CI](#11-tests-quality-gates-and-ci)
12. [Configuration and operation](#12-configuration-and-operation)
13. [Known boundaries](#13-known-boundaries)
14. [Ecosystem](#14-ecosystem)
15. [Contributing](#15-contributing)
16. [License](#16-license)

---

## 1. Overview

KestrelVPN deliberately separates two problems:

| Problem | Subsystem | Question it answers |
|---|---|---|
| **Finding** a usable proxy | *Discovery* — import, parse, normalise, probe, score, persist | “Which of these thousands of public configs works **right now, on this network**?” |
| **Operating** a tunnel | *Connection* — config builder, `VpnService`/TUN, health, failover | “How do I carry all traffic through it, and recover when it dies, without leaking?” |

Evaluation is **staged**: cheap reachability checks shrink the candidate set before protocol-level probing and optional throughput tests. *Smart Connect* optimises for time-to-first-usable-server; *Hunt Mode* runs a deeper, resumable tournament.

Current version: **1.0.69** (`versionPatch = 69`; see [CHANGES.md](CHANGES.md)). Package `com.kestrel.vpn`, ~100 Kotlin source files, 31 unit-test files.

## 2. Feature summary

* **Subscription import** — HTTPS only, size-capped (16 MiB), HTML/empty bodies rejected, GitHub-raw URLs automatically get jsDelivr mirrors as fallbacks; background refresh via WorkManager (min interval 30 min).
* **Protocols** — VLESS (incl. REALITY), VMess, Trojan, Shadowsocks over TCP, WebSocket, gRPC, HTTPUpgrade and HTTP/H2.
* **Network-scoped quality data** — every measurement is keyed by `(config, physical network)`; Wi-Fi results never masquerade as mobile results.
* **Smart Connect** and **Hunt Mode** (three-round tournament, persisted & resumable per network).
* **Composite scoring** (latency, speed, jitter, reliability EMA) with escalating dead-server cooldowns.
* **Split tunnelling** per app: *off*, *exclude selected*, *include only selected*; the app itself always stays inside the tunnel.
* **Failover** with TUN reuse: black-holes instead of leaking if no replacement can be started.
* **Quick Settings tile**, persistent notification, Always-on VPN support.
* **Persian / English** UI with RTL support; `scripts/check_i18n.py` keeps both string tables in sync.
* **Privacy by design** — no analytics, no backups, redacted local diagnostics.

## 3. Architecture

```mermaid
flowchart TB
    UI["Jetpack Compose screens"] --> VM["ViewModels"]
    VM --> APP["Application orchestration"]
    APP --> REPO["ConfigRepository"]
    REPO --> DB[("Room")]
    REPO --> FETCH["SubscriptionFetcher"]
    FETCH --> PARSE["ProxyLinkParser"]
    PARSE --> NORM["ConfigNormalizer"]
    APP --> SCHED["ChunkedTestScheduler<br/>AdaptiveConcurrencyController"]
    SCHED --> PROBE["ProxyProbePipeline"]
    PROBE --> CORE["SingBoxProxyCore"]
    CORE --> LIB["libbox · sing-box"]
    PROBE --> SCORE["ServerScorer"]
    SCORE --> DB
    APP --> SELECT["ServerSelector · SmartConnectEngine<br/>HuntModeOrchestrator"]
    SELECT --> SERVICE["KestrelVpnService"]
    SERVICE --> BUILDER["SingBoxConfigBuilder"]
    BUILDER --> LIB
    SERVICE --> TUN["Android TUN"]
    SERVICE --> HEALTH["TunnelHealthProbe + Tracker"]
    HEALTH --> FAIL["FailoverPolicy"]
```

### Layers and contracts

| Layer | Main implementation | Contract |
|---|---|---|
| Presentation | Compose screens; `HomeViewModel`, `ServerListViewModel`, `SettingsViewModel`, `SplitTunnelViewModel` | Turn interaction into state and commands |
| Application | `SmartConnectEngine`, `HuntModeOrchestrator`, `ChunkedTestScheduler` | Coordinate discovery, scheduling, selection, progress and cancellation |
| Domain | `ProxyConfig`, `ServerTestResult`, `ConnectionState`, `ConfigRepository`, `ProxyCore` | Policy independent of Android UI and native libbox types |
| Data | `SubscriptionFetcher`, `ProxyLinkParser`, `ConfigNormalizer`, Room DAOs, DataStore | Ingest links, create canonical records, persist measurements and preferences |
| Probe runtime | `ProxyProbePipeline`, `SingBoxProxyCore`, `ProbeProtector`, `PeriodicConnectivityGate` | Isolated, temporary measurements through a loopback proxy |
| VPN runtime | `KestrelVpnService`, `VpnConnectionManager`, `TunnelHealthProbe/Tracker`, `FailoverPolicy`, `TunReusePolicy`, `SplitTunnelPlan` | Own the TUN descriptor, active core, lifecycle and recovery |
| Platform adapter | `PlatformBridge`, `PlatformNetwork`, `LibboxContract` | Translate Android callbacks to the native contract; fail fast on incompatible libbox |

Hilt wires the graph; coroutines + Flow carry async work and state; Room stores configs, results and hunt progress; DataStore stores preferences.

### Import-to-connection sequence

```mermaid
sequenceDiagram
    participant U as User
    participant F as SubscriptionFetcher
    participant P as Parser / Normalizer
    participant R as Repository (Room)
    participant S as Scheduler
    participant Q as ProbePipeline
    participant C as ServerScorer
    participant V as VpnService
    U->>F: import subscription
    F->>P: downloaded text
    P->>R: canonical configs (upsert)
    U->>S: Smart Connect / Hunt
    S->>Q: bounded batch
    Q->>Q: stage 0 preflight → ping → optional speed
    Q->>C: evidence
    C->>R: network-scoped result
    S->>V: chosen config
    V->>V: build TUN + sing-box runtime
```

## 4. Server discovery and ranking

### Import and identity

`SubscriptionFetcher` downloads over HTTPS (redirects to HTTP are refused; connect/read/call timeouts 10/15/20 s; body ≤ 16 MiB). `ProxyLinkParser` parses defensively; `ConfigNormalizer` builds a **canonical key** so equivalent links collapse into one logical endpoint. Display aliases live separately from identity. Import-time validation drops links sing-box cannot honour (bad REALITY short id, unsupported VLESS encryption, TCP header obfuscation), so they never reach probing.

### Probe pipeline

| Stage | Operation | Evidence provided |
|---|---|---|
| **0 · preflight** | Resolve host (bounded pool, bound to the physical network, cached) and TCP/TLS reachability on a `protect()`ed socket | Endpoint accepts connections — *not* proof of a working proxy |
| **1 · protocol probe** | Start a temporary sing-box core, request through a loopback SOCKS inbound | The proxy can carry a request; yields ping and jitter samples |
| **2 · throughput** | Bounded download (default payload 300 KB in Hunt) | Point-in-time speed on the active network |
| **3 · scoring** | Combine latency, speed, jitter and reliability history | Comparable 0–100 score and tier |

Temporary probe instances bind to loopback on random ports with per-instance random credentials.

**Test intensity (`TestSpeedMode`)**

| Mode | Ping workers | Ping samples | Chunk size |
|---|---:|---:|---:|
| Slow | 4 | 3 | 16 |
| Medium | 8 | 2 | 24 |
| Fast | 12 | 1 | 40 |

Concurrency is additionally governed at runtime by `AdaptiveConcurrencyController` and `DeviceResourceMonitor`, and the scheduler yields between chunks.

### Scoring model

```text
score = 0.40·ping + 0.35·speed + 0.15·reliability + 0.10·jitter      (each term 0–100, result clamped 0–100)
```

| Component | Normalisation |
|---|---|
| Ping | linear: 50 ms → 100, 1500 ms → 0 (clamped) |
| Speed | logarithmic: `100·ln(kbps/100)/ln(250)`; ≤ 100 kbps → 0, 25 Mbit/s → 100. **Unmeasured speed counts as 50**, distinct from measured zero |
| Jitter | linear: 0 ms → 100, 400 ms → 0 |
| Reliability | EMA of success, α = 0.35, initial 0.70 (success pulls toward 1, failure multiplies by 0.65) |

**Tiers:** *Excellent* — score ≥ 75, ping ≤ 350 ms and (speed ≥ 1.5 Mbit/s or not measured) · *Good* — score ≥ 45 and ping ≤ 900 ms · *Slow* otherwise · *Dead* on failure.

**Cooldowns (dead servers):** 1st failure 15 min → 2nd 1 h → 3rd 6 h → 4th+ 24 h. A successful result is considered fresh for 15 min. Offline phones and cancelled scans are **never** recorded as server failures.

### Smart Connect vs. Hunt Mode

**Smart Connect** — fastest path to a working server: re-checks a previous known-good candidate, evaluates a small ranked set, expands in bounded chunks only if necessary. Auto-connect requires a speed from the *latest* test (stale speeds are re-measured).

**Hunt Mode** — resumable tournament, progress persisted per network (`HuntState` in Room):

| Round | Operation | Default |
|---|---|---|
| 1 · Ping | Ping-test up to the sample size, keep the best fraction | up to **10 000** candidates, keep **30 %** |
| 2 · Speed | Speed-test survivors | up to **40** contenders |
| 3 · Finals | Repeat measurements for the finalists, second download test, winner judged on the average | **5** finalists × 3 samples |

Work is time-boxed per chunk (25 s) so the UI stays responsive and the run survives interruption.

## 5. VPN runtime, routing and failover

`KestrelVpnService` owns the TUN descriptor and the active sing-box instance. `SingBoxConfigBuilder` generates the runtime JSON (targeting sing-box 1.11): a **TUN inbound** with `auto_route`, `strict_route` and the **`mixed` stack** (kernel TCP + gVisor UDP, much faster than pure gVisor on phones); DNS via DoH to `1.1.1.1` (remote) and `8.8.8.8` (direct) with **FakeIP**; route rules for DNS hijacking and bypass lists; the selected outbound with its transport/TLS/REALITY settings.

```mermaid
flowchart LR
    A["Android apps"] --> T["VpnService / TUN"]
    T --> R["sing-box routing<br/>(hijack-dns, rules)"]
    R --> P["Selected proxy outbound"]
    R --> D["Direct / bypass"]
    P --> N["Remote proxy"]
    D --> N2["Network"]
```

### Split tunnelling

`SplitTunnelPlan` is a pure, unit-tested function from `(mode, packages, ownPackage)`; Android forbids mixing allow- and disallow-lists, so a plan carries at most one.

| Mode | Effect |
|---|---|
| Off | Everything uses the tunnel |
| Exclude | Selected apps bypass the tunnel |
| Include | Only selected apps use the tunnel (empty selection → no split) |

KestrelVPN **always stays inside the tunnel**, otherwise its health probe and exit-IP check would measure the direct network and report a healthy tunnel falsely.

### Health supervision and failover

* The health probe sends requests **through the tunnel** (~30 s cadence); `TunnelHealthTracker` converts outcomes into verdicts. A *crashing* probe is its own outcome (`PROBE_ERROR`) that neither resets nor increments the failure streak.
* Physical-network availability is read from `ConnectivityManager` flags, never by the app’s own requests (no IP leak).
* On failure, `FailoverPolicy` chooses the best candidate that has not failed in this session; servers last measured **DEAD** are used only as a last resort. `TunReusePolicy` keeps the TUN open during failover and reuses it on a manual switch only when the split plan is unchanged.
* If no replacement can start, **the TUN stays open and traffic is blocked** rather than leaked. Android’s own “Block connections without VPN” (lockdown) remains an OS-level control.

## 6. Network and failure semantics

* A physical-network transition invalidates in-flight probes.
* Offline ≠ proxy failure: `PeriodicConnectivityGate` pauses and retries.
* Coroutine **cancellation is control flow**, never a failed-server measurement (enforced by a CI rule).
* `LibboxContract` checks, at start-up, every class/method signature the reflection-based bridge needs, so an incompatible `libbox.aar` fails with a readable message instead of at connect time.
* Tunnel health and physical-network availability are separate signals.

## 7. Security and privacy

* Benchmark SOCKS listeners: `127.0.0.1`, random port, random per-instance credentials. In VPN mode traffic uses the TUN inbound — **no unauthenticated local proxy** is ever exposed.
* Subscriptions: HTTPS only, size-capped, HTML rejected even when served as `text/plain`.
* `allowBackup=false`; every data domain is excluded from cloud backup and device transfer. **No analytics. Configs never leave the device.**
* Diagnostics log is redacted on write (IPv4/IPv6 incl. compressed forms, UUIDs, long tokens), size-capped and never uploaded; crash traces are redacted before storage.
* DNS resolution of proxy hosts uses a bounded pool bound to the physical network, with a cache (hits 5 min, misses 1 min, ≤ 2048 entries).
* Manifest hygiene is CI-enforced: only the launcher activity and the Quick-Settings tile are exported.
* **Threat model:** public-subscription server operators can observe — and the list owner can alter — traffic that is not end-to-end encrypted. Treat the default list as **untrusted**; prefer HTTPS sites, avoid sensitive logins, and use your own subscription URL when possible.

Details: [SECURITY.md](SECURITY.md) · device validation: [docs/DEVICE_TEST_CHECKLIST.md](docs/DEVICE_TEST_CHECKLIST.md). Report vulnerabilities privately via GitHub “Report a vulnerability”.

## 8. Technology stack

| Area | Technology (versions from `gradle/libs.versions.toml`) |
|---|---|
| Language / JDK | Kotlin 2.1.20, JDK 17, KSP 2.1.20-1.0.32 |
| UI | Jetpack Compose (BOM 2025.02.00), Material 3, Navigation Compose 2.8.9, Haze (blur) |
| DI | Hilt 2.56.2 (+ `hilt-work`, `hilt-navigation-compose`) |
| Async | Kotlin coroutines 1.10.1, Flow |
| Persistence | Room 2.7.1, DataStore Preferences 1.1.7 |
| Background | WorkManager 2.10.5 |
| Network / serialisation | OkHttp 4.12.0, kotlinx.serialization 1.8.0 |
| Proxy runtime | **sing-box v1.11.15** via `libbox.aar` (built from source, tag-pinned) |
| Build | AGP 8.9.1, Gradle 8.11.1 |
| Platform | `minSdk 24` · `compileSdk/targetSdk 36` · packaged ABI **arm64-v8a** |
| Native build | Go ≥ 1.24, Android NDK 27.2.12479018 |
| Tests | JUnit 4, MockK, Turbine, Robolectric, coroutines-test |

## 9. Repository map

```text
KestrelVPN/
├── app/src/main/java/com/kestrel/vpn/
│   ├── KestrelApp.kt        # Application, channels, DI root
│   ├── data/                # local (Room, DataStore) · parser · remote · repository
│   ├── domain/              # models, repository & core interfaces
│   ├── engine/
│   │   ├── core/            # SingBoxConfigBuilder, SingBoxProxyCore, PlatformBridge, LibboxContract, TlsPolicy…
│   │   ├── probe/           # ProxyProbePipeline, connectivity gate, offline detector
│   │   ├── scheduler/       # ChunkedTestScheduler, AdaptiveConcurrencyController, DeviceResourceMonitor
│   │   ├── scoring/         # ServerScorer
│   │   ├── selection/       # ServerSelector, ServerChecker, SmartConnectEngine
│   │   └── hunt/            # HuntModeOrchestrator + request types
│   ├── vpn/                 # KestrelVpnService, health, failover, split-tunnel, tile, notifications, refresh worker
│   ├── ui/                  # home · servers · settings · splittunnel · onboarding · privacy · components · theme
│   ├── di/                  # Hilt modules
│   └── util/DiagnosticsLog.kt
├── app/src/test/            # 31 JVM test files
├── app/src/main/res/        # values (en) · values-fa · xml (backup rules, network security config)
├── scripts/                 # build-libbox.sh · preflight.py (+tests) · check_i18n.py · validate_subscription.py
├── docs/                    # ARCHITECTURE · RELEASING · DEVICE_TEST_CHECKLIST · config-repo-workflow.yml
├── .github/                 # workflows/build.yml · actions/setup-android-build · dependabot · templates
├── CHANGES.md · SECURITY.md · CONTRIBUTING.md · README.fa.md · LICENSE (GPL-3.0)
└── gradle/ · build.gradle.kts · settings.gradle.kts · gradle.properties
```

## 10. Build from source

**Requirements:** JDK 17 · Android SDK (API 36) · Android NDK **27.2.12479018** · Go ≥ 1.24, Git, Make, Unzip (for libbox) · Python 3.12 (helper scripts).

```bash
git clone https://github.com/alirezaseza/KestrelVPN.git
cd KestrelVPN
export ANDROID_HOME="$HOME/Android/Sdk"

bash scripts/build-libbox.sh      # clones SagerNet/sing-box @ v1.11.15 → app/libs/libbox.aar
./gradlew assembleDebug           # debug APK
```

`build-libbox.sh` accepts `SINGBOX_TAG` (default `v1.11.15`), an optional `SINGBOX_COMMIT` and an optional expected `LIBBOX_SHA256`; on mismatch it aborts and deletes the artefact. `libbox.aar` is generated locally and **not committed**.

**Release builds:** copy `keystore.properties.example` → `keystore.properties` (or set the `RELEASE_*` environment variables) and run `./gradlew assembleRelease` (R8 minification + resource shrinking). **Never commit signing keys.** See [docs/RELEASING.md](docs/RELEASING.md). Version codes are derived as `major·10000 + minor·100 + patch`, ×10, plus an ABI offset.

## 11. Tests, quality gates and CI

```bash
./gradlew testDebugUnitTest lintDebug
python3 scripts/preflight.py
python3 -m unittest discover -s scripts -p "test_*.py"
python3 scripts/check_i18n.py
```

JVM tests cover parsing/normalisation (incl. hardening), repository & DAO behaviour, scoring, scheduling and adaptive concurrency, selection, Hunt orchestration, config building and leak invariants (`TunLeakInvariantsTest`), failover, TUN-reuse, split-tunnel planning, health tracking, diagnostics redaction and libbox-contract checks. They do **not** replace testing on physical devices, real carriers and VPN lifecycle transitions — use the [device checklist](docs/DEVICE_TEST_CHECKLIST.md).

**CI** (`.github/workflows/build.yml`, read-only token, concurrency-cancelling):

| Job | Does |
|---|---|
| `static` | `preflight.py` (+ its self-tests) and `check_i18n.py` |
| `debug` | Unit tests → lint → debug APK; uploads test/lint reports and APK |
| `release` | Minified R8 release assemble as smoke test (signed only if secrets are set) |

`preflight.py` is a project-specific static analyser that fails the build on: unbalanced brackets, package/directory mismatch, unresolved project imports, duplicate types, `!!`, `GlobalScope`, `runBlocking`, undefined `R.string.*`, swallowed `CancellationException` around cancellable calls, unexpected exported manifest components, a stale `versionPatch`, and any production Kotlin file over **600 lines**.

## 12. Configuration and operation

* Import a subscription URL (default: the [`Public`](https://github.com/alirezaseza/Public) repository’s `sub/all.txt`) or paste share links.
* In **Settings**: test intensity, speed-test behaviour, Hunt parameters, per-network defaults, split-tunnel policy, appearance (incl. reduced effects), language.
* Use **Smart Connect** normally; **Hunt Mode** for a thorough search.
* The **Quick Settings tile** and the persistent notification expose connect/disconnect.
* Export the **redacted diagnostics** when reporting issues.

## 13. Known boundaries

* Packaged ABI is **arm64-v8a** only.
* Benchmarks describe the network path *at measurement time*.
* Dead-core detection relies on the ~30 s tunnel-health probe, not a libbox callback.
* The core is pinned to **sing-box 1.11.15**; the generated DNS configuration still uses the legacy server `address` form that newer sing-box releases deprecate — migrate the builder before bumping the core.
* Stage-0 prefilter resolves proxy host names with the system resolver (visible to the ISP resolver).
* Supported URI/transport matrix = parser ∩ bundled sing-box.
* `libbox.aar` provenance pins (`SINGBOX_COMMIT`, `LIBBOX_SHA256`) are optional and should be set in CI from a trusted build.

## 14. Ecosystem

```mermaid
flowchart LR
    PUB["Public repo<br/>collect → validate → benchmark"] -->|"sub/all.txt (fastest first)"| K["KestrelVPN<br/>re-measure on-device → connect"]
```

[`Public`](https://github.com/alirezaseza/Public) refreshes the default subscription every ~30 minutes from a datacentre vantage point; KestrelVPN re-ranks everything on the user’s actual network. `docs/config-repo-workflow.yml` shows how to run your *own* config repository with automatic cleaning.

## 15. Contributing

1. Open an issue describing the behaviour or change.
2. Keep domain policy independent of Android UI and libbox-specific code.
3. Add or update tests for parser, scheduler, scoring and lifecycle invariants.
4. Run the commands in [§11](#11-tests-quality-gates-and-ci) before opening a PR.

See [CONTRIBUTING.md](CONTRIBUTING.md) and the PR template.

## 16. License

GNU General Public License v3.0 — see [LICENSE](LICENSE).
