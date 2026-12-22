# Flux 2.2.2 checks

Both editions completed release builds and vital lint with JDK 25. Android Gradle Plugin 9.2.1 warns that its tested compile SDK is 37.0. This project uses 37.2. Release checks verified build numbers 38 and 39, package identity, ZIP alignment and continuity with the Flux 2.2.1 certificate.

VerifyEngine reads the signed lightweight APK's assets and the three architecture-specific Mozilla archives. It checks exact byte equality against each signed engine APK, a modified download, a modified output file and cancellation during assembly. See README.md for commands.

For a visual check, open a page with a contrasting background in standard and Firefox tabs. Verify the page continues behind the navigation pill, with no full-width blank strip. Try the bottom address bar, navigation labels, automatic hiding, split view and Immersive mode. Check fixed bottom buttons with Immersive mode enabled.

On Home, use a home photo with the floating bar and switch between gesture and three-button Android navigation. Check the dock and bottom search field in portrait, landscape and with a keyboard open. Turn off the floating bar to check the normal dock. Scroll Matches, wait for a refresh and compare edge and center cards with Latest headlines. Check long team names and live scores.

The checks do not exercise Android installation, network transport on a phone, running add-ons, restored profiles or the UI. Check Android's unknown-source flow, cancelling the installer, a fresh install and updating from 2.2.1 on a device before wide distribution.

# Flux 2.1 checks

The release built with Gradle 9.4.1, Android Gradle Plugin 9.2.1 and JDK 25. The plugin reports that its tested SDK level is 37.0. This build uses platform 37.2 for GeckoView. The release build and vital lint tasks passed. Verified signing certificate continuity from 2.0.2, APK alignment, application ID, build 33, Android 10 minimum, Gecko libraries and catalog assets.

Compared all 20 catalog IDs to Android-compatible Mozilla API responses and checked the download URL format. Matched three downloaded packages (uBlock Origin, AdGuard AdBlocker and Adblock Plus) against the SHA-256 values in Mozilla metadata. Inspected manifest and signature file presence. GeckoView performs the actual signature validation during installation.

No Android UI, installation, performance, live blocking or extension actions were tested on a device. For device validation, check granting and rejecting permissions, opening a page in each engine, extension controls, persistence, private browsing exclusion and removal.

# Flux 2.0.2 checks

Run the parser checks on a JDK with Java 11 or later.

    javac -encoding UTF-8 -d out/checks src/OnlineData.java src/AddonRules.java tests/OnlineDataTest.java
    java -cp out/checks dev.fluxwave.browser.OnlineDataTest

The test also takes a Nord Base16 YAML path followed by optional HaGeZi onlydomains text file paths. The downloaded samples passed with 70,949 pop-up ad domains, 375 Amazon domains, 542 TikTok domains and 8,079 social domains. Only the 374 theme filenames are included as a fallback index. The external data files are excluded.

Device rendering, interactions, update installation and downloads inside Android have not been exercised for 2.0.2.

# Flux 2.0.1 checks

Installed on a local Android emulator. Verified the Home and Navigation Squircle controls, extension shop installation, enable/disable, custom style creation, page application, export UI, and uninstall flows. Automated JVM suites from Flux 2.0 also passed before this UI patch.

# Flux 2.0 checks

On the build host the APK compiled, aligned and passed signature verification. The package and certificate matched 1.9.5. The following JVM suites passed. Android rendering, lifecycle behavior, online AI availability and cross-device storage providers still require device testing.

    javac -encoding UTF-8 -d out/checks src/SyncCipher.java src/PageRanker.java src/Navigation.java src/BackPolicy.java src/Polish.java src/News.java tests/Flux20Test.java tests/Navigation184Test.java tests/Polish185Test.java tests/NewsImageTest.java
    java -cp out/checks dev.fluxwave.browser.Flux20Test
    java -cp out/checks dev.fluxwave.browser.Navigation184Test
    java -cp out/checks dev.fluxwave.browser.Polish185Test
    java -cp out/checks dev.fluxwave.browser.NewsImageTest

# Flux 1.7 source checks

- `python tests/Release17Test.py` passed. It checks the 1.7 manifest metadata and the source wiring for Discover image extraction/caching, the Pinned/Matches selector, horizontal favorite-team fixtures, flat match-card styling, floating navigation transparency, shortcut ordering, the Watch destination and the Tabs New tab FAB.
- With JDK 21, `javac -d /tmp/flux17-test src/News.java tests/NewsImageTest.java` followed by `java -cp /tmp/flux17-test dev.fluxwave.browser.NewsImageTest` passed offline RSS fixtures for `media:content`, embedded description images, `content:encoded`/`srcset` and HTTPS URL validation.
- The full Android application was not compiled or installed in this environment because Android SDK 35 build tools and `android.jar` are not available here. No claim is made about rendering or task behavior on a physical device. Build with `ANDROID_HOME` pointing to an Android SDK containing platform 35 and build-tools 35.0.0, then run `./build.sh`.

# Flux 1.6 checks

The signed APK has SHA-256 4504e99ba6d5983c6d1355f72e8fe2a4b4deadfba04928c64b7bc42cf934b481. Its certificate matches Flux 1.5. Alignment, signing, Release16Test.py and CheckPackage.py passed.

With JDK 21, run python tests/Headings16.py to exercise both defaults and all four combinations. The test uses a recording layout with simulated Android views. It checks the complete heading rows, their icons, content retention and repeated feed updates. The navigation and link regression tests also passed. No device rendering was tested for this version.

# Flux 1.5 checks

APK SHA-256 2aa5b82f96f5371b2e7f7e0e87f876b7aaca0d82ba018d757f5e50163a0eb7fd. Android signing and alignment checks passed. The signing certificate matches Flux 1.4.

Run python tests/Release15Test.py Flux-1.5.apk and python tests/CheckPackage.py Flux-1.5.apk with the actual APK path. Run python tests/Links15.py and python tests/Navigation14.py with JDK 21. These checks passed. The routing tests use a simulated resolver and the layout checks inspect the view creation order and color assignments. This build was not visually tested on a device or tested with installed social apps.

# Flux 1.4 checks

APK SHA-256 1bec9fcae4459eac7aae65a6a37d00d7d5ebf3aa963b816033edb4e34a373b93. Package verification, alignment, tests/Release14Test.py and tests/CheckPackage.py passed. Certificate matches 1.3.

Run python tests/Navigation14.py with JDK 21 to exercise the navigation methods using a counted load stub. Covers pending and completed navigation, tab changes, Google AI URL matching, switching Gemini targets and simulated selection callbacks. This test does not load Google services, render Android UI or exercise third-party sign-in.

# Flux 1.3 checks

Android 11 emulator, 720 × 1500, 290 dpi. APK SHA-256 af46ef96c07f9e864e13631c6d1424731b5ea67c3c50259049902e06dabe7d1c. The APK and 1.2 have the same test certificate. Android apksigner, ZIP alignment, tests/CheckPackage.py, tests/Release13Test.py and tests/Ui13.py passed. The packaged monochrome launcher vector has the same SHA-256 as in 1.2.

- The URL and the Copy link and Share buttons passed a bounds check. Replacing the URL with "and" produced visible offline suggestions. A simulated server response to "mosu" added two suggestions after a rapid change in input. The live endpoint timed out from the build environment.
- The home match card measured 169 px compact, 263 px standard and 316 px large using the same fixture. The test included the light dynamic theme and the default club palette.
- The navigation center used the Gemini action and symbol. Headline card widths and scale stayed equal after a horizontal scroll. Screenshots used local sample feeds, fixture data and a simulated weather reading.
- The emulator does not have Gemini or Weather Today installed. Companion app launches, live Google results and Android 16 device-specific behavior require on-device verification.

# Flux 1.2 checks

The signed APK has SHA-256 05de341dd383693c9a39a99aa8d0e879585e9aed1026596eca8eff277d1139f8. Android apksigner verified the same certificate as 1.0. ZIP alignment and tests/Release12Test.py and tests/CheckPackage.py passed. This archive excludes the original signing key. Local builds generate their own key.

Android 11 emulator checks included HTML bookmark parsing, history JSON deduplication, home and football crest resolution, a headline thumbnail, favorite team filtering, a custom center action, light and dark menus, the address sheet and tab overview. A pull gesture on a local test page produced a second HTTP request. Example data includes cached articles, fixtures and simulated weather. The local test URL is only available on the test system.

The emulator lacked Google Lens. Native Lens launch, live match changes, Google account handoff, the online suggestion service and device-specific navigation contrast on Android 16 need testing on a phone. Chrome transfer is manual. These checks cover selected features and are not a security audit.

# Flux 1.0 checks

- Package dev.fluxwave.browser, version 1.0, code 10. Android 10 minimum, Android 15 target. Signed APK SHA-256 458d4ccf8183c72008eb5cd6ecb25e50e4732d6c7aa4274ca57c57fb7a8cd64f.
- Android apksigner verified the APK and its certificate matched 0.9. ZIP alignment passed. Run python tests/CheckPackage.py out/Flux.apk and python tests/Release10Test.py out/Flux.apk to inspect the built APK. Release9Test.py is specific to the previous version.
- Compiled News.java and Release8Test.java and checked three saved feeds. Publisher, reading estimate and 24 mixed articles passed.
- Tested on a software Android 11 emulator. QA used saved ESPN responses and RSS, a test profile, a synthetic temperature and a simulated live event. These test inputs are excluded from the APK. Score data in screenshots is illustrative.
- No physical-device frame rate or battery measurements, independent security audit, Play Store certification, or end-to-end tests during a real live match. Network responses, weather, OEM navigation colors and animation performance can vary. Android 16 hardware remains untested.
- Final instrumentation loaded 25 Barcelona and 26 Arsenal fixtures and four league events. The picker exposed 473 entries. Removing and restoring a favorite changed the saved count from four to three and back to four. The home pill opened FC Barcelona, switched to Arsenal, and rendered the test score. Turning it off restored Incognito. Weather also appeared with the compact header. Pulling down on Tabs returned to Home.

# Flux 0.9 checks

- Run python tests/CheckPackage.py out/Flux.apk and python tests/Release9Test.py out/Flux.apk. The distributed APK passed both checks, zipalign and apksigner. Its certificate matches 0.8.
- A software-emulated Android 11 device ran the 0.9 instrumentation checks. Two local web pages exercised horizontal address gestures. Swiping right selected the previous page. A downward drag on the open grid resumed that web page. The text-selection handler produced an encoded Google search for a test phrase.
- Screens were exercised with downloaded news and match data. The test loaded 47 match records from five saved responses and covered games with pending kickoff times. The home weather display used synthetic sample data. Fixtures and weather test data are excluded from the APK.
- Live weather, live score changes, system text selection in individual apps, Android Calendar, icon pack compatibility, installing a future APK and Android 16 manufacturer navigation styles still need device checks. The menu was inspected in both themes. The emulator does not establish animation smoothness on a phone.
- A direct scroll-handler test completed the animations explicitly. The 101 px header moved to margin −101 and returned to 0. The dock reached margin −123.

# Flux 0.8 checks

- Android APK signature and ZIP alignment passed. The signing certificate matches the 0.7 release. Package resource inspection passed. The signing key is excluded from the source archive.
- Instrumentation on a software-emulated Android 11 device exercised the lower home positions, scanner chooser, local test pages in split view, Peek, Focus, QR generation and settings screens. The two header positions moved the search field to y=441 and y=572 on the initial 720 × 1500 test. Two local split pages loaded independent titles. The filter read 6,540 distinct bundled domains. A URL cleanup check upgraded HTTP, dropped two tracking keys and preserved the other query key and fragment. The YouTube keyword produced the intended query.
- Release8Test exercised 15 downloaded feeds, 24 mixed results and the reading time calculation. Compile src/News.java and tests/Release8Test.java together and pass local RSS file paths to dev.fluxwave.browser.Release8Test to repeat. The sample reading estimate test can run without feed files.
- Tests used cached RSS, sample profile art and local HTML fixtures. The APK does not bundle QA pages or pretend to have sensor data. Android 11 does not represent all target Android 16 behaviors. These checks do not verify live Google Lens integration, physical camera capture, biometric enrollment, key invalidation, continuing background playback, site compatibility, weather results, promotions or OEM features. This release has had no independent security review.

- The final rerun installed the revised APK and completed instrumentation with code 0. Both search positions measured the same with the bottom search preference set. The no-Lens fallback was visible behind a system-process warning in the software emulator. The warning also obscured other final captures, so the guide uses the earlier unobstructed 0.8 screenshots. The final build adds a Peek resize control and corrects the camera permission flow. Split page titles and link tests passed. The profile chooser was exercised, but the test did not confirm cross-profile separation on a physical device.

# Flux 0.7 checks

- APK signing certificate matches 0.6. Signature, alignment and tests/CheckPackage.py passed. Android 11 emulator accepted an in-place install.
- Instrumentation exercised appearance sections, both alternate pin layouts, tab layouts, a grouped tab selection fixture, a close operation and a local web page. Horizontal scrolling was available and moved 500 px. Reset restored the prior layout. A test JSON export/import round trip restored horizontal layout. A sample QR bitmap decoded into a confirmation sheet. A subdomain of a blocked host matched and a similar unrelated name did not. A local page loaded JavaScript and a full-page capture produced a file in Pictures/Flux.
- The existing feed parser checks passed against eleven downloaded XML files. Four additional Google News RSS searches each yielded 24 parsed stories. Feed responses can change over time.
- A software emulator cannot verify physical device performance, camera resolution, OEM wallpaper rendering, predictive back or vibration. Google Translate, actual downloads, arbitrary websites, live QR camera capture and all combinations of settings have not been validated. Screenshots use cached feed data, a test avatar and example tabs.
# Flux 0.6 checks

- Android 11 emulator upgrade from 0.5 passed. Both certificates match. Package inspection, signature verification and ZIP alignment passed.
- With all eight topics visible at 720 × 1500, both rows ended exactly at the content boundary. Switching to PC gaming changed the topic to index 2 with the same chip view still attached. Hiding PC gaming left Android and Gaming in the mix.
- The restore switch updated preferences, downward search swipe opened Tabs, and all five dock label baselines measured y=1480.
- Tapping AI Mode selected the web screen with the requested Google URL. A live Google response and account eligibility were not tested.
- The emulator shows the fallback ring colors using a sample profile image. Android 12+ wallpaper color selection, device frame pacing and physical touch feedback need device testing.

# Flux 0.5 checks

- Package inspection and zipalign passed. The APK has the same signing certificate as 0.4.
- Android 11 emulator instrumentation measured all five dock labels at y=1480 on a 720 × 1500 display. A simulated swipe down from home search opened Tabs. A separate downward swipe from the web address bar opened Tabs.
- Hiding PC gaming left Android and Gaming in the default mix. Moving the first pin to position three persisted the correct order, then the test restored it.
- The photo result handler received a MediaStore content URI, cropped the selected image to 384 × 384 and displayed it on Home. This test injected the picker result. Device-specific document providers still need manual testing.
- A standard external VIEW intent opened the compact window with a local test URL. The test server received a JavaScript request. Expanding the page opened the full browser.
- Screenshots use a local feed cache and sample profile image in the test environment. No sample images, test activity or test web server ship in the APK. Real device frame timings, default app routing across third-party apps and long-press dragging on a physical touchscreen remain unmeasured.

# Flux 0.4 checks

- The signed version 4 package passes apksigner, ZIP alignment, and the resource and shortcut checks in tests/CheckPackage.py. The signing certificate matches the 0.2 build.
- An Android 11 software emulator upgraded the existing installation in place. The local profile dialog opened. The toolbar swipe opened the tab grid in both docked and floating modes. With two tabs open a short drag retained both and a full drag left one tab.
- A test harness exercised the visit counter with a test origin. Nine fixed pins were present after two calls, ten visible shortcuts after the third, and nine after removing the suggestion. No user-specified website was contacted as part of this test. Availability and content of third-party sites are outside the app's control.
- The home screen test loaded the cache with downloaded RSS and photos in the emulator only. The distributed app has no bundled news. Wallpaper-based colors, OEM icon masking, gesture conflicts on physical devices and full website compatibility remain unverified.

# Flux 0.2 checks

- The signed Android 10+ package has version code 2 and the same signing certificate as 0.1. It installed over 0.1 on the Android 11 emulator. The updated tab switcher opened.
- The parser read eleven downloaded RSS feeds. The live mixed feed test ran on the host using the development network's HTTPS proxy and CA. One source returned invalid XML. The Android fallback succeeded. The resulting 24 headlines interleaved Android Police, PC Gamer and TheGamer.
- Eighteen sample photos across the six Android and gaming feeds measured at least 1920 pixels wide. The app scales images for screen width and memory use. Publisher artwork, availability and resolution vary.
- A separate instrumentation test on Android 11 populated the test cache with actual downloaded feed items and images and opened the home screen in dark mode. Android parsed 24 Android Central stories, 24 PC Gamer stories and 10 TheGamer stories. The APK contains no sample stories or test images.
- No end-to-end public internet feed test on a physical device. Article retrieval inside the emulator, Android 12+ dynamic colors, private data cleanup, device integrations and full site compatibility remain unverified.



