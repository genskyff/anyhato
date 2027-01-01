# Building and extending AnyHato

## Local development

Use Android Studio’s JBR 25, Android SDK Platform 37.1, and Build Tools 36.0.0. AnyHato requires Android 15 (API 35) or later and targets API 37.

Run the Gradle Wrapper from the repository root. On Windows, use `.\gradlew.bat` in place of `./gradlew`. The optional [mise configuration](../mise.toml) provides environment variables and task shortcuts.

```shell
./gradlew check :build-logic:check :app:assembleDebug
```

Use `./gradlew :app:installDebug` to install AnyHato Dev. For device tests, connect only a clean emulator and run `./gradlew :app:connectedDebugAndroidTest`.

AnyHato Dev (`dev.binwalker.anyhato.debug`) and AnyHato (`dev.binwalker.anyhato`) can coexist. Each has its own data and permissions. To prevent duplicate deliveries, the debug app stops handling SMS whenever the release app has permission to receive it, even if forwarding is paused there.

After dependency updates, run `mise run deps-lock` and review the lockfiles and `gradle/verification-metadata.xml`. When upgrading the Android Gradle plugin, check the AAPT2 artifacts for both Windows and Linux.

To prune unused versions, run `mise run deps-clean` in a Git checkout. It keeps all platform variants of active versions and replaces the checksum file only after a strict build passes in a temporary copy.

## Modules

| Module | Responsibility |
| --- | --- |
| `:app` | App entry point, registration, consent, permissions, settings, scheduling, and history |
| `:core` | Source and channel interfaces, routing, template rendering, delivery, and shared UI |
| `:source-sms` | SMS reception and assembly, SIM identification, filters, template variables, and history views |
| `:channel-telegram` | Bot setup, Telegram formatting, sending, and error handling |
| `:source-fake` and `:channel-fake` | Test implementations for exercising different combinations of sources and channels. Excluded from production builds |

The five libraries live under `modules/`. The SMS and Telegram modules each depend only on `:core` within the project. The `anyhato.android` plugin in `build-logic/` configures the SDK, Java, Compose, and dependency locking.

## Message delivery

The SMS receiver requires the broadcaster to hold `BROADCAST_SMS`. The source submits an event to `EventHost`. AnyHato checks forwarding status, consent, and permissions, then evaluates rules and deduplicates destinations by ID. Each destination selects a template for its source and channel type. The channel handles the final message format.

Message bodies stay in memory. AnyHato first schedules an expedited job. If the job cannot start promptly, the app tries a short-lived foreground service. Both paths share one delivery attempt with a 30-second deadline. If the process dies, the body is lost. The next database open marks unfinished deliveries as timed out.

## Adding a source or channel

1. Create an Android library under `modules/`, apply `anyhato.android`, and add a dependency on `:core`.
2. Implement `Source` for permissions, events, rules, variables, examples, and UI. Implement `Channel` for configuration, data disclosures, formatting, delivery, and error mapping. Declare the required components and permissions in the module’s manifest.
3. Include the module in `settings.gradle.kts`, add it to `app/build.gradle.kts`, and register its instance in `installed` in [Registry.kt](../app/src/main/java/dev/binwalker/anyhato/forward/Registry.kt). Keep IDs and serialization names stable.
4. Use [ModuleIntegrationTest](../app/src/androidTest/java/dev/binwalker/anyhato/ModuleIntegrationTest.kt) to check permissions, templates, and combinations with existing modules.

A `SourceListener` runs only while the process is alive. A source that needs Android to start the process must provide its own system entry point.

## Data compatibility

The first public release is the compatibility baseline. Keep the original fixture in [AppStoreTest](../app/src/androidTest/java/dev/binwalker/anyhato/data/AppStoreTest.kt) when changing a storage format. Test upgrades with existing settings, rules, templates, and history. Then install an update signed with the same key on an isolated device. Reject writes to unsupported versions and preserve the existing data.
