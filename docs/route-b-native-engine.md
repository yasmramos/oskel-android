# Route B — the engine as a native library

Route A (what the app ships) runs the engine as WebAssembly, so it inherits the
browser build's limits: no `std.thread`, no `extern "C"`, no `std.fs` and no
`oskel build`. Route B links the C++ engine into the app instead, which removes
all four.

The engine half landed in
[oskel-lang/Oskel#1602](https://github.com/oskel-lang/Oskel/pull/1602): the
interpreter is now reachable behind a C ABI. What remains is the Android build
of that library, the JNI wrapper and the app-side switch.

## What it unlocks

| | route A (wasm) | route B (native) |
|---|---|---|
| expressions, functions, classes, collections, `std` | yes | yes |
| `std.thread`, `Mutex`, `Channel` | no | yes (pthreads) |
| `extern "C"`, `std.sqlite`, `std.ffi` | no | yes (the symbols are in the app's process) |
| `std.fs` | no | yes (scoped storage) |
| `oskel build` inside the app | no | possible later (the AOT backend needs an x86-64/arm64 linker) |
| JIT | n/a | off: a session runs interpreted, because a sandboxed host may forbid a fresh executable mapping |

## The engine's mandatory checklist

The engine's `AGENTS.md` requires this answer before any code is written.

- **New lexer token?** No.
- **New AST node?** No.
- **New parser rule?** No.
- **New opcode?** No.
- **1:1 or 1:2 ASM mapping?** Not applicable: nothing new is lowered.
- **New VM logic?** No new semantics. What is new is an **entry point**: the VM
  was driven only by `src/main.cpp`, which owns the console, the REPL and the
  process. Android needs the same session behind a C ABI, the way
  `oskel_frontend_c.h` already exposes the front end.
- **New compiler logic?** No; the compile path is the one `oskel --check` uses,
  reached through a resolver the caller builds.
- **AOT support?** Not for this step: route B runs the interpreter. A later step
  could emit an Android image, which is a different project (a linker and the
  arm64 lowering reaching parity).
- **Platforms touched?** The engine gains an `ANDROID` cross-compile and a CI
  job for it; Linux, Windows and macOS keep their current paths, and the new
  library is a shared target none of the tools link.

## Engine-side work

### Landed: the run entry point (oskel-lang/Oskel#1602)

`include/oskel_runtime_c.h`, ABI version 1:

```c
typedef void (*oskel_write_fn)(void *user, const char *bytes, size_t length);

typedef struct oskel_session_options {
  const char *module_root;   /* NULL: the file's directory, or the working directory */
  const char *stdlib_dir;    /* NULL: $OSKEL_STDLIB, then the install layout */
  const char *packages_dir;  /* NULL: $OSKEL_PACKAGES, then the user's */
  const char *argv0;         /* NULL: "oskel" */
  const char *const *args;   /* args() as the program sees it */
  size_t argc;
  oskel_write_fn write_out;  /* NULL: the process's stdout */
  oskel_write_fn write_err;  /* NULL: the process's stderr */
  void *user;
} oskel_session_options;

oskel_session *oskel_session_new(const oskel_session_options *options);
int            oskel_session_run(oskel_session *session, const char *source, size_t length,
                                 const char *name);
void           oskel_session_free(oskel_session *session);
const char    *oskel_runtime_c_version(void);
```

Three properties the app depends on, each pinned by the engine's
`tests/run_c_test.c`:

- **The output arrives through callbacks.** `print` already wrote through the
  host layer, so the session decorates `Platform` and diverts fds 1 and 2; no
  builtin changed. A host that passes no sink keeps the process's streams.
- **`exit(n)` answers `n` and the session survives it**, so a program cannot
  kill the app's process. A compile error is `65`, a runtime error `70`, a bad
  argument `64` — the CLI's codes.
- **The roots are explicit**, so the app points `stdlib_dir` at the `std/` it
  extracted and `module_root` at the directory of the file being edited; a host
  has no `$OSKEL_MODULE_ROOT` and no `argv[0]` to fall back on.

The library is the shared `oskel-runtime` (CMake target `oskel_runtime_c`), the
engine's `oskel_lib` plus the entry point. Globals persist across `run` calls on
one session (the REPL's semantics), so a fresh program means a fresh session.

### Remaining: the Android build

- A CMake pass with the NDK toolchain for `arm64-v8a` and `x86_64`,
  `-DANDROID_STL=c++_static` and `-fPIC`. `src/core/platform_posix.cpp` is the
  only POSIX surface the interpreter needs; the `EMSCRIPTEN` branch is the
  precedent for dropping the AOT backend from a restricted build.
- The standard library inside the APK: `std/` is a directory the resolver reads,
  so the app extracts `assets/std` into `filesDir` on first run and passes it as
  `stdlib_dir`. No engine change is needed.
- A CI job that cross-compiles both ABIs and checks the `.so` with
  `llvm-readelf`; executing it needs an emulator or a device, so the app is the
  execution gate until then. `nm` must show no `main` in the library.

## App-side work

- `externalNativeBuild` in `app/build.gradle.kts`, building `oskel-runtime` from
  a checkout of the engine pinned by commit — the same discipline
  `engine-commit.txt` already applies to the WebAssembly artifacts.
- A JNI wrapper over the session: one `NativeEngine` implementing the same
  interface as `EngineHost`, so the view model does not care which engine it
  drives; a build flag picks one. Output is appended from the write callbacks,
  so the JNI layer copies the bytes into a `String` on the calling thread.
- Extracting `assets/std` to `filesDir` and handing the path to the session.
- The Compose shell does not change.

## Acceptance criteria

- `oskel_session_run` returns the program's output and status, and a runtime
  error is a status the caller can print — no `exit()` inside the library.
- A fixture program that uses `std.thread`, `std.fs` and `extern "C"` runs on a
  device through route B and fails cleanly through route A.
- The engine's suite stays green on Linux, Windows and macOS, and the Android
  job builds both ABIs.

## Why it is not done yet

The engine half is in review; the app half needs the NDK, a pinned engine
commit and an execution gate that is either an emulator in CI or a device.
Route A ships today and covers the language itself.
