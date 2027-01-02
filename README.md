# Pooks

A calm, tactile Android book reading app built with Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Readium Kotlin Toolkit, and Firebase.

## Features
- **Cover-based bookshelf** with local-first and remote-fallback portrait covers, reading progress, downloaded status, spring animations, sorting, drag/reorder, and long-press actions (View Info, Move, Remove with Undo, Delete downloaded file).
- **3D book opening animation** from the tapped cover with a gentle float, 1.5 s triangular pulse loader, 10 s timeout Retry/Back, and smooth Back reversal.
- **Add-book discovery flow** (`+`): floating panel for Genre → Author → Books with infinite scroll, "Free to download only" filter, "On your shelf" badges, global title/author/ISBN search, and transient "Skip to popular books" buttons.
- **Data sources (no API keys required)**: Gutendex for live Project Gutenberg catalogue search, subjects, languages, summaries, popularity and format links; Project Gutenberg for the actual EPUB/PDF files; Open Library for general book discovery, covers, subjects, ratings and work details; plus Standard Ebooks and Wikisource. Gutenberg downloads are stored locally and opened with Readium. *(Note: The StoryGraph is not integrated because it does not offer an official public API.)*
- **Downloads & import**: WorkManager background downloads with notifications, Wi-Fi-only toggle, free-space check, atomic temp files validated by Readium, SAF picker + "Open with" intents for EPUB/PDF, and metadata editing before saving.
- **Offline reader (Readium 3.4.0 + PDFium)**: Full-screen distraction-free EPUB & PDF reading with continuous vertical scrolling by default, a draggable floating reader menu, exact last-position restore, bookmarks, highlights/notes, table of contents, in-book search, brightness slider, keep-screen-on, EPUB typography/theme/scroll + Android `TextToSpeech` read-aloud, and PDF pinch/double-tap zoom, page scrubber, fit-to-width, and dim mode.
- **Launch & Auth**: SplashScreen → revolving 3-circle ring (0.8 s min, 8 s max) dispersing smoothly into Login or Home; Google Sign-In via Credential Manager, India-only (`+91`) Phone Number OTP sign-in via Firebase Authentication, Guest Mode with automatic deduplicating merge (last-write-wins), and zero-config resilience.
- **Sync scope**: Only library metadata, shelf order, bookmarks, highlights, and reading progress sync to Firestore—book files never leave the device.
- **32-bit & 16 KB aligned**: Configured for `armeabi-v7a` and `arm64-v8a` with uncompressed 16 KB-aligned native `.so` libraries, RGB_565 bounded Coil memory cache, and prompt bitmap recycling.

## Setup & Configuration

### 1. Firebase & `google-services.json`
1. Create or open your Firebase project in the Firebase Console.
2. Register the Android app with the exact package name `Com.pooks` (case-sensitive), matching `applicationId` in `app/build.gradle.kts` and the client entry in `app/google-services.json`.
3. Download the configuration for the `Com.pooks` Android app and place it at `app/google-services.json`.
4. Ensure your debug and release signing certificate **SHA-1** and **SHA-256** fingerprints are registered under **Project Settings → Your Apps → Android**.
   - Debug keystore fingerprints:
     ```bash
     keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
5. Enable **Cloud Firestore** (Enterprise/named database matching `app/src/main/res/values/firebase_applet_config.xml`) and deploy `firestore.rules`.

### 2. Google Sign-In
- In Firebase Console → **Authentication → Sign-in method**, enable **Google**.
- Ensure the Web Client ID (`client_type: 3`) is present in `google-services.json` so Gradle automatically generates `R.string.default_web_client_id`.

### 3. Phone Number Sign-In (India `+91` only)
1. In Firebase Console → **Authentication → Sign-in method**, enable **Phone**.
2. Ensure both **SHA-1** and **SHA-256** signing fingerprints are registered for Play Integrity / SMS verification.
3. Optional: add test phone numbers (e.g. `+919999999999` with a fixed 6-digit OTP) in Firebase Console during development to avoid SMS quota limits.
4. No SMS provider keys are needed inside the app code—Firebase Authentication handles SMS delivery directly.

### 4. Zero-Config Guest Mode
- Without Firebase sign-in, Pooks runs cleanly in **Guest Mode** with full offline import, discovery (Gutendex / Open Library / Standard Ebooks / Wikisource), downloads, and reading support.

## Legal & Account Deletion
- In-app Privacy Policy is available under **Settings → About → Privacy Policy**.
- Web privacy policy URL: `https://pooks-reader.app/privacy`
- Web account deletion URL: `https://pooks-reader.app/delete-account`
