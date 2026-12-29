# vendor/pc/ui

Desktop UI of LineageOS for PCs: Googlebook-like desktop windowing, taskbar, status bar, quick
settings, notifications and window headers, on top of LineageOS 24.0 (Android 17).

This repository holds the product level pieces. Code changes live on branch `pc` of
`frameworks/base` (WM Shell) and `packages/apps/Launcher3`; Googlebook's desktop behaviors that no
flag of this tree can turn on are written anew on branch `flags2` of both, each behind its own config
that the overlays here switch on. `DESIGN.md` maps every Googlebook
element to what implements it and what is still missing.

## Layout

| Path | What |
|---|---|
| `pc_ui.mk` | Product makefile the device inherits: installs the overlays, adds the flag values, inherits `packages/apps/PcClocks/pc_clocks.mk` (lock screen clocks) when present |
| `pc_login.mk` | Optional, inherited first: the PC starts on a login screen (headless system user mode, `PcLogin`) |
| `overlay/PcLoginFrameworkOverlay` | `android`: users and the login screen (sign out through the login screen, guests, lock screen defaults, activities allowed over the login screen) |
| `sysconfig/` | Which users get which system packages under `pc_login.mk` (the setup wizard stays off user 0) |
| `overlay/PcDesktopFrameworkOverlay` | `android`: desktop windowing on the internal display, 40dp headers, 36dp status bar, radii, icon mask, shade panel colors, letterbox and camera compatibility, app chooser list, screensaver defaults, laptop power keys |
| `overlay/PcDesktopSystemUIOverlay` | `com.android.systemui`: desktop status bar (notifications next to the clock), notifications popup at the top start and quick settings at the top end, window header button sizes (WM Shell resources live in SystemUI), screen capture (toolbar, recordings folder), clock plugin allowlist, default quick settings tiles (the Sound tile is not among them: the bar's sound icon opens the same panel, and the tile stays in the tile list) |
| `overlay/PcDesktopLauncherOverlay` | `com.android.launcher3`: desktop form factor, blur, popups |
| `overlay/*/res/values/config_desktop_behaviors.xml` | Switch on the desktop behaviors of the `flags2` branches (one config each, listed in `DESIGN.md`) |
| `overlay/PcDesktopSettingsOverlay` | `com.android.settings`: the default display gets the monitor settings, no Swipe screen lock, the Device category on the home page |
| `overlay/PcDesktopSettingsProviderOverlay` | `com.android.providers.settings`: desktop defaults |
| `flags/` | aconfig values Googlebook ships enabled, contributed to the `cp2a` release config (desktop windowing, file picker, share sheet, keyboard menu, screensaver, Bluetooth suspend support, Settings' Device category) |
| `permissions/` | Default runtime permissions (SystemUI reads the calendar for the status bar calendar) |
| `default-wallpaper/` | The default wallpaper (capybara, Unsplash), read through `ro.config.wallpaper` |
| `wallpapers/` | `PcWallpapers`: 24 built-in wallpapers from Unsplash in the picker, with title and photographer (see `wallpapers/CREDITS`) |
| `compose/` | `PcUiCompose`: Compose library our apps share (mouse drag scrolling and the scrollbar, see below) |
| `tests/` | Host tests (Python) |

## Use

In the device's product makefile:

```make
$(call inherit-product, vendor/pc/ui/pc_ui.mk)
```

and build with the `pc` branches of `frameworks/base` and `packages/apps/Launcher3`, which hold the
screen capture (`capture`), login (`login`) and desktop behavior (`flags2`) work, plus
`packages/apps/PcClocks` and `packages/apps/PcLogin` (see `DESIGN.md`, "Integration"). The
overlays here set configs that only those branches declare.

## Login screen

```make
$(call inherit-product, vendor/pc/ui/pc_login.mk)   # first line of the device's product makefile
```

with `packages/apps/PcLogin` in the tree. User 0 becomes the login screen; the first boot creates the
first user and runs the setup wizard in it. `DESIGN.md`, "Login screen", has the details.

## Power keys

The framework overlay makes the lid sleep the PC (`config_lidControlsSleep`) and a short press of
the power button sleep it (`config_shortPressOnPowerBehavior` 1). Settings > System > Power (branch
`pc` of `packages/apps/Settings`) changes both, sets the performance mode and the battery charge
limit; the `pc` branch of `frameworks/base` adds the power menu and shut down short press behaviors,
keeps a docked laptop awake with its lid closed and moves existing installs to the sleeping lid.
`config_pcDeepIdleOnUserSleep` (declared by the `pc` branch of `frameworks/base`) puts the PC in
deep doze as soon as the lid, the power button or a sleep key sleeps it, also on the charger, so
background wake alarms no longer resume it from S3; a screen timeout keeps the normal doze.
As on Googlebooks, `com.android.server.deviceidle.quick_doze_on_lid_close` (flag value in `flags/`) puts a PC that
stays awake with its lid closed into quick doze, `device_idle_quick_doze_delay_to_ms` 0 starts quick doze as soon as
the screen is off instead of a minute later, and `config_jobSchedulerInactivityIdleThresholdOnStablePower` 900000
runs the jobs that wait for an idle PC after 15 minutes without use on the charger instead of 31.

## Flag values

`pc_ui.mk` adds `flags/release_config_map.textproto` to `PRODUCT_RELEASE_CONFIG_MAPS`. Its
`release_configs/cp2a.textproto` contributes `aconfig_value_set-pc-ui-cp2a` to the `cp2a` release
config defined by `vendor/lineage/release`; the release config tool appends it after AOSP's and
LineageOS's value sets, so these values win. The folder is not one of the `vendor/*/*/release`
folders the build discovers on its own, so other products in the tree are not affected.

Check the result without building:

```sh
out/release-config -map build/release/release_config_map.textproto \
    -map vendor/lineage/release/release_config_map.textproto \
    -map vendor/pc/ui/flags/release_config_map.textproto \
    -product lineage_pc_x86_64 -release cp2a -variant userdebug -out_dir /tmp/rc -json -quiet
grep -o 'aconfig_value_set-pc-ui-cp2a' /tmp/rc/*.varmk
```

One value turns a flag off: `com.android.wm.shell.disable_bubble_anything_desktop_windowing`
(#357). cp2a enables it, and it hides Bubble Anything on every display that supports desktop
windowing, so on a PC the long-press menu of an app icon (home, All Apps, taskbar) had no
**Bubble** item and apps could not be dragged into the bubble bar. With it off, the app opens as
a bubble under WM Shell's bubble root task, never as a freeform window.

`flags/aconfig/cp2a/com.android.systemui/scene_container_flag_values.textproto` is kept apart:
it switches SystemUI to the scene container, which the desktop status bar and the shade popups
need, and is the first file to drop if LineageOS's SystemUI changes do not work with it.

`flags/aconfig/cp2a/com.android.server.usb.flags` and `android.hardware.usb.flags` turn on the desktop USB code
AOSP already has: `enable_usb4`/`enable_usb4_tbt` start `Usb4Manager`, whose policy engine
(`frameworks/base/libs/usb4`, `libusb4_policies_jni`) authorizes Thunderbolt and USB4 devices while the PCI tunnels
switch is on, someone is logged in and the screen is unlocked; `enable_pci_tunnel_control` shows that switch in
Settings > Connected devices > USB (off until the person turns it on, admin users only);
`enable_persistent_usb_device_permissions` adds "Always allow" to an app's USB permission dialog;
`enable_usb_capabilities_reporting` takes the USB HAL's static port information. The USB-C ports come from the
device's USB HAL (`usb/hal` in device/pc/pc_x86_64).

## Wallpapers

`wallpapers/` is a resource-only app (`PcWallpapers`) that adds an **Unsplash** category with 24 wallpapers to
Styles & wallpapers. The picker reads its partner customization receiver and `res/xml/wallpapers.xml`; each wallpaper
shows the photo title and "Photo by <name> on Unsplash", and the photo's Unsplash page opens from the preview.
The picker uses only one partner customization package, so `PcWallpapers` overrides LineageOS's `Backgrounds` and
shows its 11 wallpapers as a **LineageOS** category; the images come from the `Backgrounds` build output
(`PcWallpapers_lineage_res` in `wallpapers/Android.bp`), not from copies here. Every `<category>` in
`wallpapers.xml` needs an `id`: without one the picker drops all of these categories. The
default wallpaper is the capybara photo by haki ost (Unsplash License), in `default-wallpaper/`, set through `ro.config.wallpaper`. The photos are by Luca Micheli, Martin Martz and Plufow Le Studio, free to use under the
[Unsplash License](https://unsplash.com/license), selected by davewuk in issue #264. `wallpapers/CREDITS` lists every
image with its photographer and link. Each JPEG also carries the photographer in its EXIF (Artist, Copyright,
ImageDescription) and XMP (dc:creator, dc:rights); the pixels are the originals, untouched.

## Scrolling in our apps (compose/)

Compose lists and pages ignore a drag with the mouse (foundation's `Scrollable.kt` turns dragging off
for `PointerType.Mouse`), while framework lists scroll with it. `PcUiCompose` puts that back for the apps
under `packages/apps/Pc*` and `CapivaConnect`, and adds a scrollbar:

| API | What |
|---|---|
| `Modifier.desktopVerticalScroll(state)` / `desktopHorizontalScroll(state)` | In place of `verticalScroll` / `horizontalScroll`: the Compose scroll, a mouse drag and a scrollbar |
| `Modifier.desktopScroll(lazyListState)` / `desktopScroll(lazyGridState)` | In a lazy list's or grid's modifier, with the state the list uses |
| `Modifier.mouseDragScroll(state, orientation)` | Only the drag: a primary button drag (mouse, or touchpad click and drag) past the touch slop moves the content like a finger and flings on release. Drags a child takes first stay with it (text selection, sliders, dragging items, selection rectangles) |
| `Modifier.scrollbar(adapter, orientation)` | Only the bar, with `rememberScrollbarAdapter(ScrollState / LazyListState / LazyGridState)`: thin, onSurface color (light and dark), shows while scrolling or while the pointer moves over the container, hides after a second; wider under the pointer, the thumb drags and a click in the track moves a page |

Apps add `PcUiCompose` to `static_libs`. Places where a drag already means something else keep it: the
file list and grid of Files (selection rectangle, drag and drop) and the text editor and text viewer
(text selection) only get the scrollbar.

## Tests

```sh
cd vendor/pc/ui/tests && python3 -m unittest
```

They check that every overlaid resource exists in its target package (also when it is declared
only on the project's `pc` or `flags2` branch, before that branch is checked out), that every config
the `flags2` branches add is switched on by an overlay, that no Googlebook flag is left unclassified
or undone, that every flag value
names a flag declared in the tree, that the release config wiring is in place, and that the
overlays carry Googlebook's values. `ANDROID_BUILD_TOP` points at the tree (default: three
folders up).

## Screenshots

Taken in QEMU/KVM at 1920x1080 from the live ISO.

![Desktop with the taskbar.](docs/screenshots/03-desktop.png)

Desktop with the taskbar.

![Quick settings as a panel under the status area.](docs/screenshots/04-quick-settings.png)

Quick settings as a panel under the status area.

![Notifications next to the clock, with the timer chip in the same area.](docs/screenshots/05-notifications.png)

Notifications next to the clock: the app icons in the status bar open the panel, and ongoing activities like a timer sit in the same area.

![App menu opened from the taskbar.](docs/screenshots/06-launcher.png)

App menu opened from the taskbar.

![Calendar opened from the clock.](docs/screenshots/07-calendar.png)

Calendar opened from the clock.

![Screen capture, region mode.](docs/screenshots/09-screen-capture.png)

Screen capture, region mode.

![Keyboard shortcuts.](docs/screenshots/16-shortcuts.png)

Keyboard shortcuts.

## License

Apache License 2.0, see [LICENSE](LICENSE). Copyright 2026 Mateus Seiboth. Third-party code keeps its own
license (see Credits).

## Credits

- [LineageOS](https://lineageos.org) ([GitHub](https://github.com/LineageOS)): the base system and build this is part of.
- [Android Open Source Project](https://source.android.com): the platform, its APIs and build system.
- The overlays and flag values configure AOSP's own desktop windowing, SystemUI and Launcher3 code.
- [BlissOS](https://blissos.org) ([GitHub](https://github.com/BlissOS)) and the [Android-Generic Project](https://github.com/android-generic): the approach to running Android on PCs that this project follows.

Thanks to everyone behind these projects. Files taken from them keep their original licenses and copyright notices.
