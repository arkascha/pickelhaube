# Pickelhaube for iOS

The iOS app is the shared code (`shared/`, Kotlin Multiplatform with Compose Multiplatform) in a small
Swift shell (`iosApp/`). The screens, the TR-064 client, the settings – all of it is the same code as on
Android; what differs is in `shared/src/iosMain` (HTTP via NSURLSession, the Keychain, the contacts,
the Files app, …).

## Building

On a Mac with Xcode (16 or later) and a JDK (17 or later, e.g. `brew install --cask temurin`):

1. Open `iosApp/iosApp.xcodeproj` in Xcode.
2. Under *Signing & Capabilities*, choose your team – or set `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`.
   The bundle id (`BUNDLE_ID` there) must be one your team may use; change it for a build of your own.
3. Choose a simulator or your iPhone, and *Run*.

The build phase *Compile Kotlin Framework* runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode`,
which builds the shared code for the chosen target and puts its Compose resources (texts, mascot) into the
app. The first build downloads Gradle, the dependencies and the Kotlin/Native toolchain: it takes a while.
If Xcode does not find Java, set `JAVA_HOME` (e.g. in `~/.zshrc`, or in `gradle.properties` as
`org.gradle.java.home=…`).

From the command line: `./gradlew :shared:linkDebugFrameworkIosSimulatorArm64` builds the framework
alone; `./gradlew :shared:iosSimulatorArm64Test` would run tests on the simulator (there are none in
`commonTest` yet – the tests run on the JVM, see `shared/src/androidHostTest`).

On Linux the iOS targets are left out (so F-Droid and everyone else building the Android app need no
Kotlin/Native); `-Ppickelhaube.ios=true` adds them, to check that the iOS code compiles – it cannot be
linked there.

## What the iOS app does not do (yet)

- **The phone's own call list:** iOS lets no app read it.
- **Opening tel: links, "Call via FRITZ!Box" in the contacts, launcher shortcuts, quick settings tiles,
  home screen widgets:** iOS has no such hooks for a third-party dialer, or they need code of their own
  (widgets: WidgetKit, shortcuts: App Intents).
- **A language of the app's own:** iOS chooses it in *Settings › Pickelhaube › Language*; the flag in the
  app's settings leads there.
- **Numbers grouped as they are written:** Android has a phone number library built in, iOS none for
  apps – numbers are shown as they are stored.
- **The FRITZ!Box' gateway address:** iOS tells apps none; the app takes the first address of the
  Wi-Fi's network (`192.168.178.1` for a box with its usual settings) and asks `fritz.box` as well.

The version (`MARKETING_VERSION`) and build number (`CURRENT_PROJECT_VERSION`) in the Xcode project are
kept the same as the Android app's `versionName` and `versionCode` – the "What's new" notes go by the latter.
