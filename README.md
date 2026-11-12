# Pico Browser

A tiny, open-source browser for low-end Android phones, modelled on Via: address bar on top, five-button
bottom bar, native start page, bottom-sheet menu. It is a thin shell around Android's own WebView, so it
starts fast and uses little RAM. Every line of source is in this repo.

Requires Android 10 or newer (your Redmi 10A is fine).

## Features

- Via-style layout: back, forward, menu, tabs, home along the bottom
- Address bar with search (DuckDuckGo by default; Brave, Startpage, Qwant, Google, Bing selectable) and
  suggestions from bookmarks and history
- Multiple tabs. Background tabs are freed from memory automatically and restored when you open them
- Ad and tracker blocking (about 6,500 domains, AdAway list), third-party cookie blocking, Do Not
  Track and Global Privacy Control headers, pop-up blocking
- No-trace mode, one-tap Clear data, optional clear-on-exit
- Night mode (UI and pages), desktop mode, no-images mode, text size, find in page
- Bookmarks, history, shortcuts on the start page, share, downloads (system download manager)
- Long-press on links and images: open in new tab, copy, share, save image
- Full-screen video, file uploads, HTTP auth, can be set as the default browser
- The only permission requested is INTERNET (no location, camera, mic or storage access)
- Page requests to other apps (mailto:, tel:, intent:) always ask first and need a tap

## Build the APK

### Easiest: GitHub Actions (no PC tools needed)
1. Create a new GitHub repository and push this folder to it (`git init`, `git add .`, `git commit`, `git push`).
2. Open the **Actions** tab, choose **Build APK**, and run it (it also runs on every push).
3. When it finishes, open the run and download the **PicoBrowser-apk** artifact. Unzip it and install
   `app-release.apk` (allow "install unknown apps" for your file manager or browser).

### Android Studio
Open this folder in Android Studio (Hedgehog or newer, JDK 17) and run **Build > Build APK(s)**, or from a
terminal: `./gradlew assembleRelease`. The APK lands in `app/build/outputs/apk/release/`.

The release build is signed with the auto-generated debug key so it installs directly. That is fine for
personal use. If you want updates to install over each other from different machines, keep one keystore
and add your own signing config.

## Notes

- **Security updates come from Android System WebView**, not from this app. Keep "Android System WebView"
  (and Chrome) updated in the Play Store.
- Safe Browsing (Google's malware check built into WebView) is left at the Android default.
- Blocking is host-based, so it is lighter than full filter lists but won't hide empty ad slots. To refresh
  the list run `tools/update-blocklist.sh`. If a site breaks, turn off "Block ads and trackers" in Settings.
- Not included yet: extensions, sync, per-site permissions (location/camera/mic are simply denied),
  downloading `blob:` links, saving pages offline.

## Project layout

```
app/src/main/java/app/pico/browser/
  MainActivity.kt      tabs, address bar, toolbar, menu, downloads, session restore
  WebClients.kt        page loading, ad blocking, error pages, pop-ups, full-screen video
  Sheets.kt            bottom-sheet menu and list sheets
  SettingsActivity.kt  settings screen
  Prefs.kt, Store.kt   settings, bookmarks, history
  AdBlocker.kt         domain blocklist lookup
  Urls.kt              address-bar input -> URL or search
app/src/main/assets/blocklist.txt   ad/tracker domains
.github/workflows/build.yml         builds the APK in the cloud
```

## Credits

Ad list: AdAway hosts list, https://github.com/AdAway/adaway.github.io, licensed CC BY 3.0.
