# Pico Browser

A tiny, open-source browser for low-end Android phones, modelled on Via: address bar on top, five-button
bottom bar, native start page, bottom-sheet menu. It is a thin shell around Android's own WebView, so it
starts fast and uses little RAM. Every line of source is in this repo.

Requires Android 10 or newer (your Redmi 10A is fine).

## Features

**Browsing**
- Via-style layout: back, forward, menu, tabs, home along the bottom, address bar on top
- Address bar with search (DuckDuckGo by default; Brave, Startpage, Qwant, Google, Bing or your own
  address) and suggestions from bookmarks and history
- Multiple tabs. Background tabs are freed from memory automatically and restored when you open them
- Swipe sideways on the address bar to switch tabs; long-press the tab button for new / close / close all
- Pull down at the top of a page to refresh (can be turned off)
- **Full screen:** hides the address bar, toolbar and system bars. Double-tap the page to show or hide them
- Select text, then tap Search in the selection toolbar to search it in a new tab

**Privacy**
- Ad and tracker blocking (about 6,500 domains, AdAway list), third-party cookie blocking, Do Not
  Track and Global Privacy Control headers, pop-up blocking
- **Per-site settings** (menu > Site settings): allow ads, turn off JavaScript, or always use the
  desktop site, for one site only
- **HTTPS-only mode:** http:// links open as https://; if a site has no HTTPS you get a page offering
  the plain-HTTP version
- No-trace mode, one-tap Clear data, optional clear-on-exit
- The only permission requested is INTERNET (no location, camera, mic or storage access)
- Links to other apps (mailto:, tel:, intent:) always ask first and need a tap

**Tools**
- **Reader mode** (menu > Reader): strips a page down to its article text
- **Save PDF** (menu > Save PDF): uses Android's print screen, choose "Save as PDF"
- **Downloads list** (menu > Downloads): tap to open, X to delete, with progress
- **Userscripts** (Settings > Userscripts): your own JavaScript snippets that run on sites you choose
- **Export / import** bookmarks and settings as a file (Settings > Tools)
- Find in page, share, bookmarks, history, start-page shortcuts, night mode (UI and pages), desktop
  mode, no-images mode, text size
- Long-press on links and images: open in new tab, copy, share, save image
- Full-screen video, file uploads, HTTP auth, can be set as the default browser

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
- Userscripts run after the page finishes loading (not before), so write them to be safe to run twice.
  They are plain JavaScript in the page; they are not browser extensions.
- Pull to refresh can trigger by accident on pages that scroll inside the page (some web apps and
  chat sites). Turn it off in Settings if that bothers you.
- Not included yet: extensions, sync, per-site permissions (location/camera/mic are simply denied),
  downloading `blob:` links, saving pages offline.

## Project layout

```
app/src/main/java/app/pico/browser/
  MainActivity.kt      tabs, address bar, toolbar, menu, downloads, reader, full screen, session restore
  WebClients.kt        page loading, ad blocking, error pages, pop-ups, full-screen video
  Sheets.kt            bottom-sheet menu and list sheets
  SettingsActivity.kt  settings screen
  Prefs.kt, Store.kt   settings, bookmarks, history
  Extras.kt            per-site rules, userscripts, backup/restore
  AdBlocker.kt         domain blocklist lookup
  Urls.kt              address-bar input -> URL or search
app/src/main/assets/blocklist.txt   ad/tracker domains
.github/workflows/build.yml         builds the APK in the cloud
```

## Credits

Ad list: AdAway hosts list, https://github.com/AdAway/adaway.github.io, licensed CC BY 3.0.
