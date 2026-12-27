<p align="center">
  <img src="docs/browser-icon.svg" width="128" alt="Flux Browser app icon">
</p>

<h1 align="center">Flux Browser</h1>

<p align="center">An Android browser with a customizable home screen, a floating toolbar and optional Firefox extensions.</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 10 or newer">
  <img src="https://img.shields.io/badge/Version-2.2.6-2059F6?style=flat-square" alt="Version 2.2.6">
  <img src="https://img.shields.io/badge/Firefox%20extensions-Optional-FF7139?style=flat-square&logo=firefoxbrowser&logoColor=white" alt="Firefox extensions optional">
</p>

<p align="center">
  <a href="https://github.com/jackson177/FluxBrowser/releases/download/v2.2.6/Flux-2.2.6.apk"><img src="https://img.shields.io/badge/Download-Lite%202.2.6%20%C2%B7%2011.0%20MB-2059F6?style=for-the-badge&logo=android&logoColor=white" alt="Download Flux Browser Lite 2.2.6, 11.0 MB"></a>
</p>

<p align="center">
  <a href="https://github.com/jackson177/FluxBrowser/releases/tag/v2.2.6">Engine APKs and checksums</a> ·
  <a href="docs/2.2.6.md">Changelog</a> ·
  <a href="https://github.com/jackson177/FluxBrowser/issues">Report an issue</a>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#start-here">Install</a> ·
  <a href="#features">Features</a> ·
  <a href="#installing-and-using-extensions">Extensions</a> ·
  <a href="#build-this-version">Build</a>
</p>

## Screenshots

<table>
  <tr>
    <td align="center" valign="top" width="33%">
      <a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="250" alt="Home screen in Flux Browser"></a><br>
      <strong>Home</strong><br>
      <sub>Your shortcuts and sections.</sub>
    </td>
    <td align="center" valign="top" width="33%">
      <a href="docs/screenshots/tabs.png"><img src="docs/screenshots/tabs.png" width="250" alt="Tabs screen in Flux Browser"></a><br>
      <strong>Tabs</strong><br>
      <sub>See every open tab at a glance.</sub>
    </td>
    <td align="center" valign="top" width="33%">
      <a href="docs/screenshots/saved.png"><img src="docs/screenshots/saved.png" width="250" alt="Saved screen in Flux Browser"></a><br>
      <strong>Saved</strong><br>
      <sub>Bookmarks and reading list.</sub>
    </td>
  </tr>
</table>

<details>
<summary><strong>See 2 more screenshots</strong></summary>
<br>

<table>
  <tr>
    <td align="center" valign="top" width="33%">
      <a href="docs/screenshots/menu.png"><img src="docs/screenshots/menu.png" width="250" alt="Menu screen in Flux Browser"></a><br>
      <strong>Menu</strong><br>
      <sub>A full tab for pages, tools and settings.</sub>
    </td>
    <td align="center" valign="top" width="33%">
      <a href="docs/screenshots/shape.png"><img src="docs/screenshots/shape.png" width="250" alt="Button shape screen in Flux Browser"></a><br>
      <strong>Button shape</strong><br>
      <sub>Choose the shape and size of New tab and Search.</sub>
    </td>
  </tr>
</table>

</details>

Captured on a clean Android 14 emulator.

## Start here

Already using 2.2.4 or 2.2.5? Install the matching edition over your current app.

Flux Browser 2.2.6 requires **Android 10 or later**. Download **one APK**.

> **Fresh installation required if you have 2.2.3 or an older build signed with a different key.** Android blocks updates across these signing keys. Before uninstalling, export what you need and check that your backup works. Uninstalling erases local data. Some data, including sign-ins, may not be transferable.

Signing certificate SHA-256 `28d87c7f6e610ef8ef1973ad7ccc4a6d64d79ee6c5d2933b86f1a09b5c75c685`

**Lite** uses Android System WebView. You can add Firefox later through **Menu → Extensions → Online → Get Firefox engine**. The larger APKs include Mozilla GeckoView for Firefox tabs and extensions from the start.

| Edition | Download size | Device |
| --- | ---: | --- |
| [Lite · recommended](https://github.com/jackson177/FluxBrowser/releases/download/v2.2.6/Flux-2.2.6.apk) | 11.0 MB | All supported devices |
| [Bundled Firefox engine](https://github.com/jackson177/FluxBrowser/releases/download/v2.2.6/Flux-2.2.6-Engine-x86_64.apk) | 116.3 MB | x86_64 |
| [Bundled Firefox engine](https://github.com/jackson177/FluxBrowser/releases/download/v2.2.6/Flux-2.2.6-Engine-armeabi-v7a.apk) | 108.3 MB | armeabi-v7a |
| [Bundled Firefox engine](https://github.com/jackson177/FluxBrowser/releases/download/v2.2.6/Flux-2.2.6-Engine-arm64-v8a.apk) | 111.2 MB | arm64-v8a |

## Features

- Discover and Watch use connected filters. Home shortcuts shuffle their badge shapes when you reopen the app.

- Tap **Menu** in the dock to open a full tab. Back returns to your previous screen.
- Choose the [New tab and Search shape and size](docs/screenshots/shape.png) in **Appearance → Navigation**. The shape also applies to the floating web address bar. The Home field has its own shape in **Appearance → Home screen**.

- Long-press Home's background to arrange shortcuts and sections. Switch between Pinned and Matches without shifting the page sideways.
- Open Tabs to see the overview zoom from the selected tab. Long-press the Tabs button to reopen a closed tab.
- Use **Menu → Save** on a page, then open **Saved** to switch between Bookmarks and Reading list.
- Under **Appearance → Navigation**, enable the floating bar. If it covers a website's fixed controls, use Immersive mode.

## Choose an edition

Build 46 is the lightweight edition. Standard tabs use Android System WebView. Flux themes, custom rules and filter lists work without an additional engine. Existing Firefox tabs open a placeholder with a choice to install the engine or open a separate WebView copy. Firefox sign-ins and add-ons stay inactive until the engine is installed. If you clear browsing data in this edition, deletion of earlier Gecko site data is queued until Gecko is available again.

Build 47 adds the Firefox engine. In the Personal profile open Menu → Extensions → Online → Get Firefox engine. Allow at least 300 MB of free space and additional room for Android to install the app. Flux downloads the matching archive from Mozilla, verifies it, prepares a signed update in private cache and asks for Android confirmation. If Android requires permission to install from Flux, return to Online after granting permission and select the saved update. You can disable that permission after installation. Reopen Flux from the app icon when finished.

The engine replaces the app in place. It cannot be removed as a separate feature. Build 46 cannot install over 47 as a normal update. For a direct install use the matching build 47 APK for arm64-v8a, armeabi-v7a or x86_64. A future update must have a higher version code and the same certificate.

## Installing and using extensions

From Personal, open Menu → Extensions → Online. Select Install, inspect site access, permissions and data collection, then choose Allow if you trust the publisher. Flux checks Mozilla's live Android metadata against each catalog ID. GeckoView handles package downloading and signature checks. Install one primary ad blocker at a time. The other categories appear under All 20 add-ons.

Choose Extension tabs by default for future Home searches and new tabs. Use Menu → Open in extension tab to copy a page into the extension engine. The puzzle piece in the address bar opens add-on controls. Installed offers enable, disable, update, settings when available and removal.

Extension tabs have their own cookies and sign-ins. They share the Personal tab list, bookmarks and browsing history. They are excluded from Incognito, Quick pages and other profiles. Standard WebView tabs retain the existing custom styles, filter lists, split view and WebView-specific tools. Authenticated downloads, pop-ups and some extension APIs may behave differently. Signed listing access does not guarantee every feature works in this browser. Chrome packages and arbitrary local XPIs are unsupported.

## Build this version

<details>
<summary>Show details</summary>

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
    java -cp build/verify dev.fluxwave.browser.VerifyEngine ../archives ../dist ../dist/Flux-2.2.6.apk

</details>

## How the update works

<details>
<summary>Show details</summary>

The full build uses GeckoView. The packaging script checks the exact Mozilla archive hash, substitutes the architecture-specific omni.ja, aligns and signs the APK, and compares all compressed native libraries against that archive. The generated plans refer to ranges in the matching Mozilla download, shared images, and compressed copies of remaining signed APK bytes. These include the full edition's Java bytecode and public signature. No private signing material goes into either edition.

The lightweight app checks the archive before reading it and validates the reconstructed APK digest, package, version and signer before offering Android installation. It does not load downloaded code into the running app. Cached updates can be removed from the engine prompt. The full build removes the engine installer on launch. If Mozilla changes or removes the pinned version, use the matching direct APK or ship a new release with updated pins and fresh plans. Regenerate all plans after any change to the full APK, signing key or engine version. Keep version codes synchronized with the package checks and cache filenames.

</details>

## Dependencies

<details>
<summary>Show details</summary>

GeckoView 162.0.20261214154921 is distributed by Mozilla under MPL 2.0. The corresponding source revision is https://hg.mozilla.org/releases/mozilla-release/rev/fdd738b6e67272b321ff9d63b5fe032badd32d90 and the source artifact is https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/162.0.20261214154921/geckoview-162.0.20261214154921-sources.jar . See https://mozilla.org/MPL/2.0/ for license terms. No third-party XPI packages are included.

</details>

[Earlier release notes and build history](docs/previous-releases.md)
