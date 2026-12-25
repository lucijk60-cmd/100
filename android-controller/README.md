# FlightGear Remote for Android

A separate Android companion controller for FlightGear desktop. This is not an Android port of the simulator. The app sends FlightGear property commands over TCP to the Telnet property server on your local network.

## Build the APK

The GitHub Actions workflow **Android Companion APK** builds a debug APK on pushes to `next` when this project or its workflow changes, on pull requests, and on manual dispatch. Download the `flightgear-remote-debug-apk` artifact from the completed Actions run. The APK is at `app/build/outputs/apk/debug/app-debug.apk` inside the project build output.

To build locally with JDK 17, Android SDK platform 35 and Gradle 8.9 installed:

```sh
cd android-controller
gradle testDebugUnitTest lintDebug assembleDebug
```

## Connect to FlightGear

1. Connect the Android phone and the FlightGear computer to the same trusted LAN/Wi-Fi.
2. Start FlightGear with the property server enabled. For a 60 Hz server on port 5401, for example:

   ```sh
   fgfs --telnet=socket,bi,60,,5401,tcp
   ```

   If your FlightGear launch already has other options, add the `--telnet=...` option to that command. Check the console output if the port is already in use.
3. Find the FlightGear computer's private LAN address (for example, `192.168.1.42`). Enter it in the app with port `5401`, then tap **CONNECT**.
4. Use the on-screen pad for aileron and elevator. The rudder slider controls yaw/ground steering, and the throttle slider controls engine 0 from idle to full.

The app sends four current control values ten times per second. For a multiengine aircraft, throttle is currently sent only to `/controls/engines/engine[0]/throttle`.

## Security and operating notes

FlightGear's Telnet property server has **no authentication or encryption** and exposes property-tree access. It is suitable only on a trusted, private network. Do not configure router port forwarding, expose it to the public internet, or use it on an untrusted/public Wi-Fi network. A firewall can restrict the listening port to the trusted local network.

This is an MVP controller, not a certified flight-control system. Test first with the aircraft safely parked or in a controlled simulator session. Check the control directions and aircraft response before flight; joystick up maps to positive elevator. Keep the desktop controls and an independent way to regain control available. The app requires Android 8.0 (API 26) or newer.
