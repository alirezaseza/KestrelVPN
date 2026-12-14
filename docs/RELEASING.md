# Releasing

1. `python3 scripts/preflight.py && python3 scripts/check_i18n.py` - both must be clean.
2. Bump `versionPatch` (`app/build.gradle.kts`) and add the `## vNN` entry to `CHANGES.md`.
3. Push; CI must be green: static checks, unit tests, lint, debug APK **and** the minified release build.
4. Download the `apk-release` artifact (signed when the `RELEASE_*` secrets are set) and run `docs/DEVICE_TEST_CHECKLIST.md` on Android 8, 11 and 14+, Wi-Fi and two mobile operators.
5. Pin `SINGBOX_COMMIT` / `LIBBOX_SHA256` in `scripts/build-libbox.sh` after a verified libbox build.
6. Play Console: VPN service and foreground-service (special use) declarations, data-safety form (no data collected), 16 KB page-size compatibility for native libs.
7. Tag the commit `vNN` and attach the signed APK.

## Signing
Never commit `keystore.properties` or a keystore. Locally copy `keystore.properties.example`; in CI use the `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` secrets.
