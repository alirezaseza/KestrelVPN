## What changed
<!-- one or two sentences -->

## Checklist
- [ ] `python3 scripts/preflight.py` and `python3 scripts/check_i18n.py` pass
- [ ] `./gradlew testDebugUnitTest lintDebug` pass
- [ ] New behaviour has a unit test (pure logic goes in a small class, see docs/ARCHITECTURE.md)
- [ ] No IPs, UUIDs or links are logged (use `DiagnosticsLog`)
- [ ] `CHANGES.md` updated and `versionPatch` in `app/build.gradle.kts` bumped
- [ ] Anything touching the sing-box JSON or the TUN was checked against docs/DEVICE_TEST_CHECKLIST.md
