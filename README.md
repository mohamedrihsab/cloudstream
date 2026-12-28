# CloudStream (Unofficial Fork)

> **Unofficial Fork Notice:** This repository (`mohamedrihsab/cloudstream`) is an **unofficial fork** of [recloudstream/cloudstream](https://github.com/recloudstream/cloudstream), maintained by [mohamedrihsab](https://github.com/mohamedrihsab). It is **not** affiliated with, maintained by, or endorsed by the official CloudStream team.
>
> This fork includes an **early-stage native Windows Desktop app** (`:desktopApp`) built with Compose Multiplatform (JVM).

**Warning: By default, this app does not provide any video sources; you have to install extensions or add repositories to add functionality to the app.**

### Downloads

| Platform | Package | Status |
| --- | --- | --- |
| **Windows (x64)** | [CloudStream-4.9.2.exe](https://github.com/mohamedrihsab/cloudstream/releases/download/desktop-v4.9.2/CloudStream-4.9.2.exe) (Installer) | Early Stage (Pre-release) |
| **Windows (x64)** | [CloudStream-windows-x64-portable.zip](https://github.com/mohamedrihsab/cloudstream/releases/download/desktop-v4.9.2/CloudStream-windows-x64-portable.zip) (Portable) | Early Stage (Pre-release) |
| **Windows (x64)** | [CloudStream-4.9.2.msi](https://github.com/mohamedrihsab/cloudstream/releases/download/desktop-v4.9.2/CloudStream-4.9.2.msi) (MSI Installer) | Early Stage (Pre-release) |
| **Android (Upstream)** | [app-prerelease-release.apk](https://github.com/recloudstream/cloudstream/releases/download/pre-release/app-prerelease-release.apk) | Official upstream release |

### Official Cloudstream Downloads
<p align="left"><a href="https://github.com/recloudstream/cloudstream/releases/download/pre-release/app-prerelease-release.apk"><img src=".github/images/download-cloudstream-pre.png" alt="Download Cloudstream Pre-Release" width=430/></a></p>

[![Discord](https://invidget.switchblade.xyz/5Hus6fM)](https://discord.gg/5Hus6fM)


## Table of Contents: 
+ [Windows Desktop App (Early Stage)](#windows-desktop)
+ [About Us:](#about_us)
+ [Installation Steps:](#install_rules)
+ [Contributing:](#contributing)
+ [Issues:](#issues)
  + [Bugs Reports:](#bug_report)
  + [Enhancement:](#enhancment)
+ [Extension Development:](#extensions)
+ [Language Support:](#languages)
+ [Further Sources](#contact_and_sources)


<a id="windows-desktop"></a>

## Windows Desktop App (Early Stage)

This unofficial fork adds a native Windows desktop client located in [`desktopApp/`](desktopApp) built with **Compose Multiplatform (JVM)** and packaged with a bundled runtime (no separate Java install required).

### Current Features
- **First-run setup & simplified themes:** Interactive setup wizard with visual preview cards for 4 themes (Dark, AMOLED, Light, Follow System) and 6 curated accent swatches, improved AMOLED/Dark surface contrast, and optional Reduce Motion accessibility mode.
- **100% On-Device "For You" recommendations:** Privacy-first recommendation engine analyzing local watch history, completion ratio, genres, cast, era, and search history entirely on your machine (`taste_profile.json`) with zero cloud upload, plus incognito search, pause learning, tag/actor muting, and profile reset.
- **Extension & repository support:** Bulk repo URL importer (`repo.json` / `cloudstreamrepo://`) or local `.jar`/`.cs3` plugins with `dex2jar` translation to JVM bytecode (Android plugins requiring WebView or native Android libraries may not load).
- **Desktop navigation & ergonomics:** Collapsible compact icon sidebar (`Ctrl+B`), `Ctrl+Shift+P` Command Palette, preserved tab scroll/filter state, horizontal mouse-wheel scrolling with visible scrollbars, right-click poster context menus, Random Pick discovery, and Home section Load More pagination.
- **Fast, categorized search & rich detail views:** Incremental parallel search with provider picker language/type filters, episode search & Dub/Sub filters, "Play Next Unwatched" + mark-watched-below, online subtitles search & caching, batch season downloads with pause/resume queue controls, and automatic MPV IPC resume-progress tracking.

### Known Early-Stage Limitations
- Unsigned installers (Windows SmartScreen may show a warning on first launch).
- Some Android-only extensions that rely on WebView or native Android libraries cannot run on desktop JVM.
- Video playback launches an external player (MPV or VLC recommended) rather than an embedded player.

### Building Locally on Windows
Requires **JDK 21**:
```powershell
# Run unit tests
.\gradlew.bat :desktopApp:jvmTest

# Build Windows installers (.exe and .msi)
.\gradlew.bat :desktopApp:packageExe :desktopApp:packageMsi

# Build portable app image
.\gradlew.bat :desktopApp:createDistributable
```

All releases for the Windows desktop app are published on the [Releases page](https://github.com/mohamedrihsab/cloudstream/releases).

---

<a id="about_us"></a>

## About us: 

**CloudStream is a media center that prioritizes and emphasizes complete freedom and flexibility for users and developers.** 

CloudStream is an extension-based multimedia player with tracking support. There are extensions to view videos from: 

+ [Librevox (audio-books)](https://librivox.org/) 
+ [Youtube](https://www.youtube.com/)
+ [Twitch](https://www.twitch.tv/)
+ [iptv-org (A collection of publicly available IPTV (Internet Protocol television) channels from all over the world.)](https://github.com/iptv-org/iptv) 
+ [nginx](https://nginx.org/)
+ And more... 


**Please don't create illegal extensions or use any that host any copyrighted media.** For more details about our stance on the DMCA and EUCD, you can read about it on our organization: [reCloudStream](https://github.com/recloudstream)

#### Important Copyright Note: 

Our documentation is unmaintained and open to contributions; therefore, apps and sources, extensions in recommended sources, and recommended apps are not officially moderated or endorsed by CloudStream; if you or another copyright owner identify an extension that breaches your copyright, please let us know. 


#### Features:
+ **AdFree**, No ads whatsoever
+ No tracking/analytics
+ Bookmarks
+ Phone and TV support
+ Chromecast
+ Extension system for personal customization


<a id="install_rules"></a>

## Installation: 

Our documentation provides the steps to install and configure CloudStream for your streaming needs.

[Getting Started With CloudStream:](https://recloudstream.github.io/csdocs/)

<a id="contributing"></a>

## Contributing:
We **happily** accept any contributions to our project. To find out where you can start contributing towards the project, please look [at our issues tab](/cloudstream/issues)



<a id="issues"></a> 
 
### Issues: 
While we **actively** accept issues and pull requests, we do require you fill out an [template](https://github.com/recloudstream/cloudstream/issues/new/choose) for issues. These include the following:

<a id="bug_report"></a>

- [Bug Report Template: ](https://github.com/recloudstream/cloudstream/issues/new?assignees=&labels=bug&projects=&template=application-bug.yml)
  - For bug reports, we want as much info as possible, including your downloaded version of CloudeStream, device and updated version (if possible, current API),
    expected behavior of the program, and the actual behavior that the program did, most importantly we require clear, reproducible steps of the bug. If your bug can't be       reproduced, it is unlikely we'll work on your issue.
    
<a id="enhancment"></a>
  
- [Feature Request Template: ](https://github.com/recloudstream/cloudstream/issues/new?assignees=&labels=enhancement&projects=&template=feature-request.yml)
  - Before adding a feature request, please check to see if a feature request already has been requested.  


### Extensions:
 
**Further details on creating extensions for CloudStream are found in our documentation.**

[Guide: For Extension Developers](https://recloudstream.github.io/csdocs/devs/gettingstarted/) 

<a id="contact_and_sources"></a>

## Further Sources: 

As well as providing clear install steps, our [website](https://dweb.link/ipns/cloudstream.on.fleek.co/) includes a wide variety of other tools, such as: 
- [Troubleshooting](https://recloudstream.github.io/csdocs/troubleshooting/)
- [Further CloudStream Repositories](https://recloudstream.github.io/csdocs/repositories/) 
- Set-Up for other devices, such as:
  - [Android TV](https://recloudstream.github.io/csdocs/other-devices/tv/)
  - [Windows](https://recloudstream.github.io/csdocs/other-devices/windows/)
  - [Linux](https://recloudstream.github.io/csdocs/other-devices/linux/)
- And more...

<a id="languages"> </a>  

### Supported languages:

Even if you can't contribute to the code or documentation, we always look for those who can contribute to translation and language support. Your contribution is exceptionally appreciated; you can check our translation from the figure below. 

<a href="https://hosted.weblate.org/engage/cloudstream/">
  <img src="https://hosted.weblate.org/widgets/cloudstream/-/app/multi-auto.svg" alt="Translation status" />
</a>
