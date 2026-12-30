# Release Process

A release is made by pushing a version tag. GitHub Actions builds, signs and publishes the Android
app and the desktop installers for that tag; there are no Fastlane lanes (the `fastlane/` folder
only holds the store metadata and changelogs).

## Steps

1. **Version.** Set the new version in both places; they must agree with the tag, otherwise the
   release workflow stops:
   - `build.gradle`: `version = 'X.Y.Z'`
   - `android/app/build.gradle`: `versionCode = X*10000 + Y*100 + Z` (3.9.0 -> 30900)
2. **Changelogs.** Add `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` for every
   locale (en-US, de-DE, es-ES, fr-FR, ja-JP, zh-CN).
3. **ONNX Runtime.** If the ONNX Runtime submodule was updated, follow
   `docs/onnxruntime-android.md` (version in the build script, licence texts in
   `third_party_licenses/onnxruntime/`, F-Droid recipe).
4. **Commit and push** to `master`, wait for the *Code Quality* and *Build on Push* workflows.
5. **Tag.** `git tag vX.Y.Z && git push origin vX.Y.Z`. Only tags of the form `vX.Y.Z` start a
   release; there are no suffixes such as `-rc1`.

## What the tag starts

- **`android-release.yml`** checks that the tag matches the version in the repository, builds the
  ONNX Runtime libraries (or takes them from the cache and verifies them), builds the signed APK
  and AAB and attaches them with their SHA-256 checksums to the GitHub release. The tagged source
  is built unchanged: F-Droid builds the same tag and compares its APK with this one
  (reproducible build).
- **`jpackage-release.yml`** builds the desktop installers and attaches them to the same release.

The release signing key is used only by `android-release.yml`. Builds on push are unsigned.

## After the release

- Google Play is not updated by these workflows; the AAB attached to the release is the bundle
  for it.
- F-Droid picks up the tag on its own. If the build recipe has to change (for example for a new
  ONNX Runtime version), update it in fdroiddata.

## Troubleshooting

- *Tag does not match version*: the tag was pushed before the version bump was committed. Delete
  the tag, fix the version, tag again.
- *ONNX Runtime library missing*: the build or the cache did not produce all libraries; re-run the
  workflow. A release without them would ship without Basic Pitch and would not match the F-Droid
  build.
