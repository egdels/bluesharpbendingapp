# Release Process

A release is made by pushing a version tag. GitHub Actions builds, signs and publishes the Android
app and the desktop installers for that tag; there are no Fastlane lanes (the `fastlane/` folder
only holds the store metadata and changelogs).

## Steps

1. **Version.** Set the new version in both places; they must agree with the tag, otherwise the
   release workflow stops:
   - `build.gradle`: `version = 'X.Y.Z'`
   - `android/app/build.gradle`: `versionCode = X*10000 + Y*100 + Z` (4.0.0 -> 40000)
2. **Changelogs.** Add `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` for every
   locale (en-US, de-DE, es-ES, fr-FR, ja-JP, zh-CN).
3. **NCNN.** If the NCNN submodule, the NDK or the cmake version was changed, follow
   `docs/ncnn.md` (licence text in `third_party_licenses/ncnn/`, version in `NOTICE`, F-Droid
   recipe).
4. **Commit and push** to `master`, wait for the *Code Quality* and *Build on Push* workflows.
5. **Tag.** `git tag vX.Y.Z && git push origin vX.Y.Z`. Only tags of the form `vX.Y.Z` start a
   release; there are no suffixes such as `-rc1`.

## Release candidate

To try what a release would hand out before it is one, start the workflow *Release Candidate*
by hand (Actions, "Run workflow", with the number of the candidate) after step 4. It builds the
same files as a release, the Android app signed with the release key, and attaches them to a
GitHub pre-release tagged `rc-X.Y.Z-N`.

- Such a tag is not of the form `vX.Y.Z`: F-Droid does not build it.
- A pre-release is not the "latest release" the apps look at, so nobody is told of a new version.
- The files carry the version `X.Y.Z` and its version code, like the release that follows. A
  candidate that is installed is therefore not replaced by the release on its own; install the
  release over it by hand.
- Pre-release and tag can be deleted when the release is out.

## What the tag starts

- **`android-release.yml`** checks that the tag matches the version in the repository, builds the
  NCNN libraries for all four ABIs as part of the Gradle build, builds the signed APK and AAB and attaches them with their SHA-256 checksums to the GitHub release. The tagged source
  is built unchanged: F-Droid builds the same tag and compares its APK with this one
  (reproducible build).
- **`jpackage-release.yml`** builds the desktop installers and attaches them to the same release.

The release signing key is used only by `android-release.yml`. Builds on push are unsigned.

## After the release

- Google Play is not updated by these workflows; the AAB attached to the release is the bundle
  for it.
- F-Droid picks up the tag on its own. If the build recipe has to change (for example for a new
  NDK or cmake version), update it in fdroiddata.

## Troubleshooting

- *Tag does not match version*: the tag was pushed before the version bump was committed. Delete
  the tag, fix the version, tag again.
- *NCNN: cmake is ..., releases are built with ...*: the build found another cmake than the
  pinned one and stops, because the library would not match the F-Droid build. Install the Android
  SDK package `cmake;3.31.6` (CI: `.github/actions/setup-native-build`).
- *external/ncnn is empty*: the repository was checked out without submodules
  (`git submodule update --init --depth 1 external/ncnn`).
