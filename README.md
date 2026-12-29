# Location Alarm

Location Alarm alerts you when you arrive at or leave a place. Pick a spot on the map, set a radius, and choose sound, vibration or both. The trip screen shows the straight-line distance to the edge of the area.

**New in v0.2.0** — Run multiple alerts at once. Once an alarm starts, it keeps going until you dismiss it, even if you cross back over the boundary.

**[Download Location Alarm v0.2.0 for Android (APK)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0.apk)** · [Release notes](https://github.com/deva-bolisetti/Location_Alarm/releases/tag/v0.2.0)

## See Location Alarm in action

[![Location Alarm walkthrough showing how to save Cubbon Park, set a 100 m arrival alert and a 1 km departure alert, and dismiss one alarm](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0-demo.gif)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0-walkthrough.mp4)

[Download the walkthrough (MP4, 50 seconds)](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0-walkthrough.mp4)

**Add a departure alert (0:28)** — Tap **Add alert**, open **Saved places**, and choose Cubbon Park again. Select **Leave**, set **1 km**, then tap **Start trip**.

**Dismiss one alarm (0:40)** — On the simulated trip, the 100 m arrival alarm keeps going after you leave the circle. Tap **Dismiss** to stop it. The 1 km departure alert stays active.

## Install

Location Alarm requires Android 8 or later. Open the downloaded APK on your phone. To keep your saved places and preferences when updating, finish any active trips and install the signed APK over the existing app.

## Take a trip

1. Tap **Choose destination**. For a new trip the map asks for location access and selects your current position when available. Reopening an existing destination keeps its pin. You can also tap the map or enter decimal coordinates.
2. Tap **Search places** and start typing. Matching saved places appear immediately. After two characters, the app also asks Android for nearby matches and displays straight-line distances when a reference point is available. If Android returns no nearby matches it tries a wider search. Choose a suggestion to preview its pin.
3. Check the pin and choose **Use this place**. Set **Arrive** or **Leave** and a radius from 50 m to 50 km. Tap the bookmark to name and save a place.
4. Choose sound, vibration or both. Check your alarm volume and notification settings. Start the trip while Location Alarm is open and allow precise location and notifications.
5. Wait for **Trip active**. Arrival monitoring arms outside the area and departure monitoring arms inside. A fix must be clearly on the starting side to arm. If you start on the wrong side, the app waits for you to move to the starting side.
6. Tap **Add alert** to set another destination, direction or radius. Open **Details** for distance and GPS information. An identical alert is only started once.
7. **Stop** ends monitoring for one alert. When an alarm rings, **Dismiss** stops that alarm. Leaving the area and losing GPS do not dismiss it. Other alerts continue independently. Android may stop the service if the app is force-stopped or the device restarts.
8. Open **Alarm options → About Location Alarm** for the version and developer email. The information button on the active screen also opens About.

## Location and privacy

One foreground service shares GPS updates across your active alerts. Each alert tracks its own boundary and output preferences. It requests a position when opening the map and location updates while monitoring. It does not collect a route history, require an account, or include ads. The current destination and bookmarked places are stored in local app preferences. Clear the destination with the cross and remove bookmarks from Saved places. Online map tiles are provided by [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) through osmdroid. Map views can request tiles near your position. Search suggestions may send partial queries and a search area around your position or the selected pin to your phone’s geocoding provider. The separate **Enter coordinates** action works without an online search. Coverage and results depend on connectivity and the device's provider.

The decision engine considers five recent readings, rejects stale or duplicate fixes, and applies additional checks to weak signals. A strong movement back across the boundary clears the pending crossing. GPS quality, Android power settings and device volume can affect the alarm. A reboot or forced app stop ends monitoring.

## Build

The app uses Kotlin and Jetpack Compose. Its application ID is `com.deva.locationAlarm`.

Use JDK 17, Android SDK 36 and Android Build Tools 35. The repository contains the Gradle wrapper scripts and properties. On a fresh clone, use Gradle 8.11.1 to generate the local wrapper JAR once.

```powershell
gradle wrapper --gradle-version 8.11.1
.\gradlew.bat assembleDebug
```

On macOS or Linux, use `./gradlew assembleDebug` after generating the wrapper. The debug APK is under `app/build/outputs/apk/debug/`. A debug build is for local evaluation and should be signed separately for distribution.
