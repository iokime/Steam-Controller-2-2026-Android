# Steam Controller 2 (2026) Android

![PadOrbit for the 2026 Steam Controller](store/feature-1024x500.png)

**PadOrbit** is an independent Android utility for the 2026 Steam Controller. It displays Bluetooth input, explains controller shortcuts and can use Android’s own wireless debugging feature to create a virtual Xbox 360 layout gamepad. It runs in a single APK without root or a companion app.

[Download the signed beta APK](https://github.com/iokime/Steam-Controller-2-2026-Android/releases/download/v1.0.0-beta1/PadOrbit-1.0.0-beta1.apk) · [Instrukcja po polsku](docs/PL.md) · [Release notes](https://github.com/iokime/Steam-Controller-2-2026-Android/releases/tag/v1.0.0-beta1) · [Report an issue](https://github.com/iokime/Steam-Controller-2-2026-Android/issues/new/choose) · [Privacy](PRIVACY.md)

## App tour

| Front | Rear controls | Dead zones | Shortcuts |
| --- | --- | --- | --- |
| ![Front input monitor](store/en-US/phone/01-pad.png) | ![L4, L5, R4 and R5 layout](store/en-US/phone/02-back.png) | ![Raw and corrected values](store/en-US/phone/03-zones.png) | ![Pairing chord](store/en-US/phone/04-guide.png) |

These are Compose screens rendered by the Android UI tests. The graph uses the interactive preview. [Polish screens](store/pl-PL/phone) · [Artwork and generation details](docs/artwork.md)

- **Controller** shows front and back views, sticks, triggers, contact points and button presses. In Xbox mode you can map L4, L5, R4 and R5 separately. Use the right trackpad as a mouse and the left to scroll. Right pad click is primary, left pad click is secondary. Adjust speed or turn the mouse off if your firmware already sends pointer events.
- **Zones** has independent inner, outer and anti-dead zone settings for both sticks and both triggers. Increase the inner setting just enough to stop drift. Use anti-dead zone if a game ignores early input, or increase the outer setting to reach full travel earlier. Start at zero. Drag the demo graph without a controller. The live graph shows the correction applied to virtual Xbox output.
- **Shortcuts** contains 12 hardware instructions, 21 default desktop Steam Input actions and an LED guide. Search by key or action, then tap a card to reveal the relevant controls. Desktop actions require the appropriate Steam profile. Selecting an illustration never sends keystrokes.
- **Support** includes public bug reports, offline privacy information and library notices. The GitHub build also offers [Buy Me a Coffee](https://buymeacoffee.com/iokime). Contributions unlock no features.

## Connect a controller

Requires Android 12 or later on arm64-v8a or x86_64 with Bluetooth LE. The UI is available in English and Polish. A controller already paired to Android can remain paired. Stop any previous controller bridge and turn off its automatic startup to avoid competing sessions. PadOrbit has its own app storage, settings and ADB identity.

1. For a new Bluetooth pairing, power the controller off. Hold **B + R1 + Steam** for about five seconds until the second chime and double blue flashes, then select it in Android Bluetooth settings. A second slot uses **B + L1 + Steam** on compatible firmware.
2. Allow Nearby devices in Controller, select your paired pad and choose **Test Bluetooth**. Check button highlights. Notifications provide a way to stop the session. This local test does not register a system gamepad.
3. For use in other apps, stop the test. On a trusted Wi-Fi network use a profile that permits Developer options and enable **Wireless debugging**. Open the pairing code dialog side by side with PadOrbit. Enter its six digits and choose **Pair PadOrbit**. Port discovery is automatic. When entering a port manually use only the number after the colon. The code dialog supplies the pairing port. The main Wireless debugging page supplies the connection port.
4. Choose **Start Xbox pad**. Wait for Android detection. Press A and move a stick in the Android preview, then open a compatible game or [HardwareTester](https://hardwaretester.com/gamepad) and press A again while the page is active.
5. Optionally select **Start Xbox automatically** for future Bluetooth connections. Android may require tapping a notification, particularly after a reboot or network change. Stop ends the current session. Turn off the switch to prevent future sessions.

**Wireless debugging gives broad shell access.** Keep pairing codes private. This app restricts its ADB connections to the same device. To revoke access, stop the session, forget PadOrbit in Wireless debugging and disable debugging. The shortcut guide and Bluetooth monitor work without ADB. Restricted profiles, device firmware, background service limits and individual games can prevent virtual controller support.

## Build

Use JDK 17, Android SDK Platform 36 and Build Tools 35.0.0. Set ANDROID_HOME or configure sdk.dir in local.properties. Use gradlew.bat on Windows.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease
./gradlew :app:assembleRelease -Pdistribution=github
```

For signed builds supply PADORBIT_KEYSTORE and PADORBIT_STORE_PASSWORD in the build environment. The default alias is upload. Override with PADORBIT_ALIAS and optionally PADORBIT_KEY_PASSWORD. Keep credentials and keystores outside the source tree. Without credentials release outputs are unsigned. The default build omits external tipping. Only the GitHub configuration enables it. Both channels use `io.github.iokime.padorbit`. Switching between signing certificates can require a fresh installation.

The tests cover parsing, mapping, trackpad motion, automatic connection decisions, calibration, permissions and both UI languages. Run the tests without the GitHub property to regenerate Play previews under app/build/rendered. Physical controller behavior still requires device testing.

[Technical notes and credits](docs/technical.md) · [Google Play checklist](docs/GOOGLE_PLAY.md) · [Third-party notices](app/src/main/assets/controller-notices/components.txt)

PadOrbit is maintained by iokime. It is not affiliated with or endorsed by Valve, Microsoft or Google. Product names belong to their respective owners.
