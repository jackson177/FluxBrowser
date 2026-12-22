# Flux 2.2.2 for Android

Flux 2.2.2 uses the same Android package as 2.2.1. Both editions require Android 10 or later. Install over the existing app to retain app data. Uninstalling erases it.

## Home and navigation

Enable Floating bar in Appearance → Navigation to let the home background extend behind Android's navigation area. Websites now extend behind the pill in both browser engines. The pill sits 6 dp above the system navigation area. If you choose a bottom address bar, it floats above the pill. For sites with fixed bottom buttons obscured by the pill, use Immersive mode. The bottom search field and New tab button keep their clearance above system controls. The Matches pane uses the same 270 × 124 dp cards and horizontal scrolling as Latest headlines. Refreshing scores preserves the horizontal offset. Other carousel settings are unchanged.

## Choose an edition

Build 38 is the lightweight edition. Standard tabs use Android System WebView. Flux themes, custom rules and filter lists work without an additional engine. Existing Firefox tabs open a placeholder with a choice to install the engine or open a separate WebView copy. Firefox sign-ins and add-ons stay inactive until the engine is installed. If you clear browsing data in this edition, deletion of earlier Gecko site data is queued until Gecko is available again.

Build 39 adds the Firefox engine. In the Personal profile open Menu → Extensions → Online → Get Firefox engine. Allow at least 300 MB of free space and additional room for Android to install the app. Flux downloads the matching archive from Mozilla, verifies it, prepares a signed update in private cache and asks for Android confirmation. If Android requires permission to install from Flux, return to Online after granting permission and select the saved update. You can disable that permission after installation. Reopen Flux from the app icon when finished.

The engine replaces the app in place. It cannot be removed as a separate feature. Build 38 cannot install over 39 as a normal update. For a direct install use the matching build 39 APK for arm64-v8a, armeabi-v7a or x86_64. A future update must have a higher version code and the same certificate.

## Installing and using extensions

From Personal, open Menu → Extensions → Online. Select Install, inspect site access, permissions and data collection, then choose Allow if you trust the publisher. Flux checks Mozilla's live Android metadata against each catalog ID. GeckoView handles package downloading and signature checks. Install one primary ad blocker at a time. The other categories appear under All 20 add-ons.

Choose Extension tabs by default for future Home searches and new tabs. Use Menu → Open in extension tab to copy a page into the extension engine. The puzzle piece in the address bar opens add-on controls. Installed offers enable, disable, update, settings when available and removal.

Extension tabs have their own cookies and sign-ins. They share the Personal tab list, bookmarks and browsing history. They are excluded from Incognito, Quick pages and other profiles. Standard WebView tabs retain the existing custom styles, filter lists, split view and WebView-specific tools. Authenticated downloads, pop-ups and some extension APIs may behave differently. Signed listing access does not guarantee every feature works in this browser. Chrome packages and arbitrary local XPIs are unsupported.

## Build this version

Use PowerShell 7, JDK 25, Node 24, Android platform 37.2 and Build Tools 36.0.0. Set ANDROID_HOME and JAVA_HOME. The Gradle wrapper is pinned to 9.4.1. The first build resolves dependencies. Use a PKCS12 keystore with the same password for the keystore and key. Keep signing materials outside the repository. The default alias is flux. Pass -KeyAlias to both packaging commands if needed.

The source omits generated plans and all signing secrets. From the Flux folder, build the full APKs first. The following sample uses a sibling directory for artifacts and expects the signing key at ../release.p12. Enter your keystore password locally when prompted. Use your own key for a separate installation or the original key for an update.

    ./tools/fetch.ps1 -AarDir ../archives
    ./gradlew.bat assembleRelease -Pengine
    if ($LASTEXITCODE) { throw 'Engine build failed' }
    $env:FLUX_SIGN = Read-Host 'Signing password' -MaskInput
    try {
      ./tools/package.ps1 -Keystore ../release.p12 -OutputDir ../dist -AarDir ../archives
    } finally { $env:FLUX_SIGN = $null }
    ./gradlew.bat assembleRelease
    if ($LASTEXITCODE) { throw 'Light build failed' }
    $env:FLUX_SIGN = Read-Host 'Signing password' -MaskInput
    try {
      ./tools/package.ps1 -Keystore ../release.p12 -OutputDir ../dist -Light
    } finally { $env:FLUX_SIGN = $null }
    javac -encoding UTF-8 -d build/verify light/EnginePackage.java tools/VerifyEngine.java
    java -cp build/verify dev.fluxwave.browser.VerifyEngine ../archives ../dist ../dist/Flux-2.2.2.apk

## How the update works

The full build uses GeckoView. The packaging script checks the exact Mozilla archive hash, substitutes the architecture-specific omni.ja, aligns and signs the APK, and compares all compressed native libraries against that archive. The generated plans refer to ranges in the matching Mozilla download, shared images, and compressed copies of remaining signed APK bytes. These include the full edition's Java bytecode and public signature. No private signing material goes into either edition.

The lightweight app checks the archive before reading it and validates the reconstructed APK digest, package, version and signer before offering Android installation. It does not load downloaded code into the running app. Cached updates can be removed from the engine prompt. The full build removes the engine installer on launch. If Mozilla changes or removes the pinned version, use the matching direct APK or ship a new release with updated pins and fresh plans. Regenerate all plans after any change to the full APK, signing key or engine version. Keep version codes synchronized with the package checks and cache filenames.

## Dependencies

GeckoView 162.0.20261214154921 is distributed by Mozilla under MPL 2.0. The corresponding source revision is https://hg.mozilla.org/releases/mozilla-release/rev/fdd738b6e67272b321ff9d63b5fe032badd32d90 and the source artifact is https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/162.0.20261214154921/geckoview-162.0.20261214154921-sources.jar . See https://mozilla.org/MPL/2.0/ for license terms. No third-party XPI packages are included.

The earlier release notes below describe older builds. Their build scripts and extension limitations have changed.

# Flux 2.0.2 for Android

Build 32 keeps the Flux package name and Android 10 minimum. For an in-place update, use the same signing key as the installed APK.

In Appearance → Navigation, choose Current size (38 dp) or Match Home (32 dp) for the Search pill. The touch area stays the same. Shape is a separate choice. If Search is missing, assign it to a navigation button on that screen.

Menu → Extensions has three tabs. Shop contains built-in styles. Online offers downloads. Installed manages the current profile's extensions.

- Browse and search Base16 reading themes from Tinted Theming. The app refreshes the catalog from GitHub when Online first opens. The bundled filename index comes from tinted-theming/schemes at spec-0.11. Colors are downloaded on demand. Only one downloaded reading theme can be enabled at a time.
- Install HaGeZi domain lists for pop-up ads, Amazon trackers, TikTok trackers or social networks. Update or remove each list in Installed. Enabled lists work locally on embedded requests while site protection is enabled. Reload existing pages after changes. Social network filtering can disrupt sign-ins and feeds.
- Install from link accepts a direct HTTPS URL for a Flux style JSON file of up to 32 KiB. Review the domain and rules before installing. Redirects, executable extensions and Chrome or Firefox add-on packages are unsupported.

Use build.ps1 with the Android 35 SDK, build tools 35.0.0 and a PKCS12 keystore with alias flux. Signing credentials are separate from the source. The build.sh script generates a local test key.

# Flux 2.0.1 for Android

This patch adds independent Rounded and Squircle shapes for the Home search bar and Navigation Search button. Appearance previews update immediately and both values are included in backup import/export.

Extensions are declarative Flux styles. The built-in shop works offline. Custom styles can target a lowercase domain or all websites, use a restricted selector grammar, and use an allowlisted set of CSS properties. Flux JSON packs can be imported and exported. Extensions run only on regular web tabs with JavaScript enabled. They do not run in Incognito or quick pages. Chrome and Firefox packages and executable scripts are unsupported.
# Flux 2.0 for Android

Build 30 updates Flux 1.9.5 in place when signed with the same certificate. The Android package is dev.fluxwave.browser. Android 10 or later is required.

## Using the new features

- In Settings, open Browser profiles to switch between five profiles, set your profile color and startup preference, or edit a name or photo. Open in another profile passes the current URL to the chosen profile. Login cookies stay separate.
- Settings → Encrypted sync merges bookmarks and reading lists by URL. Create a file on a read/write document provider, then select the same file on another device. Wait for the provider to finish uploading between devices. Deletions do not propagate. The passphrase is required each time. Use a long unique passphrase. The file is limited to 8 MiB and uses authenticated AES-256-GCM with a random salt and nonce and PBKDF2-HMAC-SHA256 at 600,000 iterations. Plain JSON export is still available as a separate action.
- Open Flux Assist from a web page for local extractive summaries and keyword-based passage matching. It processes up to 60,000 characters and ranks up to 160 sentences. JavaScript must be enabled to read the page. Google AI Mode is optional. Review the text before sending because the request will enter search history.
- Wide screens from 600 dp use a tab strip, a larger grid, centered sheets and side-by-side split view. Use Flux options → Wide screen layout to choose Compact. Layout follows window dimensions. Hinge sensors are not queried.
- Flux options → Memory use changes the target number of live pages when Automatic Boost is enabled. Pinned and visible pages are protected. Suspended pages reload when opened, so unsaved page state may be lost.

## Building

Use JDK 21 or newer, Android platform 35 and build tools 35.0.0. On Windows run .\build.ps1 -Sdk <SDK directory> -Keystore <private PKCS12 file> from this folder. The signing alias is flux. The shell script produces a test-signed APK. Keep the release keystore separate.

## Earlier releases

# Flux 1.9.5

Flux 1.9.5 includes Downloads 2.0, per-site settings, an expanded privacy dashboard, reading progress and display controls, and automatic tab grouping by site.

# Flux 1.7 for Android

- Discover keeps feed results for six hours between manual refreshes and stores article thumbnails on disk, so switching topic pills does not repeatedly download the same covers. RSS parsing now reads Google News and publisher thumbnails from media tags and embedded description HTML.
- The Home screen can place Pinned and Matches in a two-pill selector. Matches shows a horizontal rail of up to five fixtures for the favorite team. The featured match card uses a flat themed surface rather than a gradient, and the old partial-feed warning below it is removed.
- Shortcut pills can be reordered from Appearance → Home screen. Floating navigation now uses a transparent Android system navigation bar.
- Watch is a new configurable navigation destination for Movies, TV series, Streaming and Trailers. Its stories are cached independently.
- Tabs has a dynamic-color New tab pill. Quick pages are excluded from Android Recents so they do not appear as a second Flux task.

# Flux 1.6 for Android

Open Appearance → Home screen and toggle Show Pinned heading and Show Latest headlines heading independently. Both default to on. Turning either off removes its complete row, including the action icon. The apps and cards remain. The same switches are available while editing Home. Use Menu → Edit shortcuts on Home to manage pins when the pencil is hidden.

# Flux 1.5 for Android

The center navigation pill uses the accent and foreground from 1.3 for Search and other assigned actions. Other selected icons keep the dynamic colors from 1.4.

In Appearance → Pinned apps, turn on Background container to group shortcuts on a rounded surface. This is off by default. It works with grid, horizontal scroll and carousel layouts.

Latest headlines appears above Discover. Topic pills filter the vertical list below them. The headline row uses the For you mix when at least three eligible articles are available. It uses cached mixed headlines when another topic is selected.

Settings → Flux options → Open supported links in apps is on by default for regular browsing. Flux asks Android to open tapped web links with a matching app, including links from pins, bookmarks, history and news. When no app can handle a regular web link, it stays in Flux. The long-press Open in new tab command, address entry, AI Mode, Gemini web and private web browsing stay in the browser. Scripted redirects, subframes and POST submissions do not initiate automatic handoff. Some sites intercept taps with their own JavaScript. Android supported-link preferences and installed app versions affect which links open.

Build with build.sh and Android SDK 35. The source archive omits the original signing key. A self-built APK uses a separate local key.

# Flux 1.4 for Android

Choose Appearance → Navigation → Open Gemini in → Flux • Web to use Gemini inside the current tab. Gemini app remains the default. Assign Gemini or AI Mode to a button in the same settings screen.

On Android 14 and later, dynamic navigation uses Android's secondary container and matching foreground for selected destinations, plus the primary container pair for the persistent center button. Android 12 and 13 use accent tones. Manual colors use contrast-aware tints.

AI Mode tracks Google Search with udm=50 and Google's /ai route. Switching to another page clears the selection. Repeated taps on an active web shortcut preserve the page. The browser reload button is still available.

# Flux 1.3 for Android

Install the signed APK over Flux 1.2. The included source builds a personal Android System WebView browser for Android 10 or newer. Running build.sh with the Android 35 SDK creates a separate local signing key in out. Keep that key private. Self-built packages will have a different signature from the supplied APK.

## Changes

- In Appearance → Home screen, enable Open Weather Today on tap. The weather pill opens com.kokoschka.michael.weather. Hold the pill to edit the city. The option changes tap behavior only. Open-Meteo still supplies the displayed forecast.
- Enable Next match card and choose Standard, Compact or Large. Use dynamic colors for match card follows the Flux palette. This applies to the card on Home. The shortcut under search and the Football hub keep their own layout.
- Pick Appearance → Navigation → Button 3 → Gemini to launch com.google.android.apps.bard from the center pill. Any configurable slot can use Gemini. If either companion app is missing, Flux offers a Google Play link.
- The default full-color launcher icon uses three gradient waves on white. The monochrome path and scale are unchanged. Alternative launcher choices are unchanged.
- Latest headlines uses equal-size cards and free horizontal scrolling. The refresh prompt starts below the site toolbar. Address actions have space below the URL and disappear when the address changes.
- Search keeps the field and submit action above the scrollable results. Local sources include pinned sites, common search prefixes, tabs, history and saved pages. Eligible queries of at least two characters also request Google completions by default. Disable these requests in Settings → Flux options → Send search suggestions to Google. Private browsing skips suggestions.

# Flux 1.2 for Android

This personal build uses Android System WebView and requires Android 10 or newer. Keep WebView up to date.

## Navigation and browsing

The center button keeps its accent pill when reassigned. Tap a navigation destination to expand its indicator from the center. Use Appearance → Navigation to change labels, floating width and actions. The menu extends its surface under Android’s navigation area. Device-specific contrast rules may affect the final color.

Pull down from the top of a page to refresh. Tap the site address to copy, share or edit the URL. The loading line extends to both edges. The selected tab has a 3 dp outline. The home search icon can use a dynamic Google G under Appearance → Home screen.

Normal search uses bookmarks, pins, tabs, history and Google suggestions. Eligible typed search phrases are sent to Google after a short pause unless disabled in Settings → Flux options. Private search omits suggestions. Enable Google Lens in Appearance → Home screen → Shortcut pills. Lens tries the standalone app and Google app. If unsupported, choose Lens on the web or the Flux QR scanner.

## Chrome transfer and PC handoff

Go to Settings → Chrome transfer. Only select your own files. The import reads locally.

- Use Chrome's bookmark manager to export an HTML file. Import it into bookmarks or the reading list. Folder structure is flattened. The HTML import accepts up to 5,000 URLs and 24 million characters per file.
- For history, export Chrome through Google Takeout and unzip it. Select the JSON file containing Browser History. Flux merges the newest 500 distinct web URLs with existing history. Settings, cookies and passwords are excluded.
- To move bookmarks to your computer, export Chrome-compatible HTML and import it in Chrome on the PC.
- To continue a page on the PC, select Menu → Open in Chrome in a regular Flux tab. Use Chrome's own Send to your devices feature or synced tabs with the same account on both devices. This sends that URL to Chrome. Flux has no direct access to Google Chrome Sync.

## Discover, football and weather

The favorite team pill filters Discover articles. Use the home match shortcut or Menu → Football for the schedule. Set the match card above or below Discover under Appearance → Home screen. Headlines use article thumbnails when available.

Light and dark filled weather icons are rasterized from the first v0 set at https://gitlab.com/bignutty/google-weather-icons/-/tree/main/icons/weather/v0. Weather data comes from Open-Meteo. Football assets come from ESPN's soccer team and league directories. Logos belong to their respective organizations. The APK bundles 377 catalog club badges, all 20 competition badges and three additional opponents. For 76 Copa del Rey clubs with unavailable logos the app shows initials. Unlisted opponents may fetch their crest from ESPN.

## Flux 1.0 for Android

Flux is a personal browser built on Android System WebView. It requires Android 10 or newer. Keep the WebView provider updated. The signed APK uses the same personal test certificate as 0.9.

## Weather and shortcuts

In Settings → Appearance → Home screen, enable Weather and choose a city. Weather position has three choices. Keep it in the clock row, place it beside the profile, or put it on the left with Flux Pulse in a circular button beside it. AI Mode stays below search.

## Football

1. Open Settings → My football. Filter Teams or Leagues and type part of a name. Tap a row to follow or unfollow. The home team stays selected until you change it.
2. Tap Home team and choose one of your followed clubs. The optional match pill replaces the Incognito shortcut. You can still open Incognito from Menu or Tabs. Turning the option off restores your prior shortcut choices.
3. Tap the match pill to open Football or hold it to manage favorites. The two lines show abbreviations in home–away order and either the next kickoff in Baghdad time or the score for a live game. The larger match card is optional and uses the same team.
4. Switch between followed competitions and clubs using the top row of Football. The dedicated Barça shortcut remains available in Discover. The catalog contains 453 unique clubs from 20 competitions and reflects the ESPN directory when packaged. League screens show a selection of nearby matchdays. Coverage, live status and final scores depend on ESPN. Scores may be delayed. The app checks roughly once a minute near matches when the relevant screen is visible. Cached schedules away from kickoff can be reused for ten minutes.
5. The club and competition you view are sent to ESPN to retrieve fixtures. Team news uses Google News. The followed list stays in this browser profile. Weather uses Open-Meteo and a manually selected city.

## Release changes

- Shorter sheet transitions, directional tab switching, reduced navigation movement and a smoother logo entrance.
- Shared match requests and disk caching, reusable search rows, background decoding of custom pins, wallpaper reuse, and a single write for session metadata.
- Restores the previous home shortcut configuration when the sports pill is disabled. Keeps player preferences separate for each club. Updates remain manual via Settings → Updates and changelog.

## Flux 0.9 for Android

This is a personal test build for Android 10 and newer. Flux uses Android System WebView. Keep WebView updated.

### Features introduced in 0.9

- In Appearance, open the home section to adjust the centered header, wordmark, motion, search dimensions and controls. Clock, date, weather and next match are independent. Long-press the header or empty space to reorder and resize home sections.
- Weather uses the first Open-Meteo geocoding result for a city you enter. The forecast request uses that city's coordinates. No device location permission is needed. Data from https://open-meteo.com/ and weather icons from Google at https://maps.gstatic.com/weather/v1/ in light and dark variants.
- In Appearance, open the news settings to choose wrapping, compact wrapping, one or two scrolling rows or a carousel. Adjust spacing, shape, icons, animations, headlines and images. Long-press a pin to select a photo or a supported installed icon pack. Pack search shows up to 60 matching entries in drawable.xml or appfilter.xml.
- Open FC Barcelona via Discover or Menu. Football data comes from ESPN and news from Google News. Match times use Baghdad time. Choose a confirmed fixture to create a Calendar event and set the reminder in your calendar. Scores refresh every minute with the club screen in the foreground. Availability and delays depend on the feeds.
- Swipe horizontally over the web address to change tabs. Pull down at the top of Tabs to resume. Automatic hiding of each bar is independent. Android apps that support PROCESS_TEXT can search selected text in Flux.
- Settings → Updates and changelog checks a manually downloaded APK for its package, signing certificate and version. Android handles installation and may require permission. There is no remote update server. The original signing key is excluded. Locally rebuilt APKs with a new key cannot update this installation.
- Android controls the launcher transition. The three-band intro plays on entering Home during startup. Animation speeds follow Flux motion settings. System wallpaper blur depends on Android 12+ and device support.

## Flux 0.8

### Search within reach

Open **Menu → Appearance → Home screen → Header position**. Keep Top left or choose Lower and centered or Centered • extra reach. The centered modes leave the profile at the top, place the Flux logo below it and move search, shortcuts and Discover down together. The header scrolls with the page. Switching back to Top left restores the bottom search preference. Choose Full under Flux logo for the symbol and name.

The QR icon is beside the microphone. **Settings → Flux options → QR scanner** offers Ask each time, Google Lens, and Flux camera. Google Lens opens externally on compatible devices. Install the standalone Lens shortcut if the Google app does not respond. The Flux scanner uses a camera app thumbnail or a selected image and asks before opening decoded links. If camera access is denied, select an image instead.

### Browsing and organization

- Long-press a page link and choose Flux Peek. Use the expand icon to resize, pull down the handle to dismiss or tap the open icon for a full tab. Preview pages share the active profile's cookies.
- Menu → Split view opens a second page below the first. The middle controls swap or dismiss the other page. The main address field and menu apply to the first page. Leaving browsing ends split view and keeps the tabs.
- Use Flux Share QR to display the current URL as a QR code. Avoid displaying private or signed links in public. Add to launcher requests a website shortcut from the Android launcher. It opens in Personal.
- Menu → Flux tools includes Spaces, Pulse, Vault, Offline articles, Privacy dashboard, Previous session, Profiles and Boost. Spaces save snapshots of open URLs and reopen them as named groups. Previous session uses the last nonempty saved list of regular addresses. Form data and in-page state may be lost. Boost releases inactive, unpinned page views. Automatic Boost checks on screen changes and memory pressure.
- Personal, Work and Extra use separate WebView storage and preferences. External links open in Personal. The Incognito window, launcher icons, filter file and system downloads are shared. These profiles are convenience partitions within the same app, not separate Android users.
- Search suggests open tabs, bookmarks and history. Google suggestions require enabling the option in Flux options. Try !yt music, !w Android or !g gaming. Add a custom keyword and an HTTPS search template containing %s under Search shortcuts.

### Discover and Pulse

- Swipe a news card right to bookmark or left to dismiss and reduce that publisher's weight. Personalization is a local sort of the For you feed. The headline carousel uses the current mix. Publisher initials are the fallback when a site icon is unavailable. Reading times use article text when accessible or longer feed excerpts when supplied.
- Open a story and select Flux Focus from the page menu. Use the type icon to change typography and the download icon for a local text-only copy. Open saved text from Flux tools → Offline articles. Offline copies and bookmarks remain until removed separately.
- Pulse combines local picks, Google News headlines and recent gaming and Android searches. Free games lists Steam and Epic offers returned by GamerPower. Availability, eligibility and expiry are controlled by providers. The weather tile stays disabled until a city is supplied. Open-Meteo receives that city and the coordinates it resolves. Flux does not request device location.

### Privacy and controls

- Camera and microphone prompts apply to matching HTTPS origins in regular tabs. Review the origin before granting access. Reset remembered decisions under Privacy dashboard. The privacy counter is local to the current window. HTTPS preference upgrades ordinary HTTP links except local or explicitly ported addresses. Cleaning removes common tracking keys and may affect signed URLs. Banner hiding conceals selected elements without giving consent. These features can miss trackers or affect pages.
- The basic filter includes an AdAway hosts snapshot. Automatic refresh is attempted when opening the browser after a week. Manual update is available under Privacy dashboard. The original file, attribution and license are in assets/adaway.txt. Source https://adaway.org/hosts.txt under Creative Commons Attribution 3.0.
- Flux Vault encrypts individual bookmarks using Android Keystore and requires strong biometrics. It does not erase ordinary browsing history. Losing the device key or changing biometric enrollment can make saved entries inaccessible. Vault contents are excluded from backup. Incognito locking is opt-in under Flux options. This build has not been independently security-audited.
- Press and hold the bottom web address for extra actions. Use Back to leave immersive view. Menu blur, ring and loading motion depend on system support. PiP is requested on leaving a supported full-screen video. Background audio is optional and playback depends on the site and OS. Android can stop playback.
- Flux options includes download destination presets, user agent presets and launcher icons. Changing the icon can move the launcher shortcut. Long-press an empty area of the Android home screen and add the Flux Search widget. It includes search, QR and AI Mode.
- JSON backup primarily covers the earlier bookmark, pin and appearance settings. New 0.8 choices, Spaces, offline text and profiles are not portable through this format.

## Flux 0.7 guide

Open Menu → Appearance. Settings also includes Appearance. The grid remains the default so existing installations retain their layout.

- **Pinned apps** offers Grid, Horizontal scroll and Carousel. The last two snap to item positions. Select size, shape, names, the Add tile and themed icons. Original icons are cached when pinned sites supply favicons. The themed symbol or initials serve as fallback. The pencil on Home continues to manage the actual site list.
- **Colors & shapes** controls system dynamic color, hex accent, ring, corners and background. A custom accent overrides the palette until cleared. Use Choose background photo to load an image. Wallpaper uses the system wallpaper window behind a tint. Availability depends on the launcher and OS. The preview shows selected controls. Changes take effect immediately. Use the reset arrow to revert appearance preferences from the current section and the checkmark to keep them. Replacing the background photo changes the image file immediately.
- **Home screen** sets the search style, placement, logo and action pills. Hold and drag rows in Reorder home sections or use the arrows. Search and the header are separate from the three movable sections.
- **Navigation** controls the five shortcuts, labels, floating bar width, hiding on scroll and web address placement. Pick Menu in another slot to move it. Swipe sideways on the bar for adjacent tabs, up to open Tabs, or down on the upper search field. Hold Tabs to reopen the last closed page and double-tap Home to return to the top. Long-press New tab for private browsing.
- **Tabs** offers grid, list and horizontal carousel. Hold a tab for pin, duplicate, group and close actions. Color-coded groups sort together within pinned and unpinned sets. The carousel reserves horizontal gestures for scrolling. Use X to close. Regular tabs offer brief Undo and up to 30 recently closed page addresses. Restoration reloads the URL and does not restore form state, page history or media playback. Pinned tabs survive disabled session restore. Inactivity checks run on resume and opening Tabs, skipping active and pinned tabs.
- **Discover** lets you choose large cards, compact text or side images, image size, topic order and custom sources. Add an HTTPS RSS 2.0 URL with HTTPS story links under Custom RSS feeds. The Custom pill combines up to 12 sources. Use a story's overflow menu to hide a publisher. Pull down in the feed to refresh. Existing topic choices remain unchanged on upgrade. Enable additional topics in News topics. Valorant, Steam, PC hardware and Android customization use Google News RSS searches. Some feeds supply text only.
- **Motion & touch** controls in-app animation timing, spring easing and system haptic effects. Device policies control vibration strength and some system transitions. Predictive back progress needs Android 14 or later.

## Page tools and data

The page menu includes a text reader, Google Translate, screenshot capture and desktop mode. Reader uses JavaScript and works best with standard article markup. Translation sends the selected URL to Google. Desktop preferences use the site host. The regular browser saves page images to Pictures/Flux. Large captures shrink to fit memory limits. Lazy content and protected video may be missing. Full-document drawing can increase memory use. The QR action uses the device camera app or a selected image, then asks before opening the decoded link. The download list uses Android DownloadManager and refreshes manually.

Settings offers website darkening and a local list of common ad and tracking hosts. This is a basic subresource filter. It can miss ads or interrupt site features. Turn it off and reload if necessary. Website darkening depends on WebView and the page's color scheme.

Settings → Import or export writes unencrypted Flux JSON. Use your own trusted exports only. Bookmarks, reading list, pins, custom feed URLs and common preferences can be transferred. History, cookies, session content, site desktop rules, passwords and photos are excluded. Import restores supplied values and leaves omitted preferences unchanged. This is a personal test build.

## Changes in 0.6

- Home includes a tonal search field, a separate voice button, Google AI Mode and Incognito. AI Mode opens the specified Google Search URL in the current tab. Google's service and account availability determine what loads. Incognito opens the separate private session.
- The home avatar has a two-tone sweep ring. With dynamic color enabled on Android 12 and newer, the ring uses system accent families. The fallback follows the blue and lavender reference.
- Settings, the topic editor and desktop mode use custom Material 3 style switches. Tap the row or the control. The switches change thumb size and interpolate colors as they move.
- Topic rows share unused width between pills. Changing topics keeps the home view in place. Menus animate as a unit and ordinary setting changes preserve scroll position.

## Changes in 0.5

- Swipe down on the home search field or web address bar to open Tabs. The bottom toolbar swipe still works. The five labels share one baseline. Thumbnail capture happens after browsing settles and the feed adds cards in small batches.
- Tap the profile circle to choose, replace or remove a photo. Flux stores a cropped copy in the app’s private files.
- The Pinned pencil opens a reorder sheet. Hold and drag a row or use the arrow buttons. Frequently visited suggestions remain automatic.
- All eight Discover pills are visible by default. Tap the sliders to choose visible topics and customize For you. Leave at least one news source enabled.
- The rounded page progress line is 5 dp thick and fades out when loading completes.
- To open links in a compact window, select Flux as the Android default browser. Tap X to leave or Open in Flux to continue in the full browser. This window uses the regular browsing profile. Apps with their own browser or explicit link handling may bypass Flux. This build handles standard HTTP and HTTPS VIEW intents and does not provide a Custom Tabs service.

## Other controls

- Swipe upward starting on the Flux toolbar above the Android gesture line. This opens the tab grid from either the docked or floating bar.
- Swipe a tab card sideways to close it. A short, slow swipe springs back. The X uses the same dismissal animation.
- The profile circle opens a local profile with an optional display name. It does not connect to an online account.
- Tap Menu to open the grouped bottom sheet. Drag its handle down to dismiss it. Web pages and internal screens have different quick actions.
- The launcher globe is 22% smaller inside the adaptive mask, including the monochrome layer. The in-app logo is unchanged.
- Up to five suggestions follow the manually pinned sites. A host qualifies after three successful top-level loads, including reloads. Links go to the site root. The count stays on the device and skips private tabs. Long-press a suggestion to pin it or reset its count. Clear History to remove all counts, or turn off Show frequently visited sites in Settings to pause counting and hide suggestions.
- Motion follows Android animator settings. Android's navigation area belongs to the system.

## Using Flux

- Tap the search field to enter a phrase or address. Use Settings to change the search provider.
- Use Add to pin websites, and long-press a shortcut to edit or remove it. On the first normal launch after updating, the pin list is replaced once with GitHub and the eight selected sites. GitHub uses its brand mark and the others use themed Material Symbols. Later edits persist. GSMArena and Let’s Enhance use HTTPS. A shortcut only opens its site, with no automatic download or installation.
- Discover opens articles in Flux. By default For you interleaves Android, PC gaming and general gaming. Use the chips to filter or the sliders to manage topics. Refresh requests the latest RSS items. A successful result is cached for 15 minutes. On an error, previously fetched headlines can still be viewed. Images and article content need connectivity. Android Central, PC Gamer and TheGamer use Android Police, PCGamesN and GamesRadar+ as backups respectively. The remaining topics use BBC, with The Guardian as a backup for Technology.
- Use the center plus for a new tab. Long-press it for the separate private window. Use Tabs to search, switch or close pages. Restored pages show an icon until visited. Regular session restoration saves URLs only.
- While on a page, Menu includes Save, Share, Copy link, Reload, Find in page, Desktop site, Pin, Reading list and Print. Downloads go to Android's Downloads manager. File selection, voice recognition and printing use device services.
- In Settings → Appearance choose System, Light, Dark or AMOLED, change shortcut colors, and select Docked or Floating. Android 12+ offers system dynamic colors.
- Private tabs run in a different WebView data directory and skip the regular history and session lists. Close the whole session to request cookie and web storage deletion. This is experimental. Saved items, downloads, external apps and system data may persist. Private mode does not anonymize traffic.

## Limits

No Chrome account sync, proprietary Google Discover, extensions, dedicated password manager or geolocation prompts. Sites requiring those permissions, popup windows, Google sign-in in embedded browsers, DRM or blob downloads may fail. This test build has not been audited for sensitive use. A separate browser engine and security updates are not bundled.

## Rebuild

Install JDK 17 or 21, Android SDK Platform 35 and Build Tools 35.0.0, bash and zip. Export ANDROID_HOME and run `bash build.sh`. The script creates a local test signing key in out/ and produces out/Flux.apk. Keep your key for upgrades. The distributed APK uses a separate test key. A build signed with a different key requires removing the old build, which clears app data.

## Feed smoke test

From this directory, run these commands with a JDK and network access.

    javac -d out/test src/News.java tests/*.java
    java -cp out/test dev.fluxwave.browser.MixedTest
    java -cp out/test dev.fluxwave.browser.NewsTest

The same test accepts eleven local RSS XML file paths in the order in News.feeds.

## Credits

ZXing Core 3.5.3 from the ZXing project is included under Apache 2.0. The license text is in assets/Material-LICENSE.txt. Material Symbols Rounded from Google under Apache 2.0, license in assets. Shortcut marks sourced from Simple Icons v13. Brand names and marks belong to their owners. No affiliation with publishers or brands. The app requests feeds directly from the publishers, with no API keys or intermediary server.




