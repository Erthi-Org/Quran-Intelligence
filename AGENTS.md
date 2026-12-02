# Erthi Quran Intelligence

Work in `feature/android-mvp-foundation` until the repository owner approves integration. Preserve Quran display text exactly as sourced. Corpus, licensing, distribution and store release changes require owner approval. Keep search normalization confined to the derived index. Changes to counting or normalization rules require documentation, a rule version bump, and reproducible tests. Preserve bookmark and preference data across database changes. Add an explicit migration and schema test when the schema version first changes.

Run `./gradlew :core:test :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` before committing. Run the connected suite when a device is available. Record only observed evidence in `ACCEPTANCE.md` and keep `CHANGELOG.md` current. Keep Arabic RTL, supported font scales, and offline operation in scope. Verify the remote SHA after an authorized push. Use a draft PR when the official repository has a base branch.
