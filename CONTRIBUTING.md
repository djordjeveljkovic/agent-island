# Contributing

Start with the [build instructions](README.md#build). Use a separate test profile and synthetic task data.

Run these checks before submitting a change.

```sh
python3 -m unittest discover -s bridge
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

For layout changes include screen resolution, display density, Android version, the reported cutout shape and a screenshot with synthetic tasks. Test a centered hole, a side cutout, a wide cutout and a display without a cutout. Confirm that the visual indicator does not widen the tap target and that screen edges remain usable.

For transport changes cover invalid credentials, certificate mismatches and reconnection. Never commit keys, private device IDs, user databases, APKs or real task data. See [SECURITY.md](SECURITY.md) for private reports.
