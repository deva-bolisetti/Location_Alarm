# Location Alarm

An independent Kotlin and Jetpack Compose app for Android 8 and later. The application ID is `com.deva.locationAlarm`. The trip screen uses an original rail illustration and a distance indicator. Distances are straight-line distances to the selected perimeter.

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

Use JDK 17, Android SDK 36 and Android Build Tools 35. The repository contains the Gradle wrapper scripts and properties. On a fresh clone, use Gradle 8.11.1 to generate the local wrapper JAR once.

```powershell
gradle wrapper --gradle-version 8.11.1
.\gradlew.bat assembleDebug
```

On macOS or Linux, use `./gradlew assembleDebug` after generating the wrapper. The debug APK is under `app/build/outputs/apk/debug/`. A debug build is for local evaluation and should be signed separately for distribution.

## Download

[Download Location Alarm v0.2.0 for Android](https://github.com/deva-bolisetti/Location_Alarm/releases/download/v0.2.0/Location-Alarm-v0.2.0.apk)

To keep your saved places and preferences, finish any active trips and install the signed APK over the existing app.
