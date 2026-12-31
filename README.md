# Bluesharp Bending App

**Bluesharp Bending App** is a software tool designed to help beginners learn to bend notes on a harmonica by visualizing the notes being played.

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
     alt="Get it on F-Droid"
     height="80">](https://f-droid.org/packages/de.schliweb.bluesharpbendingapp/)
[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png"
     alt="Get it on Google Play"
     height="80">](https://play.google.com/store/apps/details?id=de.schliweb.bluesharpbendingapp)

[![Downloads last month](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fgithub.com%2Fkitswas%2Ffdroid-metrics-dashboard%2Fraw%2Frefs%2Fheads%2Fmain%2Fprocessed%2Fmonthly%2Fde.schliweb.bluesharpbendingapp.json&query=%24.total_downloads&logo=fdroid&label=Downloads%20last%20month)](https://f-droid.org/packages/de.schliweb.bluesharpbendingapp/)
[![Downloads (all time)](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fgithub.com%2Fkitswas%2Ffdroid-metrics-dashboard%2Fraw%2Frefs%2Fheads%2Fmain%2Fprocessed%2Ftotal%2Fde.schliweb.bluesharpbendingapp.json&query=%24.total_downloads&logo=fdroid&label=Downloads%20(all%20time))](https://f-droid.org/packages/de.schliweb.bluesharpbendingapp/)

Or download the latest APK from the [Releases Section](https://github.com/egdels/bluesharpbendingapp/releases/latest).

---

## 🎥 Live Demo

See how **Let's Bend** detects and visualizes bent notes in real time:

![Let's Bend – Demo](webapp/src/main/resources/static/images/letsbend_demo_short.gif)

---

## Project Goal

The main goals of the Bluesharp Bending App are:

- **Learn Note Bending**: Create a user-friendly application that helps beginners practice and master bending notes on the harmonica.
- **Scale Training**: Provide an effective tool for scale training to improve musical knowledge and harmonica technique.
- **Multi-Platform Support**: Make the app available on all common operating systems (*macOS*, *Debian Linux*, *Windows*, and *Android*).
- **Scalable UI**: Ensure a scalable application window for flexible use, allowing users to practice comfortably even while multitasking or using devices with different screen sizes.
- **Support for Different Tunings and Keys**: Include support for all harmonica keys and the most common special tunings.

---

## Versions Overview

The Bluesharp Bending App includes two main versions:

**Desktop Version**:

  - Supported operating systems: *macOS*, *Debian Linux*, *Windows*.

**Android Version**:

  - Developed specifically for mobile devices.

---

## Project Structure

The project is divided into several subprojects to keep development modular and maintainable. Below is an overview:

### 1. **Base** ([base](base))

- A shared **Gradle** project for both the desktop and Android versions.
- Developed using the **Model-View-Controller (MVC)** pattern.
- Contains all platform-independent components of the application.

### 2. **Desktop** ([desktop](desktop))

- **Gradle** project for the desktop version (macOS, Debian, Windows).
- Uses the standard classes from `javax.sound.sampled.*` to access the microphone.
- Microphone data is not persisted; instead, the following is computed in real-time:
  - Frequency,
  - Volume.
- The interface is one JavaFX window, built in code from plain JavaFX parts, with no further libraries (see [docs/desktop-ui.md](docs/desktop-ui.md)).

### 3. **Android** ([android](android))

- **Gradle** project developed for Android.
- Leverages the [MediaRecorder](https://developer.android.com/reference/android/media/MediaRecorder) standard library for microphone access.
- Similar to the desktop version, the audio stream is analyzed in real-time for frequency determination without persisting the data.

### 4. **WebApp** ([webapp](webapp))

- A **Spring Boot**-based responsive website accompanying the app.
- Key functionalities:
    - Hosting the required privacy policy for the Android app.
    - Language switching based on the `AcceptHeaderLocaleResolver`.
    - Automatically displays content in *English* or *German* based on browser settings.
    - **WebVersion**: Includes a web-based version of the application, allowing users to practice bending notes on harmonicas directly in their browser without requiring any installation. This version features:
        - Real-time microphone access for frequency detection.
        - Temporary analysis of audio data without storing it, ensuring privacy.
        - Support for understanding and improving note bending techniques.

### 5. **NPM Package** ([npm](npm))

- A JavaScript package published on [npm](https://www.npmjs.com/package/bluesharp-pitch-detection) as `bluesharp-pitch-detection`.
- Provides high-accuracy pitch detection algorithms for musical applications, with a focus on harmonica and other instruments.
- Key features:
    - Multiple pitch detection algorithms:
        - **YIN**: Excellent for vocal and monophonic instrument detection
        - **MPM**: Modified Phase Matching for improved accuracy
        - **FFT**: Fast Fourier Transform-based detection
        - **Hybrid**: Combines multiple algorithms for optimal results
    - Chord detection capabilities
    - Note utilities for frequency-to-note conversion
    - Web Audio API integration with AudioWorklet support
    - Optimized for real-time applications
- Used by the web version of the application and can be integrated into other web-based music applications.
- Automatically published to npm after successful releases via GitHub Actions workflow.

**Live Demos & Example Usage:**  
Try the pitch detection algorithms directly in your browser:

- [🎹 Online Examples (GitHub Pages)](https://egdels.github.io/bluesharpbendingapp/)
- [📖 Example Source Code](https://github.com/egdels/bluesharpbendingapp/tree/master/docs)

---

## The Help and the Privacy Policy

The help of the app and the privacy policy of the apps are written once, in the folder
[help](help): `HELP.md` and `PRIVACY.md` in English, `HELP.<language>.md` and
`PRIVACY.<language>.md` for the other languages. The desktop app, the Android app and the website
take these files when they are built and show them with their own parts, so there is no second
copy to keep in step. See [docs/help.md](docs/help.md).

---

## Build Instructions

The build process for the desktop variants no longer requires platform-specific Maven projects or `jpackage` configurations. Instead, Gradle is now used to provide a unified and simplified build configuration for all platforms.

### General Build Instructions

1. Install JDK 17 or higher on your system.
2. Clone the repository and navigate to the project directory.

   ```bash
   git clone <repository-url>
   cd <repository-name>
   git submodule update --init --depth 1 external/ncnn
   ```

   The submodule holds the sources of [NCNN](https://github.com/Tencent/ncnn), the library that
   runs the neural network of the Basic Pitch chord engine. The build compiles it, so it needs
   `cmake` and a C++ compiler; the Android app also needs the Android SDK packages
   `ndk;28.0.13004108` and `cmake;3.31.6`. Details: [docs/ncnn.md](docs/ncnn.md).

3. Build the project using Gradle:

   ```bash
   gradle clean build
   ```

The build artifacts will be found in the `build` directories of the respective subprojects.

---

### Building Platform-Specific Installation Files

The creation of operating system-specific installation files (e.g., `deb`, `.dmg`, or `.msi`) for the desktop variant is now handled using **Gradle** and integrated build tools. Below are instructions for each platform:

#### **Debian Linux**

To create a `.deb` package for Debian-based systems:

1. Ensure that a JDK (version 17 or higher) and Gradle are installed on your system.
2. Install `debhelper` and other required tools (if not already installed):

   ```bash
   sudo apt-get install -y debhelper dpkg
   ```

3. Run the following Gradle task to generate the `.deb` package:

   ```bash
   gradle jpackage
   ```

4. The resulting `.deb` file will be located in the `/desktop/build/jpackage/` directory.

---

#### **Windows**

To create a `.msi` package for Windows:

1. Install the **WiX Toolset Version 3**. You can download it here:  
   [WiX Toolset Download Page](https://github.com/wixtoolset/wix3/releases).

2. Ensure the WiX binaries (e.g., `candle.exe` and `light.exe`) are added to your system's `PATH`.

3. Run the following Gradle task to generate the `.msi` package:

   ```bash
   gradle jpackage
   ```

4. The resulting `.msi` file will be located in the `/desktop/build/jpackage/` directory.

---

#### **macOS**

To create a `.dmg` package for macOS:

1. Ensure you are using a machine with macOS and the necessary developer tools installed.
2. Add a valid Developer ID Certificate for signing the package. If the app is unsigned, macOS **Gatekeeper** may block the installation.
3. Run the following Gradle task to generate the `.dmg` package:

   ```bash
   gradle jpackage
   ```

4. The resulting `.dmg` file will be located in the `/desktop/build/jpackage/` directory.

---

### Notes:

- **Cross-Platform Builds**: Platform-specific builds must be executed on the respective operating system (e.g., `.dmg` on macOS, `.msi` on Windows). Cross-compilation for different platforms is not supported.
- All Gradle tasks apply the same project structure and configurations, ensuring consistency across platforms.

---

## Contribution Guidelines

Contributions to this project are welcome! Follow these steps to contribute:

1. Fork the repository.
2. Create a new branch for your changes.
3. Follow the [Development Guidelines](docs/development-guidelines.md) for code style, documentation, and testing requirements.
4. Submit a **Pull Request** with a clear description of your changes.

---

## ⭐ Support the Project

If you find this app helpful, please consider giving it a ⭐ on GitHub – it helps others discover it too!

[![GitHub stars](https://img.shields.io/github/stars/egdels/bluesharpbendingapp?style=social)](https://github.com/egdels/bluesharpbendingapp)

---

## ❤️ Support this project
**Bluesharp Bending App** is free and open source.
If you find it useful, please consider supporting development:

[![Ko-fi](https://img.shields.io/badge/Buy%20me%20a%20coffee-Ko--fi-orange)](https://ko-fi.com/egdels)
[![PayPal](https://img.shields.io/badge/Donate-PayPal-blue)](https://www.paypal.com/paypalme/egdels)

---

## License

This project is licensed under the **MIT License**. See [LICENSE](LICENSE) for details.

---

## Contact

For questions or feedback:

- **Website**: [letsbend.de](https://www.letsbend.de)
- **Support Email**: *christian.kierdorf@letsbend.de*

---
