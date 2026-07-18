# Simple Launcher

A minimal home launcher for BOOX (Onyx) e-ink Android devices.

<img src="docs/screenshot.png" width="360" alt="Home screen">

It shows a plain, paged grid of the apps you pick, including the BOOX
built-in apps that the stock launcher hides, and stays out of the way
on e-ink.

Developed and tested on the BOOX Note Air 5C (Android 15).


## Features

**BOOX built-in apps.**

Surfaces Notes, Library, Storage, Store, and Settings,
which live inside the stock `com.onyx` launcher without a launcher
intent-filter, and loads their real icons from that package.

> [!NOTE]
> Coming back from the Note app may show the BOOX default home app instead of
> Simple Launcher. The Note list screen is itself a part of the stock `com.onyx`
> home app, and there is no way to change its activity stack, so this is
> expected.

**Auto-rotate tile.**

A Quick Settings tile (in the BOOX Control Center) that
toggles system auto-rotate. Disabling it pins the current on-screen
orientation, so the display does not snap back.

<img src="docs/quick-settings-auto-rotate.png" width="360" alt="Auto-rotate tile in the BOOX Control Center">


## Requirements

- A BOOX / Onyx device. The Onyx-specific pieces (built-in app tiles,
  e-ink status bar) no-op on other hardware.
- Android 12 (API 31) or newer.


## Build and install

```
./gradlew installDebug
```

Then set Simple Launcher as the default home from Android settings,
or press Home and pick it.


## Auto-rotate Quick Settings tile

The tile toggles the system `ACCELEROMETER_ROTATION` setting,
which needs the `WRITE_SETTINGS` special permission.

1. Add the tile manually from the Control Center editor.
2. The first tap opens the **Modify system settings** screen.
  Grant it to Simple Launcher once.
3. After that, tapping the tile flips auto-rotate.
  It paints active when on and inactive when off.
