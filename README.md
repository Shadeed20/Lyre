<p align="center">
  <img src=".github/lyre.svg" alt="Lyre logo" width="112" height="112">
</p>

<h1 align="center">Lyre</h1>

<p align="center">
  Music and videos from YouTube, plus your own library, on Android.<br>
  A fork of <a href="https://github.com/ymusic-io/YMusicV4">YMusic</a>, updated by <a href="https://github.com/Shadeed20">Shadeed</a>.
</p>

<p align="center">
  <a href="https://github.com/Shadeed20/Lyre/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Shadeed20/Lyre"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-2c7a2c"></a>
  <img alt="Platform: Android 7.0 and newer" src="https://img.shields.io/badge/Android-7.0%2B-6a3fb5">
</p>

<p align="center">
  <b><a href="https://github.com/Shadeed20/Lyre/releases/latest">Download</a></b> ·
  <b><a href="https://github.com/Shadeed20/Lyre/releases">What's new</a></b> ·
  <b><a href="https://github.com/Shadeed20/Lyre/issues">Report a bug</a></b>
</p>

> [!CAUTION]
> **Only install Lyre from [its releases page](https://github.com/Shadeed20/Lyre/releases).** Anyone can build a modified
> copy, and a fake app can steal your Google account when you sign in.
>
> Lyre is not affiliated with YMusic, YouTube or Google. Please report Lyre's bugs here, not to the YMusic team.

## How Lyre differs from YMusic

<!-- Only the major differences from YMusic: no fixes, no small changes. A new one is added in the branch that makes it. -->

### A new interface
- Music first: four tabs, Home, Search, Library and Profile. YouTube videos are still in search, links and shares
- A like button in the player; liked songs go to your YouTube Music library
- Material 3 Expressive design, colored by your wallpaper (Android 12 and newer) or by an accent you pick
- A bottom bar in place of the side drawer, and a floating mini player
- A new Now Playing screen that takes its colors from the cover, with the queue and lyrics as panels

### Synced lyrics
- Lines follow the song; tap one to jump to it
- Found in the file's own tags, on YouTube Music and on LRCLIB
- Search for another version or correct the timing; both are kept for that song
- A translation and a Latin-letter reading under each line, for songs in other languages and scripts

### Import from Spotify
- Paste a public Spotify playlist or album link; Lyre finds the songs on YouTube Music, lets you check the unsure ones
  and saves them as a playlist in your account. Up to the first 100 songs

Everything else comes from YMusic: YouTube and YouTube Music browsing and search, downloads, the music on your device,
the equalizer and audio effects, the sleep timer, widgets, Android Auto and Android TV.

## Download

Get the `.apk` from the **[latest release](https://github.com/Shadeed20/Lyre/releases/latest)**. It needs Android 7.0 or
newer. Most phones take the `arm64-v8a` file; older 32-bit phones take `armeabi-v7a`. If unsure, try `arm64-v8a`
first: a phone that can't run it refuses to install it. After that, Lyre offers its own updates.

## Building

Lyre's Android app builds on Windows, in WSL: [`tools/lyre/README.md`](tools/lyre/README.md). The same page covers
publishing a release and taking YMusic's changes.

The code of YMusic's desktop and iOS apps is still here, but Lyre doesn't build, test or release them. To build those, or
Android on another system, see [YMusic's README](https://github.com/ymusic-io/YMusicV4#building).

## Thank you

**To [YMusic](https://github.com/ymusic-io/YMusicV4)**, its team and everyone who contributed to it. Lyre is their work
with changes on top: the player, the YouTube engine, downloads and the library are theirs. Thank you for making it open
source.

**To the services Lyre uses:** [LRCLIB](https://lrclib.net) for lyrics, Google Translate for lyrics translation, and [SponsorBlock](https://sponsor.ajay.app) and
everyone who submits segments to it. SponsorBlock's data is used under
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
The Spotify import's song matching follows [spotify_to_ytmusic](https://github.com/sigma67/spotify_to_ytmusic) (MIT).

**To the libraries in the app:**

| Library | License |
|---|---|
| [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization), [kotlinx-datetime](https://github.com/Kotlin/kotlinx-datetime), [kotlinx-atomicfu](https://github.com/Kotlin/kotlinx-atomicfu) | Apache-2.0 |
| [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) and Jetpack Compose, with Material 3 and Material Icons | Apache-2.0 |
| [MaterialKolor](https://github.com/jordond/MaterialKolor) | MIT |
| [AndroidX](https://android.googlesource.com/platform/frameworks/support) | Apache-2.0 |
| [Media3 / ExoPlayer](https://github.com/androidx/media) | Apache-2.0 |
| [Guava](https://github.com/google/guava) | Apache-2.0 |
| [OkHttp](https://github.com/square/okhttp) and [Okio](https://github.com/square/okio) | Apache-2.0 |
| [SQLDelight](https://github.com/sqldelight/sqldelight) | Apache-2.0 |
| [SQLite](https://sqlite.org) | Public domain |
| [QuickJS](https://bellard.org/quickjs/) by Fabrice Bellard and Charlie Gordon | MIT |
| [FFmpeg](https://ffmpeg.org), built with [ffmpeg-build](https://github.com/ymusic-io/ffmpeg-build) | LGPL-2.1+ |
| [LAME](https://lame.sourceforge.io) and [Shine](https://github.com/toots/shine) | LGPL-2.0+ |
| [libvpx](https://chromium.googlesource.com/webm/libvpx) | BSD-3-Clause |
| [ZXing](https://github.com/zxing/zxing) | Apache-2.0 |
| [Sentry](https://github.com/getsentry/sentry-kotlin-multiplatform) | MIT |
| [desugar_jdk_libs](https://github.com/google/desugar_jdk_libs) | GPL-2.0 with Classpath Exception |
| [epitaph](https://github.com/abovevacant/epitaph) | MIT |
| [url-search-params-polyfill](https://github.com/jerrybendy/url-search-params-polyfill) | MIT |

**To the tools that build it:** [Gradle](https://github.com/gradle/gradle), the Android SDK and NDK,
[esbuild](https://github.com/evanw/esbuild), [TypeScript](https://github.com/microsoft/TypeScript),
[Closure Compiler](https://github.com/google/closure-compiler), [CMake](https://cmake.org),
[Node.js](https://nodejs.org) and [micromamba](https://github.com/mamba-org/mamba).

**And to the projects behind YMusic's desktop and iOS code**, kept in this repository, among them
[GPUI](https://github.com/zed-industries/zed), [gpui-component](https://github.com/longbridge/gpui-component),
[Skia and Skiko](https://github.com/JetBrains/skiko) and [dav1d](https://code.videolan.org/videolan/dav1d). [`OpenSourceLicenses.kt`](commonUi/src/commonMain/kotlin/io/ymusic/ui/OpenSourceLicenses.kt) and
[`desktopRust/Cargo.toml`](desktopRust/Cargo.toml) list the rest.

## License

Lyre is open source under the [GNU General Public License v3.0](LICENSE), like YMusic, except the foundation libraries
below, which are Apache-2.0:

| Directory | License |
|---|---|
| `kmpCommon/` | [Apache-2.0](kmpCommon/LICENSE) |
| `kmpHttp/` | [Apache-2.0](kmpHttp/LICENSE) |
| everything else | [GPL-3.0](LICENSE) |

Nothing under `kmpCommon/` or `kmpHttp/` may depend on a GPL module.

By contributing, you agree that your contribution is licensed under the same license as the directory it modifies.
