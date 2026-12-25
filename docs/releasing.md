# Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and describe the version in `CHANGELOG.md`.
2. Run every check and build: `./gradlew ktfmtCheck :core:test :app:lintDebug :app:assembleRelease`
3. Sign. The key and its password never enter the repository; without them, nobody can update an installed app.

   ```bash
   ~/Android/Sdk/build-tools/36.0.0/apksigner sign --ks ~/keys/margen.jks --out margen-VERSION.apk \
     app/build/outputs/apk/release/app-release-unsigned.apk
   ```

4. Install the signed APK over the previous version and open a book.
5. On GitHub, create a release with the tag `vVERSION`, attach the APK, and mark it as a pre-release while it is a beta.
