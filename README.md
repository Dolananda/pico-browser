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
