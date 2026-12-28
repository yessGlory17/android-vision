<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/logo-dark.svg">
    <img src="assets/readme/logo-light.svg" alt="android vision" width="460">
  </picture>
</p>

<p align="center">
  <img src="assets/readme/hero.svg" alt="Vision: Cardboard VR, spatial screen." width="100%">
</p>

Slide your phone into the simplest VR headset you can find, cardboard or plastic. **Vision** turns the Android apps on your phone into 3D windows floating in your room. Grab them with your hand, resize them, push them far away. If you like, the room fades out and a lake view appears in its place.

No extra hardware: head tracking, hand tracking and the view of the real world all come from the phone's own camera.

<p align="center">
  <img src="assets/readme/teaser.webp" alt="Vision demo: app launcher, moving windows, cinema mode and switching to the lake environment from the wrist menu" width="100%">
  <br>
  <sub>Recorded through the headset, left eye.</sub>
</p>

## What you can do

- **Real Android apps:** YouTube, a browser, shopping apps; anything installed on the phone opens in a window and works as if you were touching it. Up to three windows at once.
- **Your room or a landscape:** With the camera view you stay in your own room. The environment blend slowly turns the room into a lake, moon or dune landscape.
- **Cinema mode:** The window becomes a giant screen in front of you and the surroundings go dark.

## Gestures

No controller needed. The camera sees your hand; your fingertips show up as blue dots and turn green when they touch.

| | Gesture | What it does |
|:-:|---|---|
| <img src="assets/readme/g-pinch.svg" width="56" alt=""> | **Touch thumb and index finger together** | Clicks. Opens an app icon, presses a button. |
| <img src="assets/readme/g-drag.svg" width="56" alt=""> | **Hold the pinch and move your hand** | Drags: moves a window, scrolls a page. |
| <img src="assets/readme/g-resize.svg" width="56" alt=""> | **Grab the bottom-right corner and pull** | Resizes the window; the app re-lays out for the new size. |
| <img src="assets/readme/g-distance.svg" width="56" alt=""> | **Grab the bottom bar, move your hand forward or back** | Pushes the window away or pulls it closer (0.6 – 12 m). |
| <img src="assets/readme/g-palm.svg" width="56" alt=""> | **Turn your open palm toward you for half a second** | Opens the wrist menu: Home, Gather, Recenter, Immersion. |
| <img src="assets/readme/g-gaze.svg" width="56" alt=""> | **Look at something and wait** *(optional)* | Selects by gaze; clicks when the ring fills. Turn it on in Settings. |

If your hand isn't visible, the headset button or the volume keys work too: **volume up** selects, **volume down** returns to the home view, the **back gesture** exits. Bluetooth controllers and mice also work.

## How it works

- **ARCore** scans the room: it provides head position (6 degrees of freedom), walls, floor and the camera image. That is what keeps windows fixed in the room while you walk around them.
- **MediaPipe**'s hand tracking model finds your fingertips in the same camera image and detects the pinch.
- **Shizuku** lets apps open on virtual displays and forwards touches to them. Vision only touches the displays it created itself; it never touches packages, files or system settings.
- **OpenGL ES** renders a separate image for each eye and corrects for lens distortion.

## Privacy

- The app has no internet permission. Camera frames are processed in memory and never stored or sent anywhere.
- The only file it writes is the optional demo video, saved to `Movies/Vision` on the phone.
- App backups are disabled, and preferences stay in the app's private storage.

## Setup

1. Build: `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
   - To sign with your own key, copy `keystore.properties.example` to `keystore.properties` and fill it in. Without it the build is signed with the local debug key, which is fine for your own phone but not for distribution.
2. Install [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) on the phone and start it via wireless debugging (needed again after every reboot).
3. On Xiaomi / HyperOS: Developer options → **USB debugging (Security settings)** must be on, otherwise windows can't receive touches.

Requirements: Android 13+, a phone with ARCore support, and any VR headset that fits the phone.

### Wider hand coverage

**Prefer ultra-wide camera** is enabled on the start screen. Vision selects a wider rear lens when the phone exposes one, and uses its sensor and focal-length metadata to approximate hand rays and the camera view. With room scanning enabled, selection is limited to ARCore-compatible lenses. If the main camera is the only compatible lens, turn off **Scan the room on entry** to try the ultra-wide lens through CameraX instead; positional tracking and room scanning are then unavailable. CameraX also checks physical lenses behind logical cameras and falls back to the main camera if binding fails. A message reports the selected mode. Lens availability and edge accuracy must be checked on the phone; a wider view makes distant hands smaller in the image.

## Limitations

- Protected content (Netflix, most banking apps) shows up black in windows.
- If the phone gets hot, the camera shuts off first, then VR closes itself (43 °C / 47 °C).
- A phone camera isn't as sharp as a dedicated headset's sensors; expect some blur and color shifts near the edges.

## License

Licensed under the [GNU General Public License v3.0](LICENSE). You may use, modify and redistribute this project, but any distributed derivative work must also be released under GPL-3.0 with its source code.

---

<sub>Vision is an independent personal project. Its interface is inspired by the window layout of spatial computing headsets, but it is not affiliated with or endorsed by Apple Inc. or any other manufacturer. Apple and Vision Pro are trademarks of Apple Inc. ARCore and MediaPipe are products of Google LLC. Apps, logos and content visible in the demo belong to their respective owners. The Inter font is licensed under the SIL Open Font License (see `app/src/main/assets/Inter-OFL.txt`).</sub>
