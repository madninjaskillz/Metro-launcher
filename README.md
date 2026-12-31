# Metro launcher

An Android home screen inspired by the Metro design language of Windows Phone 8: flat live
tiles, a scrolling start screen, an alphabetical app list with a letter jump grid, and light
Open Sans type. It uses no Microsoft fonts, icons or branding.

| Phone | Unfolded | Customised | Collapsed list |
| --- | --- | --- | --- |
| ![](screenshots/01_phone_start.png) | ![](screenshots/06_unfolded_two_pane.png) | ![](screenshots/15_customised_rounded.png) | ![](screenshots/13_collapsed_groups.png) |

| Start menu over an app | Glass taskbar | Task switcher |
| --- | --- | --- |
| ![](screenshots/18_start_menu_over_app.png) | ![](screenshots/12_glass_taskbar.png) | ![](screenshots/09_task_switcher.png) |

## What it does

- **Tile sizes.** Small (1×1), medium (2×2), wide (4×2), large (4×4) and tall (2×4), or any custom
  width and height up to 8×8 grid units.
- **Live tiles.** With notification access, tiles show unread
  counts. Medium and bigger tiles show the newest message, email or event in place of their icon,
  flipping through up to five; the icon comes back once there's nothing to show. Tapping a tile
  that shows a notification opens it, just like tapping it in the notification shade.
- **Photos tile.** Your gallery app's tile (Google Photos, Samsung Gallery and others) cycles
  through random photos from the past week, skipping screenshots. Tap it to open the photo on
  show; with nothing from the past week it shows your latest photos. Needs photo access, under
  settings → system, which also says how many photos it found.
- **Launch animation.** Opening an app shrinks the home screen down into the start button.
- **Icon colours and icon packs.** Settings → start → tile colours → *from app icons* colours each
  tile with its icon's main colour. Any installed icon pack in the common launcher format (ADW, Nova,
  Apex) can supply the tile icons, such as a Metro-style pack from the Play Store. Metro bundles no
  third-party icons.
- **Glass tiles.** Settings → start → glass tiles gives every tile a tinted glass look with an
  adjustable tint and frost. The frost blurs the wallpaper photo behind each tile. Android doesn't
  let apps read the wallpaper, so frosting works with a photo picked in Metro; live wallpapers show
  through tinted.
- **Liquid glass.** The default glass style bends the wallpaper near each tile's rounded edges like
  thick glass, with slight colour fringing and bright highlights along the rim (Android 13+, with a
  wallpaper photo picked in Metro; otherwise just the rim highlights).
- **Motion.** Springs instead of fixed timings. Tiles swing in like a turnstile when you come
  home. Settings and the slid-out list follow a back swipe (predictive back) and spring back if you
  change your mind.
- **Tilt.** A soft glow slides corner to corner across the tiles as you tilt the phone, the liquid
  glass highlights follow it, and the wallpaper drifts very slightly against the tiles (parallax).
  Both re-centre on however you're holding the phone, and each can be turned off in settings → start.
- **Acrylic app list.** The app list that slides in over the tiles shows them blurred behind it.
- **Drawers.** A drawer is a tile that holds other tiles; tap it and its tiles open in a band just
  below it, tap again to close. To make one, press and hold a tile, tap the pencil and choose
  *new drawer* (or *into …* an existing one). A drawer's pencil renames it, recolours it, takes
  tiles out or empties it. Unpinning a drawer puts its tiles back on start.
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
- **Customisation** (the gear at the top of the app list): accent colour (20 presets or any hue),
  dark or light, wallpaper behind tiles with adjustable dimming, 4/6/8 columns on a phone, tile
  size on big screens, tile spacing, rounded corners, tile opacity, side margins, tile names on or
  off, white glyphs or apps' own colourful icons, live tile flipping and its speed, app list icons
  and text size, and every taskbar option below. Each tile can also get its own colour, name and
  size: press and hold it, then tap the pencil. Apps can be hidden from the list.
- **Collapsible app list.** Tap a letter group to fold it, or fold them all from the top bar; a
  folded group shows how many apps it holds. On a big screen the › arrow folds the whole list away
  so the tiles take the full width with no side strip. Swipe left on the tiles to slide the list
  in, and swipe left again to widen it into two columns; swipe right, tap the tiles or press back
  to put it away. The ‹ button in the slid-in list docks
  it beside the tiles again.
- **Cover screen keeps the unfolded layout.** On a foldable, folding to the cover screen shows the
  same tile arrangement as the inner screen, just smaller, instead of reflowing it. Turn this off
  under settings → tiles to get the usual phone columns back.
- **Backgrounds.** Settings → background lets you pick a photo, a live wallpaper or any other
  wallpaper app. Live wallpapers play behind the tiles and get your taps, as with a stock launcher.
- **Taskbar icons.** Settings → taskbar → pinned apps lists the bar's apps to reorder, unpin or add. On the bar, press and hold an icon, then let go, for its menu: pin or unpin, move left or
  right, open side by side, app info, close. Press and hold a pinned icon and drag it to move it.
- **Glass taskbar.** A translucent bar with real background blur on Android 12+ (when the phone has
  window blur on; battery saver turns it off), falling back to a frosted tint. Blur, opacity, icon
  size, alignment and how many recent apps it shows are all adjustable, and it can be shown on
  small screens too. The task switcher blurs the app behind it as well.
- **Start menu over any app.** Tap start on the taskbar to open a start menu over whatever app is
  open, showing either your tiles or, under *apps*, your start screen as a list (folders open in
  place) with *all apps* at the top for the full alphabetical list. The small *tiles* / *apps*
  switch and the full-screen button sit at the top; tap start again, tap outside or press back to close it. Press
  and hold start to go to the home screen.
- **Richer live tiles.** A music app's tile shows the song playing with its album art and a
  play/pause button. The calendar's tile shows your next event ("in 25 min", "tomorrow 9:00").
  The contacts app's tile is a mosaic of contact photos that swap one at a time. The weather tile
  shows the temperature, conditions and today's high and low, from Open-Meteo using your rough
  location; if the phone has no weather app, Metro adds its own Weather tile to the app list.
  Each can be turned off under settings → start → live tiles.
- **Widgets in tiles.** Settings → start → widgets → *add a widget*, or press and hold an app in
  the list and pick *add widget*. The widget joins the end of start as a tile sized to fit it, and
  can be moved, resized and unpinned like any tile (edit mode covers it so holds move the tile).
  Android asks once for permission to place widgets.
- **Universal search.** Pull down on the tiles to search apps, people (asks for contacts access
  the first time), settings pages and the web at once. Matching is forgiving: "gm" finds Google
  Maps, "wtsp" finds WhatsApp. Enter opens the top result; typing a web address opens it.
- **Opening apps.** By default the tiles swing away like a turnstile, the one you tapped last,
  and the app fades in. Settings → start → opening apps also offers grow-from-tile, shrink into
  start, or the system's own animation.
- **Drag into drawers.** While dragging a tile, hold it over the middle of a drawer to drop it in,
  or over the middle of another tile for a moment to make a new drawer with both. Near a tile's
  edges it reorders as usual.
- **Drag to resize.** In edit mode (press and hold a tile), drag the arrow handle in the corner to
  grow or shrink the tile one grid step at a time. A tap on the handle still cycles the preset sizes.
- **Haptics.** Light ticks when you pick up a tile, move or resize it, drag taskbar icons and when
  the app list settles. Turn them off under settings → system → feel.
- **Accent from wallpaper.** Settings → look → colours can take the accent from your wallpaper's
  most colourful shade, and follows it when the wallpaper changes (a custom accent still wins).
- **Backup and restore.** Settings → system → backup saves tiles, settings and the taskbar to a
  JSON file you choose, and restores from one.
- **Import from Launcher 10.** Settings → import → pick a Launcher 10 backup file, or share the
  backup to "Import into Metro" from Launcher 10 or a file manager. Launcher 10
  doesn't publish its backup format, so the importer reads zip, database, JSON and XML files
  generically, looking for installed apps with sizes, colours, names, positions and drawers. It shows what it
  found before replacing or adding to your start screen. If it finds nothing in a real backup, the
  format needs a specific reader: open an issue with the file.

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
- **Taskbar insets.** Only the system's own taskbar can shrink apps to make room (the API for it is
  reserved for system apps). Metro's taskbar floats over the bottom of the app instead, and hides on
  the home screen, in the switcher and while the keyboard is open. Turn on **auto-hide** to fold it
  into a small start button in the bottom-left corner when you're not using it.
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

## Third-party assets

Windows-style app glyphs come from [Fluent UI System Icons](https://github.com/microsoft/fluentui-system-icons) by Microsoft, under the MIT licence (`third_party/fluentui-system-icons-LICENSE`).
