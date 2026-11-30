# Viewpie Android build

Initial APK build requested by the project owner.

CI workflow: Android CI (`.github/workflows/android.yml`).

Build command: `gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug`.

The debug APK is uploaded as a workflow artifact.
