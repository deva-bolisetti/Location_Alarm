# Location Alarm

Location Alarm alerts you when you arrive at or leave a place. Pick a spot on the map, set a radius, and choose sound, vibration or both. The trip screen shows the straight-line distance to the edge of the area.

**[Download Location Alarm v1.0.1 for Android (APK)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v1.0.1/Location-Alarm-v1.0.1.apk)** · [Release notes](https://github.com/deva-bolisetti/Location_Alarm/releases/tag/v1.0.1)

## What’s new in v1.0.1

- The main Settings screen now has a **back arrow** in the top-left corner. Tap it to return to your trip without scrolling down to **Done**.
- In **Alarm tone** and **Alarm display**, the arrow returns to Settings without saving pending changes. Tap **Save** to keep your selection. Appearance changes still apply immediately.

## Mist features introduced in v1.0.0

- **Mist design** brings a charcoal and sage palette, translucent panels and a new location bell icon. Choose **System**, **Light** or **Dark** under **Settings → Appearance**.
- **Map-first trip setup** lets you drop a pin on the home screen and see its alarm boundary. Open the full map to search or enter coordinates.
- **Precise alarm radius** offers 50 m, 100 m, 500 m, 1 km and 2 km shortcuts. The slider moves in 50 m steps up to 1 km and larger steps up to 50 km. Tap the number to enter any whole metre value from 50 to 50,000.
- **Alarm tones** let you preview the phone default, Soft chime, Clear bell, Pulse and Bright signal. Save one tone for all trips.
- **Compact settings** put the four alarm display modes behind one row and show battery optimization, full-screen access and notification status.

## See Location Alarm in action

Follow a simulated trip to Cubbon Park in **v1.0.0**. This 43-second walkthrough uses Redmi screen captures, captions and tap highlights.

[![Location Alarm v1.0.0 walkthrough showing a 100 m arrival alert, alarm tones, dark mode and dismissal](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v1.0.0/Location-Alarm-v1.0.0-demo.gif)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v1.0.0/Location-Alarm-v1.0.0-walkthrough.mp4)

[Download the captioned walkthrough (MP4, 2.4 MB)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v1.0.0/Location-Alarm-v1.0.0-walkthrough.mp4)

- **0:00** Choose Cubbon Park from Saved places and set a 100 m arrival radius.
- **0:12** Select Soft chime and switch to dark mode.
- **0:25** Start the trip and watch the distance to the boundary decrease.
- **0:37** Dismiss the arrival alarm.

[Earlier walkthrough of multiple alerts (v0.2.0)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0-walkthrough.mp4)

## Install

Location Alarm requires Android 8 or later. Use the signed APK from the [v1.0.1 release](https://github.com/deva-bolisetti/Location_Alarm/releases/tag/v1.0.1). The repository root still contains the older v0.2.3 APK. Open the downloaded APK on your phone. To keep your saved places and preferences when updating, finish any active trips and install the signed APK over the existing app.

## Take a trip

1. Tap the home map to drop a pin, or tap **Choose destination** to open the full map. For a new trip the full map asks for location access and selects your current position when available. Reopening an existing destination keeps its pin. You can also tap the map or enter decimal coordinates.
2. Tap **Search places** and start typing. Matching saved places appear immediately. After two characters, the app also asks Android for nearby matches and displays straight-line distances when a reference point is available. If Android returns no nearby matches it tries a wider search. Choose a suggestion to preview its pin.
3. Check the pin and choose **Use this place**. Set **Arrive** or **Leave** and a radius from 50 m to 50 km. Tap the bookmark to name and save a place.
4. Open **Trip options** to choose sound, vibration or both and optionally override the alarm display for this trip. Check your alarm volume and notification settings. Start the trip while Location Alarm is open and allow precise location and notifications.
5. Wait for **Trip active**. Arrival monitoring arms outside the area and departure monitoring arms inside. A fix must be clearly on the starting side to arm. If you start on the wrong side, the app waits for you to move to the starting side.
6. Tap **Add alert** to set another destination, direction or radius. Open **Details** for distance and GPS information. An identical alert is only started once.
7. **Stop** ends monitoring for one alert. When an alarm rings, **Dismiss** stops that alarm. Leaving the area and losing GPS do not dismiss it. Other alerts continue independently. Android may stop the service if the app is force-stopped or the device restarts.
8. Open **Settings → About Location Alarm** for the version and developer email. The information button on the active screen also opens About.

## Choose how alarms appear

Open **Settings → Alarm display** on the home screen to choose the default for all trips. Under **Trip options**, choose **Use default** or pick a different display for that trip.

| Display | When locked | When unlocked |
| --- | --- | --- |
| Normal notification | Notification | Notification |
| Full screen when locked (default) | Full screen | Notification |
| Full screen when unlocked | Notification | Full screen |
| Always request full screen | Full screen | Full screen |

The full-screen alarm shows your destination, the time, and the distance from the pin when the alarm triggered. Anyone holding your locked phone can see the destination and tap **Dismiss alarm** without unlocking it.

Android controls notification order and may show a banner over another app instead of opening the full screen. If the alarm stays in the notification shade, check these settings from the gear menu.

- **Android 14 and newer** — Tap **Allow full-screen alarms** if access is off.
- **Xiaomi** — Tap **Open Xiaomi app info** and check **Other permissions** for **Show on Lock screen**. You may need to enable both permissions.
- **Quiet or missing alerts** — Open **Alarm notification settings** and check that **Trip alarms** is enabled with high importance or pop-up alerts.

## If you miss an alarm

Each alert has its own one-minute timer. During the first minute, your sound and vibration choices apply. After that, both turn on and the phone’s shared alarm volume goes to maximum. This can make other alarms louder too. Dismiss the last alert that reached one minute to restore the previous volume. If you changed the volume in the meantime, the app leaves your adjustment in place.

Android grants the audio settings permission automatically. Do Not Disturb, device restrictions and unavailable tones can still affect playback.

## Battery restrictions

Open **Settings → Battery optimization** to check the current status and open Android’s app information or battery optimization list. The app leaves these settings under your control.

On Android 9 and newer, **Battery restrictions detected** appears only when Android reports that it restricts Location Alarm in the background. Normal battery optimization alone won’t trigger the warning.

Tap **Open settings** to review the app’s battery settings. Allow background activity or select **Unrestricted** if your phone offers that option. Location Alarm checks again when you return. Tap **Later** to continue without changing settings.

## Location and privacy

One foreground service shares GPS updates across your active alerts. Each alert tracks its own boundary and output preferences. It requests a position when opening the full picker without a destination and location updates while monitoring. It does not collect a route history, require an account, or include ads. The current destination and bookmarked places are stored in local app preferences. Clear the destination with the cross and remove bookmarks from Saved places. Online map tiles are provided by [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) through osmdroid. The home screen, full map and trip details can request tiles around the visible area, including your selected destination. Search suggestions may send partial queries and a search area around your position or the selected pin to your phone’s geocoding provider. The separate **Enter coordinates** action works without an online search. Coverage and results depend on connectivity and the device's provider.

The decision engine considers five recent readings, rejects stale or duplicate fixes, and applies additional checks to weak signals. A strong movement back across the boundary clears the pending crossing. GPS quality, Android power settings and device volume can affect the alarm. A reboot or forced app stop ends monitoring.

## Build

The app uses Kotlin and Jetpack Compose. Its application ID is `com.deva.locationAlarm`.

Use JDK 17, Android SDK 36 and Android Build Tools 35. The repository contains the Gradle wrapper scripts and properties. On a fresh clone, use Gradle 8.11.1 to generate the local wrapper JAR once.

```powershell
gradle wrapper --gradle-version 8.11.1
.\gradlew.bat assembleDebug
```

On macOS or Linux, use `./gradlew assembleDebug` after generating the wrapper. The debug APK is under `app/build/outputs/apk/debug/`. A debug build is for local evaluation and should be signed separately for distribution.
