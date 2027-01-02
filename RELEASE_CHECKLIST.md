# Pooks 1.0.0 release checklist

This checklist is the release gate for the first public build. A green debug build is not a substitute for a signed release build or device testing.

## 1. Signing and build artifacts

- [ ] Create a dedicated release upload keystore locally. Keep the keystore and passwords private and backed up securely.
- [ ] Never commit the keystore, passwords, or encoded keystore to the repository.
- [ ] Add these GitHub Actions repository secrets:
  - `RELEASE_KEYSTORE_B64`: Base64-encoded release keystore.
  - `STORE_PASSWORD`: keystore password.
  - `KEY_PASSWORD`: password for the `upload` key alias.
- [ ] Confirm the keystore contains the `upload` alias.
- [ ] After the release secrets are configured, merge the approved release changes into `main`. The main-branch workflow builds a signed APK and Android App Bundle (AAB).
- [ ] Download and archive the signed artifacts. Verify the APK installs and the AAB passes Play Console's upload checks.
- [ ] Back up the release keystore separately. Losing it can complicate future updates.

## 2. Firebase configuration

- [ ] Confirm the Firebase Android app is registered with the exact application ID `Com.pooks`.
- [ ] Register the SHA-1 and SHA-256 fingerprints for the release signing certificate in Firebase.
- [ ] Confirm Google Sign-In and Phone Authentication are enabled only if those sign-in methods are intended for launch.
- [ ] Confirm Cloud Firestore is enabled and the repository's `firestore.rules` are deployed to the intended database.
- [ ] Verify account deletion removes the Firebase account and the user's synced library metadata.
- [ ] Test Guest Mode separately from signed-in sync.

## 3. Privacy, deletion and store listing

- [ ] Verify `https://pooks-reader.app/privacy` is live, public, mobile-readable, and accurately describes Firebase Authentication, Firestore sync, local book files, third-party services, retention, and contact details.
- [ ] Verify `https://pooks-reader.app/delete-account` is live and lets a user initiate deletion without requiring the app to be installed.
- [ ] Ensure the privacy policy identifies Pooks and provides a working privacy/support contact.
- [ ] Complete Google Play's Data safety form based on the actual app and SDK behaviour; make it consistent with the privacy policy.
- [ ] Complete the Play Console account-deletion URL field and provide the privacy-policy URL.
- [ ] Prepare store listing text, screenshots, app icon, content rating, target audience and support contact.
- [ ] Confirm the app's data collection, sharing and deletion disclosures before publishing.

## 4. Device and functional testing

- [ ] Test a clean install and an upgrade install on Android 12 (API 31) or newer.
- [ ] Test on both 32-bit ARM and 64-bit ARM devices where available.
- [ ] Test sign-in, sign-out, Guest Mode, sync, account deletion and recovery from network errors.
- [ ] Test Gutendex catalogue search, pagination, empty results and service failures.
- [ ] Test Gutenberg EPUB/PDF downloads, interrupted downloads, retry, validation and offline reading.
- [ ] Test local EPUB/PDF import, reading-position restore, continuous scrolling, bookmarks, search, read-aloud and the draggable reader menu.
- [ ] Test bookshelf covers on narrow and wide screens, including missing or unavailable cover images.
- [ ] Test TalkBack labels, font scaling, dark mode, rotation and system back navigation.
- [ ] Confirm the app does not crash when optional Firebase services are unavailable.

## 5. Release decision

Do not publish until all mandatory checks above are complete, the signed release build succeeds, and the privacy and account-deletion URLs have been independently verified. Record the final version code, version name, signing-certificate fingerprints, build run and release commit with the release notes.
