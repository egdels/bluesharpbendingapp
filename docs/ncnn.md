# NCNN (Basic Pitch chord engine)

The Basic Pitch chord engine ("Chord Engine (experimental)" in the settings) runs its neural
network with [NCNN](https://github.com/Tencent/ncnn). NCNN is **built from source** for every
platform, from the same sources and with the same reduced configuration; there is no prebuilt
binary and no Maven dependency. If the library cannot be loaded, the app keeps working and chord
detection falls back to the established ChordDetector.

Until December 2026 the engine used ONNX Runtime. NCNN replaced it because the library is much
smaller (Android: 8.1 MB instead of 19.8 MB for the four ABIs together, uncompressed), builds in
about a minute as part of the Gradle build instead of in a long separate step, needs no Java API
jar, and is the same code on Android and on the desktop.

## What is built

- Sources: git submodule `external/ncnn`, pinned to tag `20261020`
  (commit `7e36d25cb153092ba87a60530455c7376fedf452`, shallow).
- Configuration: `native/ncnn-bridge/ncnn_config.cmake`. Only the layer types the model uses
  (Input, BinaryOp, Concat, Convolution, Crop, Padding, Permute, Reduction, Slice, Split, UnaryOp)
  and the ones NCNN itself needs; CPU only, no Vulkan, single precision only.
- JNI bridge: `native/ncnn-bridge/ncnn_jni.cpp` (with `band_convolution.h`, see *Speed*), linked statically with NCNN into one shared
  library, `bluesharp_ncnn`. Java side: `de.schliweb.bluesharpbendingapp.utils.ncnn.NcnnNet` and
  `NcnnLibrary` in `:base`.
- Android: `android/app/ncnn.gradle` builds `libbluesharp_ncnn.so` for arm64-v8a, armeabi-v7a,
  x86 and x86_64 into `android/app/src/main/jniLibs/<abi>/` (not in git). It runs before every
  build of the app (`preBuild` depends on it) and is skipped when nothing it reads has changed.
- Desktop and tests: `gradle/ncnn-host.gradle` builds the library for the machine the build runs
  on (`:base:buildNcnnHost`, into `base/build/native-ncnn/`). The tests of `:base` load it from
  there; the desktop jar carries it as `native/<library file>` and unpacks it at the first use.
  The installers are built per operating system in CI, each with its own library.
- Model: `base/src/main/resources/basic_pitch/nmp.ncnn.param` and `nmp.ncnn.bin`, made by
  `tools/basic-pitch/export_ncnn.py` (see below).

## Building locally

Check out the sources once:

```bash
git submodule update --init --depth 1 external/ncnn
```

Desktop and tests need cmake and a C++ compiler: the Xcode command line tools and cmake on macOS,
`build-essential` and `cmake` on Linux, MSYS2 with `mingw-w64-x86_64-gcc`, `mingw-w64-x86_64-make`
and `mingw-w64-x86_64-cmake` on Windows (looked up in `C:\msys64`, `MSYS2_ROOT` or
`-Pmsys2.root=<dir>`, then on `PATH`). Any recent cmake will do here.

Android needs two Android SDK packages, the versions CI and F-Droid use:

```bash
sdkmanager "ndk;28.0.13004108" "cmake;3.31.6"
./gradlew :android:assembleDebug
```

The build refuses another cmake version, because the library would then differ from a release
build. `-PncnnAnyCmake` allows it for a build that need not match a release, and
`-PncnnCmake=<path>` names a cmake elsewhere.

## Reproducibility

F-Droid builds each release itself and publishes the developer-signed APK only if its own build is
byte-identical. `android/app/ncnn.gradle` therefore

- copies the sources to a fixed directory under the system's temp folder and maps the remaining
  paths away, so the result does not depend on where the repository lies;
- uses one generator (Unix Makefiles), no build id, no timestamps;
- strips the library once, with the NDK's own strip (Gradle's packaging strips nothing: see
  `doNotStrip` in `android/app/build.gradle`);
- pins the NDK (`ndkVersion` in `android/app/build.gradle`) and cmake (`ncnnCmakeVersion`).

Checked: two builds from scratch on one machine (macOS) give byte-identical libraries for all four
ABIs, and the libraries contain no path of the build machine. A build of the first release with
NCNN on macOS, from a copy of the tag in another folder, gives the same four libraries as the
release workflow's build on Linux, and every other file of the APK is the same too. **Not checked
so far:** F-Droid's own build. The release workflow prints the SHA-256 of the four libraries, to
compare with.

## CI

`.github/actions/setup-native-build` installs what the Gradle build needs: cmake and a compiler
for the host, and with `android: 'true'` the pinned NDK and cmake. The workflows check out the
repository with `submodules: true`. Nothing is cached: the Android libraries take a few minutes.

## F-Droid recipe (fdroiddata)

The recipe (`fdroiddata/metadata/de.schliweb.bluesharpbendingapp.yml`) is a reproducible build
with `Binaries:` and `AllowedAPKSigningKeys`. Proposed build entry for the first version with
NCNN; keep the rest of the recipe as it is:

```yaml
  - versionName: <version>
    versionCode: <versionCode>
    commit: <commit of the tag>
    subdir: android/app
    submodules: true
    sudo:
      - apt-get update
      - apt-get install -y make
    gradle:
      - yes
    rm:
      - npm
      - desktop
      - webapp
      - package.json
      - external/ncnn/examples
    prebuild: sdkmanager 'cmake;3.31.6'
    scanignore:
      - base/src/main/resources/basic_pitch
    ndk: 28.0.13004108
```

Compared with a recipe for ONNX Runtime this drops the long timeout, the Python and zip tools,
the `scanignore`/`scandelete` entries for the ONNX Runtime sources and the separate `build` step:
the libraries are built by Gradle itself.

What the entry is for:

- **cmake.** `sdkmanager` installs the pinned version into the SDK; the build takes
  `$ANDROID_HOME/cmake/3.31.6` from there and stops at any other version.
- **`rm: external/ncnn/examples`.** The folder holds two model files the scanner objects to. The
  build reads only `CMakeLists.txt`, `cmake/` and `src/` of NCNN.
- **`scanignore`.** The model of this app (`nmp.ncnn.bin`) is a binary file too; it is data, made
  from the sources as described above.

Not checked on F-Droid's build server. If the scanner reports an unused `scanignore` path there,
drop those lines; if it objects to more files under `external/ncnn`, add them to `rm`.

## Speed

One model window (2 s of audio at 22050 Hz), median, measured with a command-line program on the
device, before the band convolution described below:

| | ONNX Runtime | NCNN |
|---|---|---|
| Entry-level phone (2 fast + 6 slow cores), 1 thread | 149 ms | 104 ms |
| The same phone, 2 threads | 83 ms | 90 ms |
| The same phone, runtime's default (all cores) / 4 threads | 80 ms | 115 ms |
| Apple M (desktop), 1 thread | 18 ms | 20 ms |

Per core NCNN is the faster one, but it gained little from a second thread: it distributes a
convolution over threads by output channels, on arm64 in groups of eight, so a convolution with
eight output channels or fewer runs on one thread whatever the thread count. In this network
those are the largest one (3x39, 8 to 8 channels, almost half of the time), the low-pass filters
of the constant-Q transform and the convolutions with one output channel.

**Band convolution.** `native/ncnn-bridge/band_convolution.h` therefore takes the place of NCNN's
convolution in the network when more than one thread is used (Android only; it needs OpenMP). It
pads the input as NCNN would, cuts the output of such a layer into one band per thread and lets
NCNN's own convolution compute each band. The results are the same bit for bit; 3x3 convolutions
are left to NCNN, because its Winograd code works in tiles and bands would change the last digit
there. Measured in the app's process on the same phone (`BasicPitchOnDeviceTest`, which also
checks the equality), one window through `NcnnBasicPitchModelRunner`:

| Threads | without bands | with bands |
|---|---|---|
| 1 | 124 ms | 127 ms (not used) |
| 2 | 114 ms | 80 ms |
| 3 | 160 ms | 177 ms |
| 4 | 180 ms | 160 ms |

These times include the Java side and are not comparable with the table above; ONNX Runtime was
not measured this way. `NcnnBasicPitchModelRunner.defaultThreads()` is two threads at most: more
make it slower on phones with two fast cores. The desktop library is built without OpenMP and
always uses one thread.

On Android the bridge also switches off NCNN's convolution through a matrix product
(`use_sgemm_convolution`), which is slower there for this network (116 ms instead of 104 ms on
one thread) and faster on the desktop.

## One thread for all calls

The OpenMP runtime of the NDK aborts the process when a library that uses it is called again
after the last thread that called it has ended. The app starts and ends its audio threads with
the microphone, so `NcnnNet` runs every native call on one thread of its own that lives as long
as the process (`NcnnBasicPitchModelRunnerTest` and `BasicPitchOnDeviceTest` cover this).

## The model

`tools/basic-pitch/export_ncnn.py` makes the two model files from `nmp.onnx` of Spotify
basic-pitch 0.4.0 (the script checks its SHA-256). NCNN's converter cannot read that file as it
is, so the script builds the network again in PyTorch with the weights of the file and converts
that with pnnx; its header describes the differences. With torch 2.14.1 and pnnx 20261020 the
output is byte-identical from run to run and identical to the files in the repository.

`--verify` compares the result with the original (run with ONNX Runtime) on seven signals: the
largest difference of an output value is 1.2e-3 on a scale from 0 to 1, and no value changes
sides at the threshold 0.5. In the app's benchmark (`./gradlew :base:pitchBenchmark`) all Basic
Pitch rows are the same as with ONNX Runtime.

## Updating NCNN

1. Move the submodule to the new tag and commit it.
2. Check `native/ncnn-bridge/ncnn_config.cmake` against the new version's layer list.
3. Run `./gradlew :base:test :base:pitchBenchmark` and compare the Basic Pitch rows of the report.
4. Copy `external/ncnn/LICENSE.txt` to `third_party_licenses/ncnn/LICENSE.txt` and adjust the tag
   in `NOTICE` and in this file.
5. Run the on-device test on a phone (`BasicPitchOnDeviceTest`).

## Licence texts

The app packages `third_party_licenses/ncnn/LICENSE.txt` as an asset (About > Open-source
licenses) and `NOTICE` names the NCNN version. The file is a copy of `LICENSE.txt` of the
submodule; it also holds the notices of the third-party code contained in NCNN.
