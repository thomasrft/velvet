# Contributing to Velvet

Thanks for your interest in contributing to **Velvet**!

## Development Setup
1. Install **JDK 17** and **Android SDK (Compile SDK 35)**.
2. Copy or configure `local.properties` at the repository root with `sdk.dir=/path/to/Android/sdk`.
3. Run the unit tests before and after your changes:
   ```bash
   ./gradlew :composeApp:desktopTest :composeApp:testDebugUnitTest --no-daemon
   ```
4. Verify both targets build cleanly:
   ```bash
   ./gradlew :composeApp:assembleRelease :composeApp:createDistributable --no-daemon
   ```

## Guidelines
- Keep business logic inside `composeApp/src/jvmCommonMain` whenever possible so Android TV, Android Mobile, and Desktop stay in sync.
- Guard all TV interactions against D-pad focus traps (`isFocusable = false` on non-interactive views such as background `WebView`s, and clean `FocusRequester` handling).
- Never commit personal credentials, keystores (`*.jks`, `*.keystore`), or `local.properties`.
