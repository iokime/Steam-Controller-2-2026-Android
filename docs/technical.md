# Implementation and test notes

[Controller sources](../app/src/main/java/io/github/iokime/padorbit/controller/) · [Tests](../app/src/test/java/io/github/iokime/padorbit/) · [Bundled notices](../app/src/main/assets/controller-notices/components.txt)

## Input path

The foreground service connects to a controller already paired by Android. The Ibex parser ignores short status frames and converts little-endian trigger, stick and touch coordinates. The live preview and calibration page see raw reports. The optional Xbox encoder receives calibrated reports with rear-button bindings combined before diffing. Multiple sources can hold the same button without cancelling each other. The trackpad mouse has a separate bounded stream. It clears relative motion on a new contact.

Each axis group has an inner threshold i, outer threshold o and compensation b as fractions. For radius r at or below i the output is zero. At or above 1 − o the normalized output is one. Between these points the output is b + (1 − b) × (r − i) / (1 − o − i). Sticks preserve direction and original corners outside the unit circle. Triggers are quantized to 0–255. All settings default to zero.

## Privileges

No AccessibilityService, screen capture, overlays, package inventory, contacts, phone state or external storage. The manifest explicitly removes historic implicit permissions introduced by library metadata. The permission test checks the Android platform permission set. AndroidX also declares an app-specific signature permission for receivers.

Nearby devices grants access to the bonded Bluetooth list. Foreground service permissions maintain a user-selected connection. Notifications allow the session to be stopped. INTERNET is required for local discovery and ADB sockets. Discovery accepts ports for network interfaces belonging to this device. The client always pairs and connects via 127.0.0.1. Only a fixed system uinput invocation is opened. Session teardown closes its input stream. Android Keystore protects the key used to encrypt the local client identity. No remote command input or update service is included.

ADB is a powerful authorization. Use a trusted network, review every pairing request and revoke it when no longer needed. [Android wireless debugging](https://developer.android.com/tools/adb#wireless) · [Foreground services](https://developer.android.com/develop/background-work/services/fgs/service-types).

## References and limits

Hardware modes follow [Valve’s controller guide](https://help.steampowered.com/en/faqs/view/345E-F55E-E96C-E0CF) and [support article](https://help.steampowered.com/en/faqs/view/6AB9-3A71-ED45-3FB3). Desktop shortcuts reflect the default Steam Input chord layout. Profiles and firmware can change behavior. Protocol reference and button layout credit goes to [Kevin’s project](https://github.com/SonicDX12/SteamController-Android) under the [MIT notice](../app/src/main/assets/controller-notices/Valve-protocol-reference-MIT.txt). The third-party components retain their own licenses. The dependency list includes a link to the source of the unmodified SPAKE2 library. To test a replacement, substitute its Gradle dependency, rebuild and sign with your own test key.

Robolectric uses the host JVM provider for UI tests. It does not exercise Android native ADB pairing, Bluetooth hardware, vendor firmware or the kernel input stack. Verify those paths on devices before production.
