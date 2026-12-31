# AGENTS.md — working on oskel-android

The app is a thin Android shell around the Oskel engine compiled to
WebAssembly. The engine itself lives in
[oskel-lang/Oskel](https://github.com/oskel-lang/Oskel); nothing here parses or
evaluates Oskel, and nothing here may grow a second copy of the language.

## Layout

- `app/src/main/assets/www/` — the page and the engine artifacts. The three
  files under `repl/` are **build outputs** of the engine at the commit in
  `engine-commit.txt`; never edit them by hand. `tools/build_web_repl.sh`
  regenerates them, and `.github/workflows/engine-wasm.yml` runs it.
- `app/src/main/java/org/oskel/playground/` — the Compose shell and the bridge.
  `engine/EngineHost.kt` is the only file that talks to the WebView; the view
  model is the only owner of the session.
- `.github/workflows/build.yml` — debug and release APKs plus `lintDebug` on
  every pull request. `.github/workflows/release.yml` publishes a GitHub
  Release when a `v*` tag is pushed; both install the SDK through
  `.github/actions/android-sdk`, which exists because
  `android-actions/setup-android@v3` fails on current runners.

## Rules

- **The engine's behaviour is not reimplemented here.** If the page needs
  something the module does not answer, the change belongs in the engine (a new
  `EMSCRIPTEN_KEEPALIVE` entry in `src/runtime/web_repl.cpp`), followed by a
  refresh of the artifacts.
- **Keep the app offline.** No `INTERNET` permission, no cleartext traffic, no
  remote asset: the asset loader serves the page and anything else is blocked.
  A feature that needs the network needs a design decision first.
- **The UI is localized.** Every user-visible string goes in
  `app/src/main/res/values/strings.xml` and `values-es/strings.xml`.
- Build with `./gradlew assembleDebug` before pushing, and `lintDebug` when the
  change touches resources or the manifest.
- **Never commit a keystore, a password or a base64 blob of one.** The release
  APK is signed from the four `SIGNING_*` secrets documented in the README;
  a build without them stays unsigned on purpose, and a key generated per run
  would break every later update.
- Commit messages: English, Conventional Commits, imperative summary.
  Author and committer are the repository owner; **no AI attribution** of any
  kind (no `Co-authored-by:` bot trailer, no "generated with" line).
- Reply to the user in **Spanish**; code, comments, docs and commit messages
  stay in **English**.
