# Trakorama

**Run real routes on your treadmill.** Trakorama plays a video of a route at the speed you are running and sets the treadmill incline to match the terrain from a GPX file.

![Trakorama during a run: route video with virtual opponents, live data, leaderboard, map and gradient profile](docs/screenshot.jpg)

It runs on Android TV with a remote control, and in Chrome or Edge on a computer. The interface is available in English and Slovenian. There is no account and no subscription.

Author: Primož Škarget

## Features

- **Video that follows your speed.** Run faster and the video plays faster; stop and it pauses.
- **Automatic incline** from the GPX elevation, smoothed to protect the incline motor.
- **Climb difficulty:** scale the climbs from 100 % (real) down to 0 % (flat), under **More route options** or **Settings → Treadmill**. Running and cycling, and each profile, keep their own value.
- **Exercise bikes with resistance levels** (such as Domyos EB140): climbs change the level. Set the level on the flat and the number of levels under **Settings → Treadmill**. The + and − keys on a Domyos bike's console shift the resistance for the rest of the ride.
- **Matching route:** when you open a video in the Android app, a GPX, TCX or KML with the same name in the same folder loads too. In a desktop browser, select both files together.
- **On-screen data:** speed, pace, distance, time to go, incline, heart rate zones, power, calories, map and a route profile coloured by gradient.
- **Virtual opponents:** runners at a steady pace, random runners, runners matched to your own speed, or the ghost of a previous workout. They appear on the video and on a live leaderboard.
- **Laps:** repeat a short route up to 20 times.
- **Programs and goals:** intervals, custom programs, distance or time goals with voice guidance.
- **Cool-down** after the finish, which you can interrupt at any time.
- **Profiles:** each runner has separate settings, opponents, records and history.
- **History and records,** with TCX export for services such as Strava and Garmin Connect.
- **Bike mode** for FTMS smart trainers (experimental, not yet tested on a real trainer).
- **Drawn scenery:** no video? The app draws a 3D road from the GPX, with the real bends and climbs. It uses WebGL 2; devices without it get a simpler drawing. The surroundings are made up, or real if you download them: forest, water, fields, orchards, trees, side roads and junctions, road width, markings and pavements, buildings with their size, height and colours, fences, power lines, level crossings, street lamps, crossings, bus stops, benches, wayside shrines, and place, street and shop names from OpenStreetMap, and hills from public elevation data. Tested on Nvidia Shield.
- **Free ride (experimental):** no GPX needed. Enter a place and choose the way at every junction, or enter a length and the app plans a loop. Turn elsewhere and the way back adapts; **Home** leads you back to the start. The ridden route is saved. In Slovenia you can add the aerial photo and, for loops, the real heights of houses and trees.
- Metric or imperial units, dark or light theme.

### Bike mode

![Trakorama in bike mode: route video with virtual riders, cadence, power, leaderboard, map and gradient profile](docs/screenshot-bike.jpg)

Switch the sport to cycling in the settings and the app shows speed, cadence and power, and your opponents ride bikes. On an FTMS smart trainer the resistance follows the gradient of the route.

## What you need

| | |
|---|---|
| **Treadmill** | A Domyos treadmill with the older Bluetooth protocol, or any treadmill that supports the Bluetooth FTMS standard. Developed and used with the Domyos T540C; other models are untested. |
| **Device** | Android TV or another Android device with Android 6.0 or newer, or a computer with Chrome or Edge and Bluetooth |
| **Route** | A GPX, TCX or KML track, with a matching video file (MP4) or without one. No videos are included. |
| **Optional** | A Bluetooth heart rate monitor |

The home screen starts with three kinds of route: **Video**, **GPX route** (your route in drawn scenery) and **Free ride**. Each shows only its own options. To run a track without a video, choose **GPX route**. Under **Surroundings**, add what you want one by one or press **Add everything missing**; the scenery then follows OpenStreetMap and the real terrain. Routes downloaded with an older version show **Update**, which adds roads, buildings and fences. In Slovenia, buildings that OpenStreetMap lacks are added from the public real estate cadastre (© Geodetska uprava Republike Slovenije); only building outlines are downloaded, no owner data. On a computer this needs version 1.3 of the extension described below. **Update surroundings of all drawn routes** under the saved routes does this for every route.
- **Aerial photo (optional, Slovenia only):** **Add aerial photo of the ground** drapes the national orthophoto (© Geodetska uprava Republike Slovenije, CC BY 4.0, via GeoHub) over the terrain and takes roof colours, trees and parked cars from it. A route needs a few MB. Backups do not include the photo. On a computer, Chrome blocks this download unless the small extension in [`chrome-posnetek`](chrome-posnetek) is installed; the Android app does not need it. This needs internet once; the result is saved with the route. The area of the route is sent to two public servers (Overpass and AWS Terrain Tiles).

- **Real heights (optional, Slovenia only):** **Add real heights of houses and trees** reads the national lidar surface model (© Geodetska uprava Republike Slovenije, CC BY 4.0) and sets the height of each building and tree. The download can be tens of MB per route; the app asks first above 60 MB. Only the result is kept. On a computer it needs version 1.3 of the same extension.
- **Building shapes:** buildings follow their real footprints (L, T and U shapes, extensions, garages). With the heights above, the roof type, ridge direction and pitch are measured too; with the aerial photo, roofs show the real covering. In Slovenia the number of floors and the year built come from the cadastre where available. Balconies, doors, shutters and garages are made up to suit the kind of building.
- **Façade colours from your video (optional):** **Add façade colours from a video** reads wall colours from a daylight ride video of the same route. Align the video with the GPX first. The app finds the camera angle by itself and refuses the result when the houses do not line up. Nothing is uploaded.
- **Detailed terrain:** downloaded automatically with the surroundings from [Mapterhorn](https://mapterhorn.com/attribution) (in Slovenia from the ARSO lidar relief model, CC BY 4.0), about 1 MB for a 5 km route, no browser extension needed. It covers embankments, slopes and yards within about 130 m of the route. Routes downloaded earlier show **Add detailed terrain (lidar)**. It also works abroad where Mapterhorn has detailed data. If Mapterhorn is unreachable, in Slovenia the app can read the national lidar directly (larger download, needs the extension). By itself the terrain changes only the drawn scenery, not the gradient sent to the treadmill or bike.
- **All routes at once:** **Add photo, heights and terrain to all routes (Slovenia)** under the saved routes.
- **Photo textures:** asphalt, grass, forest floor, gravel, plaster and roof tiles get their fine detail from photographs by [Poly Haven](https://polyhaven.com) (CC0), built into the file. Not used at **low** quality.
- **Look around and hide the data:** while riding, drag on the drawn scenery to look around; let go and the view returns to the road. **Hide** (key H) leaves only the picture.
- **Rendering meter:** shows frames per second, resolution and stalls during the ride; the result of the last ride stays next to it in **Settings → Drawn scenery**.
- **Image sharpening:** the scenery is drawn at a lower resolution, then enlarged and sharpened with AMD FidelityFX Super Resolution 1.0 (MIT license, notice in the source). Turn it off in **Settings → Drawn scenery** if it looks wrong on your device.
- **Water, bridges, fences:** rivers, streams and lakes follow the exact OpenStreetMap outlines, with gravel banks and moving water; the ground opens under bridges, which get a deck, railings, abutments and piers. Nearby road and railway bridges are drawn too. Crash barriers above steep banks and some garden fences are estimated where the map has none. Needs a new download of the surroundings.
- **Hedges, walls and fences:** in Slovenia **Add hedges and walls** finds hedges and free-standing walls in the national lidar (Chrome extension needed). Fence type, material and height come from OpenStreetMap tags where present. Wire and thin wooden fences are not visible in lidar; those are mapped or estimated.
- **Weather:** clear, cloudy, rain (snow in winter), fog, or the current weather at the route from [Open-Meteo](https://open-meteo.com/) (CC BY 4.0, free for non-commercial use, no key). Only the start position rounded to about 1 km is sent, and only when that option is selected.
- **Fly over the route:** a button that shows the whole route from the air, with pause, speed and a slider over the elevation profile.
- **Kinds of buildings:** garages (single or in a row), carports, sheds, farm buildings, greenhouses, halls and technical buildings are drawn differently from houses. In Slovenia the use comes from the real estate cadastre (only use codes and floor areas, no owner data), elsewhere from OpenStreetMap tags or an estimate from the size. Routes downloaded earlier need **Download surroundings again**.
- **Elevation of houses:** each house stands at its real elevation relative to the road: from the entrance elevation in the cadastre and, if added, the detailed terrain. Elevations and slopes are drawn 1:1.
- **Signs:** shops, restaurants, pharmacies, post offices, schools, fire stations and similar places marked on OpenStreetMap get a sign on the building, and houses get their house number where the map has it. Routes downloaded earlier need **Download surroundings again**.
- **Lively surroundings:** trees and grass move in the wind, moving cars, pedestrians, dogs and birds; cars keep to the lane you do not use. **Ambient sound** (off, quiet, loud) adds wind, birds, water, crickets in the evening and passing cars, and gets quieter during voice announcements. Everything here is made up, not live data.
- **Quality** (**Settings → Drawn scenery**): automatic, very low (slow devices), low (no shadows), medium or high (sharp shadows). Very low draws fewer pixels and trees, a shorter view, simpler surfaces without edge smoothing, and no embankments, fences, traffic or people, at a steady 30 frames per second. Automatic turns shadows off, then lowers the resolution and the view distance when the device cannot keep up, raises them again after 40 smooth seconds, and remembers the level for the next ride; choosing the quality again resets it. **Frames per second** can be fixed at 30, which looks steadier on slower devices. On a TV it starts without shadows.
- **Gradient from lidar:** once the detailed terrain is added, **Treadmill and bike gradient from lidar** replaces the GPX elevations of the route, also when riding with a video. Off by default.
- **Time of day and season:** choose day, golden hour (low warm sun, long shadows) or evening and spring, summer, autumn or winter for the drawn scenery. Street lamps that are missing from the map are added in residential areas in the evening.

A video without a track also works: enter the route length under **Video only**. There is then no incline or map.

## Installation

### Android TV

1. Install the **Downloader** app from Google Play on the TV and allow it to install unknown apps.
2. In Downloader, enter the address of the APK from this repository:
   `https://github.com/zagor256/Trakorama/releases/latest/download/trakorama.apk`
3. Confirm the installation. The app appears on the TV as **Trakorama**.

You can also download `trakorama.apk` from [the latest release](../../releases/latest), copy it to a USB drive and install it with a file manager.

To update, install the new APK over the old one. Your routes and history are kept.

### Android tablet or phone

The same APK runs on tablets and phones with Android 6.0 or newer (not yet tested on a real tablet).

1. On the device, download `trakorama.apk` from [the latest release](../../releases/latest).
2. Open the file and allow installation from unknown sources.
3. On the first start, the app lists the permissions it uses: Bluetooth, videos, location (only for **My location** in a free ride) and access to all files (so a GPX loads together with its video). Press **Allow all** and confirm each Android question, or allow them later in **Settings → Permissions**. On Android 11 or older, location must be allowed and turned on, because Android needs it to find Bluetooth devices.

Use the device in landscape. Close Trakorama on any other device first, because the treadmill usually accepts only one connection. On older devices, update **Android System WebView** in Google Play.

Routes and history are not synced between devices. Use the backup to move your history and settings, then load the video and track again.

### Computer

Download [`trakorama.html`](trakorama.html) and open it in Chrome or Edge. Nothing needs to be installed.

## Your first run

1. **Choose the language.** Open **Settings → Jezik / Language**.
2. **Fill in your profile.** Under **Settings → Profile**, enter your weight, height and maximum heart rate. They are used for the power estimate, step estimate and heart rate zones.
3. **Add the route.** On the home screen, choose **Video** and then the video and GPX files, or **GPX route** if you have no video. The app remembers them for next time.
4. **Connect the treadmill.** Switch it on, close other apps that use it and select **Find and connect treadmill**. If it is not in the list, turn on **Show all Bluetooth devices** in the settings.
5. **Connect a heart rate monitor** if you have one.
6. **Add opponents** if you want company. **Opponents at my speed** is a good start.
7. Select **Start**, then press the **Start key on the treadmill console**. The belt never starts from the app.

To try the app without a treadmill, turn on **Simulated treadmill** and change the speed with the ↑ and ↓ keys.

### If the video and the route do not match

- If the video has an intro, enter its length in **More route options → Video start offset**.
- For a precise match, use **Sync video with GPS**. Find a recognisable place in the video, find the same place on the map and link them. A few points along the route are enough.

## Controls during a run

| Action | TV remote | Keyboard |
|---|---|---|
| Pause (slows down gradually) | OK | Enter |
| Speed −0.1 / +0.1 | ◀ / ▶ | `,` / `.` |
| Move to the on-screen buttons | ▲ | ↑ |
| Finish | Back twice | Esc |
| Shift the video by 1 second | – | `[` / `]` |
| Larger or smaller display | – | `+` / `-` |
| Fullscreen | – | `F` |
| Free ride: choose the way at a junction | ◀ / ▶ | ← / → |
| Free ride: back to the start | **Home** on the screen | `D` |

After a pause, continue with the Start key on the console.

If you change the incline on the console, the app leaves it alone for one minute. If you change the speed on the console during an automatic program, the app does not touch it until the next segment.

After the finish, the incline goes to 0 % and the belt slows to walking speed for the cool-down (3 minutes at 3 km/h by default). Press OK to end it early. You can change or turn off the cool-down in **Settings → Treadmill**.

## Safety

- The app changes the speed and incline of a moving treadmill. **Always use the safety key** and stay within reach of the console.
- The **Stop key on the console** always works, whatever the app is doing.
- If the connection is lost, the app cannot stop the belt. Use the Stop key on the console.
- Set **Maximum treadmill incline** to what your treadmill supports.
- Try new features at a low speed first.

## Troubleshooting

| Problem | What to try |
|---|---|
| The treadmill is not found | Close other apps connected to it (E-Connected, Kinomap, QZ). On Android 11 or older, turn on location, which Android requires for Bluetooth scanning. |
| The console shows calories instead of kilometres | Change **Settings → Treadmill → Kilometres and calories on the treadmill console**. |
| The built-in file list does not show GPX, backup or `.lrf` files | Android 11 or newer shows apps only media files. Choose the **🔓 … Allow access** line in the list, or turn on **All files access** for Trakorama in the device settings. |
| The incline changes too often | Set **Incline responsiveness** to **calm**. |
| The video stutters | Set **Settings → Light display** to **Always on**. It turns itself on when the device cannot keep up. |
| The picture is black or green | Common with 4K, HEVC or 10-bit footage. In the Android app, set **Settings → Video player** to **Android** (plays without sound). If that does not help, the device cannot decode the video: convert it to MP4 (H.264, 1080p, 30 fps), use the camera's low-resolution `.lrf` file (DJI), or choose the drawn scenery. |
| The map shows only the route line | Map tiles need an internet connection. In a page opened as a local file, OpenStreetMap tiles are not available. |
| The saved route asks for the video again | The app remembers where the video is and does not copy it. Reconnect the USB drive or choose the file again. |
| There is no voice in your language | Voices come from the system. Install one in the text-to-speech settings of the device. |

## Your data

Workouts, routes and settings are stored on the device. Trakorama has no server of its own. Loading map tiles or downloading real surroundings contacts the map and elevation providers, which can see the area being shown. In a free ride, the place you enter (or your location, if you press **My location**) is sent to a place search (OpenStreetMap Nominatim, or Open-Meteo if that fails).

Use **Save backup** and **Restore from backup** in the settings to move everything, including all profiles, to another device. On Android, backups and TCX files are saved in **Downloads/Trakorama**. Video files are not part of the backup.

## Building from source

The whole app is one file, `trakorama.html`. The Android project wraps it in a WebView and adds Bluetooth, speech and local video playback.

GitHub Actions builds the APK on every push to `main` or `master` and publishes it as the `latest` release. To build it locally, use JDK 17, Gradle 8.9 and the Android SDK:

```sh
mkdir -p app/src/main/assets/www
cp trakorama.html app/src/main/assets/www/index.html
gradle :app:assembleRelease
```

| Path | Purpose |
|---|---|
| `trakorama.html` | The app |
| `app/src/main/assets/www/android-bridge.js` | Connects the page to Android features |
| `app/src/main/java/si/domyostrail/app/` | Android code: main screen, Bluetooth, speech, video server |
| `.github/workflows/main.yml` | Automatic build |

The project was previously called Domyos Trail, so the package name is still `si.domyostrail.app`.

## Support

Trakorama is free. If you enjoy it, you can [support its development on Ko-fi](https://ko-fi.com/zagor256).

## Credits and licence

The Domyos treadmill protocol is based on the work of the [qdomyos-zwift](https://github.com/cagnulein/qdomyos-zwift) project. Map data © OpenStreetMap contributors. Elevation data: [Terrain Tiles](https://registry.opendata.aws/terrain-tiles/) (Mapzen, with SRTM, EU-DEM and other sources).

Licensed under GPL-3.0.

Trakorama is an independent project. It is not affiliated with Decathlon, Domyos or any other company mentioned here.

Third-party code: [laz-perf](https://github.com/hobuinc/laz-perf) 0.0.7 (Hobu, Inc., Apache-2.0) is embedded in compressed form to read lidar files.
