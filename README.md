# Metro launcher

An Android home screen inspired by the Metro design language of Windows Phone 8: flat live
tiles, a scrolling start screen, an alphabetical app list with a letter jump grid, and light
Open Sans type. It uses no Microsoft fonts, icons or branding.

| Phone | Unfolded | Taskbar | Task switcher |
| --- | --- | --- | --- |
| ![](screenshots/01_phone_start.png) | ![](screenshots/06_unfolded_two_pane.png) | ![](screenshots/08_taskbar.png) | ![](screenshots/09_task_switcher.png) |

## What it does

- **Live tiles.** Small, medium and wide tiles. With notification access, tiles show unread
  counts, and medium and wide tiles flip over every few seconds to show the newest message,
  email or event, cycling through up to five.
- **Editing.** Press and hold a tile, then drag it to move it. The corner buttons unpin or resize it.
  Press and hold an app in the list to pin it to start or the taskbar, open it side by side, see
  app info or uninstall.
- **Rotation and folding.** The activity handles configuration changes itself, so rotating or
  unfolding never restarts it. On a phone (and a folded phone's cover screen) you swipe between
  tiles and the app list. On a big screen (an unfolded inner screen or a tablet) both show side
  by side, split exactly at the hinge in book posture and above and below it in tabletop
  posture. Scroll positions, edit mode and search survive the switch.
- **Taskbar and task switcher.** Replacing the stock launcher removes the system taskbar and
  recents screen on many phones, so Metro brings its own (see below).
- Accent colours, light or dark background, wallpaper behind tiles, and denser tiles, under
  settings (the gear in the app list).

## Setting it up

1. Install the APK and choose Metro as the home app.
2. Open settings (the gear at the top of the app list) and turn on:
   - **live tiles**: notification access.
   - **taskbar and task switcher**: accessibility access. On Android 13 and later Android
     blocks this for apps not installed from a store: open *app info*, tap the ⋮ menu, choose
     *Allow restricted settings*, then try again.
   - **recent app history**: usage access, so the switcher knows what you used before the
     taskbar was turned on.

## Platform limits

Android reserves some things for the system launcher, and no third-party launcher can do them:

- **Real recents.** Only the system launcher can be the recents provider, so the recents
  gesture and button still open the phone's own recents screen. Metro's task switcher is
  separate: open it from the taskbar's right-hand button.
- **Window thumbnails.** Apps can't capture other apps' windows, so switcher cards show the
  app's icon and colour instead of a live preview.
- **Closing apps.** Metro can ask Android to stop an app's background work and drop it from
  its list, but it can't remove the task the way the system recents screen does.
- **Taskbar insets.** The system taskbar shrinks apps to make room. Metro's taskbar floats over
  the bottom of the app instead, and hides on the home screen, in the switcher and while the
  keyboard is open.
- **Side by side.** Opening an app next to another uses Android's "launch adjacent" request,
  which works on large screens running Android 12L or later.

## Building

```
./gradlew assembleRelease        # APK in app/build/outputs/apk/release (signed with the debug key)
./gradlew testDebugUnitTest      # unit tests
./gradlew recordRoborazziDebug   # re-render the screenshots in screenshots/
```

The screenshots are rendered by Robolectric from demo data, not taken on a device.

Open Sans is © The Open Sans Project Authors, under the SIL Open Font License (see `OFL.txt`).
