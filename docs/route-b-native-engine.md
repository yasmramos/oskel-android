# Route B — the engine as a native library

Route A (what the app ships) runs the engine as WebAssembly, so it inherits the
browser build's limits: no `std.thread`, no `extern "C"`, no `std.fs` and no
`oskel build`. Route B links the C++ engine into the app instead, which removes
all four. This note is the plan and the engine-side checklist; **nothing here is
implemented yet**, and the work starts in
[oskel-lang/Oskel](https://github.com/oskel-lang/Oskel), not in this repository.

## What it unlocks

| | route A (wasm) | route B (native) |
|---|---|---|
| expressions, functions, classes, collections, `std` | yes | yes |
| `std.thread`, `Mutex`, `Channel` | no | yes (pthreads) |
| `extern "C"`, `std.sqlite`, `std.ffi` | no | yes (the symbols are in the app's process) |
| `std.fs` | no | yes (scoped storage) |
| `oskel build` inside the app | no | possible later (the AOT backend needs an x86-64/arm64 linker) |
| JIT | n/a | x86-64 emulators only; arm64 is interpreted |

## The engine's mandatory checklist

The engine's `AGENTS.md` requires this answer before any code is written.

- **New lexer token?** No.
- **New AST node?** No.
- **New parser rule?** No.
- **New opcode?** No.
- **1:1 or 1:2 ASM mapping?** Not applicable: nothing new is lowered.
- **New VM logic?** No new semantics. What is new is an **entry point**: the VM
  is driven today by `src/main.cpp`, which owns the console, the REPL and the
  process. Android needs the same session behind a C ABI, the way
  `oskel_frontend_c.h` already exposes the front end.
- **New compiler logic?** No.
- **AOT support?** Not for this step: route B runs the interpreter. A later step
  could emit an Android image, which is a different project (a linker and the
  arm64 lowering reaching parity).
- **Platforms touched?** The engine gains an `ANDROID` CMake branch and a CI job
  that cross-compiles it; Linux, Windows and macOS keep their current paths and
  must stay byte-for-byte unaffected.

## Engine-side work

1. **A run entry point.** `include/oskel_run_c.h` with an opaque session:

   ```c
   oskel_session *oskel_session_new(const char *module_root, oskel_write_fn, oskel_write_fn);
   int            oskel_session_run(oskel_session *, const char *source, size_t len);
   void           oskel_session_free(oskel_session *);
   ```

   `run` compiles the source through the existing front end and runs it on a
   `VM`. The blocker to check first is that the VM's output is not welded to
   `std::cout`: `print`/`eprint` go through the host layer, so the sink is a
   small change to the builtin, not a rewrite. A panic or a runtime error must
   come back as a status, not as an exit.

2. **A CMake target.** `liboskel` (`oskel_frontend` + `oskel_lib`) built with
   the NDK toolchain, `-fPIC`, `ANDROID_STL=c++_static`, and the same warnings
   the other platforms use. The `EMSCRIPTEN` branch is the model: it proves the
   sources have no POSIX-only assumption outside `src/core/platform_posix.cpp`.

3. **The standard library inside an APK.** `ModuleResolver` reads `std/` from a
   directory. The app extracts `assets/std` into `filesDir` on first run and
   points `OSKEL_MODULE_ROOT`/the resolver at it; the engine needs no change if
   the entry point takes a root, which is why `oskel_session_new` takes one.

4. **Tests.** A portable CTest that drives `oskel_run` on the host and compares
   with the VM's own output (the existing `tests/build_binary.cmake` shape), plus
   an Android job that cross-compiles for `arm64-v8a` and `x86_64` and checks the
   library with `llvm-readelf`. Executing it needs an emulator; until CI has one,
   the app is the execution gate.

## App-side work

- `externalNativeBuild` in `app/build.gradle.kts`, building `liboskel` from a
  checkout of the engine pinned by commit — the same discipline
  `engine-commit.txt` already applies to the WebAssembly artifacts.
- `NativeEngine` implementing the same interface as `EngineHost`, so the view
  model does not care which engine it drives; a build flag picks one.
- Extracting `assets/std` to `filesDir` and handing the path to the session.
- The Compose shell does not change.

## Acceptance criteria

- `oskel_run` returns the program's output and exit status, and a runtime error
  is a status the caller can print — no `exit()` inside the library.
- A fixture program that uses `std.thread`, `std.fs` and `extern "C"` runs on a
  device through route B and fails cleanly through route A.
- The engine's suite stays green on Linux, Windows and macOS, and the Android
  job builds both ABIs.
- `nm` shows no `main` in the library, the same way `oskelc` must carry no VM.

## Why it is not done yet

It needs a pull request against the engine (its `AGENTS.md` requires the
checklist above to be answered and approved first), the NDK, and an execution
gate that is either an emulator in CI or a device. Route A ships today and
covers the language itself; route B is the next repository's worth of work, not
the next commit's.
