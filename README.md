# Bluetooth chat

A native Android Bluetooth Classic chat app written in Java. It uses RFCOMM sockets, so two Android phones can exchange text messages directly without internet, mobile data, Wi-Fi, or a central server.

## Included
- Nearby Bluetooth device discovery
- Paired-device list
- Temporary discoverability request
- Outgoing and incoming RFCOMM connections
- Two-way real-time text chat
- Connection status and basic error messages
- Android 12+ Bluetooth runtime permissions

## Build
1. Open this folder as an existing Android/Gradle project in Android Code Studio or Android Studio.
2. Use JDK 11 and Gradle 7.4.2.
3. Allow Gradle to download Android Gradle Plugin 7.3.1 and the Android SDK Platform 33 if needed.
4. Build and install the app on two physical Android phones.

The project uses Groovy Gradle files (`build.gradle`), not Kotlin DSL.

## How to use
1. Install and open the app on both phones.
2. Turn on Bluetooth and allow the requested permissions.
3. On phone A, tap **Make discoverable**.
4. On phone B, tap **Scan devices** and select phone A. If the phones are not paired, Android may ask you to confirm pairing.
5. The receiving phone's app must be open so its Bluetooth listener can accept the connection. If the connection does not complete, tap the device again.
6. Once connected, type a message and tap **Send**. Either phone can send.

## Notes
- This app is for Android-to-Android Bluetooth Classic chat. It is not an iPhone app.
- Bluetooth range, device compatibility, Android permission choices, and manufacturer battery restrictions can affect connections.
- Keep the app open while chatting. This starter version does not provide background service notifications, message history, file transfer, encryption, or group chat.


## Build an APK automatically (GitHub Actions)
This project includes `.github/workflows/build-apk.yml`.
1. Upload/push the extracted project to a GitHub repository (the default branch should be `main` or `master`).
2. Open the repository's **Actions** tab.
3. Select **Build Bluetooth Chat APK** and press **Run workflow** (or wait for the push build).
4. Open the completed workflow run, scroll to **Artifacts**, and download `Bluetooth-Chat-debug-apk`.
5. Extract the artifact ZIP to get `app-debug.apk`, then transfer it to your Android phone and install it. Android may ask you to allow installs from that file manager/browser.

This workflow creates a debug APK for testing, not a Play Store release-signed APK.
