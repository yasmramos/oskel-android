# Oskel Playground for Android

[![build](https://github.com/yasmramos/oskel-android/actions/workflows/build.yml/badge.svg)](https://github.com/yasmramos/oskel-android/actions/workflows/build.yml)

Oskel running on a phone. The compiler and the VM are compiled to WebAssembly
and shipped inside the APK, so the language runs on the device with no server,
no network and no permissions.

<p align="center">
  <img src="docs/screenshot.png" width="360" alt="The Oskel playground: an editor, the engine's banner and fib(20) printed as 6765">
</p>

## What it is

An Android app with two halves:

- a **native shell** — a Compose screen with a code editor, a Run button and the
  program's output;
- the **engine**, compiled to WebAssembly, running inside a hidden `WebView`.

The page in the WebView is the same artifact the project publishes as the
[browser REPL](https://github.com/oskel-lang/Oskel/blob/main/docs/web-repl.md):
`ReplSession` — the object the terminal drives — compiled by Emscripten. The
shell never reimplements the language; it feeds lines to the session and renders
what the session prints.

## How it works

| File | Role |
| --- | --- |
| `app/src/main/assets/www/index.html` | The engine host. Instantiates `oskel_repl.js`, starts a session, exposes `window.Oskel.run(source)`. Opened in a browser it is a standalone mobile REPL (`?autorun` runs what the editor holds); inside the app it is hidden (`?embedded=1`) and forwards output to `Android.onOutput`. |
| `app/src/main/assets/www/repl/` | `oskel_repl.js`, `.wasm` and `.data` — the engine and the standard library, built from the commit in `engine-commit.txt`. |
| `app/src/main/java/org/oskel/playground/engine/EngineHost.kt` | The `WebView`, `WebViewAssetLoader` (served from `https://appassets.androidplatform.net`, never the network), the `@JavascriptInterface` bridge and the queue that holds a run until the module is ready. |
| `app/src/main/java/org/oskel/playground/PlaygroundViewModel.kt` | Session state: engine status, output lines, the watchdog that offers Stop. Survives configuration changes. |
| `app/src/main/java/org/oskel/playground/ui/` | The Compose screen, the theme and the samples. |

A program is fed to the session **line by line**, which is what gives the
playground REPL semantics: definitions survive between runs, and an entry that
is still open (a brace, a string) is reported instead of being lost.

WebAssembly runs on the page's thread, so a program that never returns cannot be
interrupted from outside. **New session** reloads the page, which is the stop
button: the session and everything it allocated go with it.

## What the sandbox cannot do

The same three things the browser REPL cannot do, for the same reason — the
engine is the WebAssembly build:

- **no threads**: `import std.thread` is refused and the thread builtins raise;
- **no C bindings**: `extern "C"` is refused when the program compiles;
- **no file system and no `oskel build`**: imports resolve against the
  preloaded `/std` only, and `:load` reports the missing file.

`input()` reads end of input and returns `nil`, and `platform()` answers `web`.
Everything else — the language, the standard library, `pcall`, the async
scheduler — behaves exactly as it does in `oskel`.

## Build

Requirements: JDK 17 or newer and the Android SDK with platform 35.

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew assembleRelease` produces a release APK. It is **unsigned** unless
`OSKEL_KEYSTORE_FILE` names a keystore, in which case Gradle signs it with the
key at that path (the other three variables are `OSKEL_KEYSTORE_PASSWORD`,
`OSKEL_KEY_ALIAS` and `OSKEL_KEY_PASSWORD`). The version comes from
`OSKEL_VERSION_NAME` and `OSKEL_VERSION_CODE`, so a tag is the only place a
release version is written down.

The engine assets are committed, so the build needs no Emscripten and no engine
checkout.

## Releases

A `v*` tag publishes a GitHub Release: the `release` workflow builds both APKs,
names them after the tag, writes `SHA256SUMS` and attaches them.

```sh
git tag -a v0.1.0 -m "0.1.0" && git push origin v0.1.0
```

Without the four `SIGNING_*` secrets the release APK is published as
`...-unsigned.apk`, next to a debug APK that installs as-is. With them it is
published signed and installable:

| secret | contents |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `SIGNING_KEYSTORE_PASSWORD` | the keystore password |
| `SIGNING_KEY_ALIAS` | the key alias |
| `SIGNING_KEY_PASSWORD` | the key password |

Generate the key once and keep it out of the repository; a key that changes
between releases makes every future update fail to install:

```sh
keytool -genkeypair -keystore release.jks -alias oskel -keyalg RSA -keysize 2048 \
        -validity 10000 -dname "CN=Oskel Playground"
base64 -w0 release.jks          # paste into SIGNING_KEYSTORE_BASE64
```

## Refreshing the engine

`engine-commit.txt` names the engine commit the WebAssembly build came from, and
`tools/build_web_repl.sh` rebuilds the three files from it:

```sh
tools/build_web_repl.sh                 # the pinned commit
ENGINE_COMMIT=<sha> tools/build_web_repl.sh
```

The `engine-wasm` workflow runs the same script on a runner with Emscripten
installed and uploads the result, so a refresh can be done without a local
Emscripten SDK. A refresh commits the new artifacts, the new `engine-commit.txt`
and nothing else.

## Roadmap

The app is the first of three ways to run Oskel on Android:

1. **this one** — WebAssembly in a WebView: no engine change, works on every
   ABI, and pays for it with the sandbox's missing threads, files and C bindings;
2. **the engine as a native library** — the C++ engine built by the NDK and
   driven through JNI. Still interpreted on arm64 (the JIT is x86-64 machine
   code), but with `std.thread`, `std.fs` and the FFI available;
3. **native graphics** — an Oskel program using `std.ui` (SDL3 + Skia) on
   Android, which needs the arm64 hosted target and the SDL activity glue.

## License

MIT. The engine's WebAssembly build is MIT as well; see `LICENSE`.
