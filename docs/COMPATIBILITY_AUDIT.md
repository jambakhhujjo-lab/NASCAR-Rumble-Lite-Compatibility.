# Compatibility Audit: Initial Source Import

## Target

- Device: Infinix Smart 8 Indonesia, reported model X6525
- Memory/storage: 4 GB RAM / 128 GB storage
- SoC: Unisoc T606, Mali-G57
- OS profile: Android 13 Go / XOS 13
- Exact handset ABI list: not directly verified

## Source provenance

- Source repository: `jambakhhujjo-lab/NASCAR-Rumble-Android`
- Source branch: `feature/touch-controls-editor`
- Source commit at import: `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`
- The source repository remains read-only for this workstream.
- This repository has an independent commit history and branch.

## Imported application components

| Component | Purpose |
|---|---|
| `MainActivity.kt` | Launcher, game selection, lifecycle, audio output, JNI calls |
| `GameplayControlsOverlay.kt` | Touch controls and layout settings |
| `ControllerMappingStore.kt` | Persistent physical controller mappings |
| `ControllerDiagramView.kt` | Controller mapping diagram |
| `LibretroHost.cpp` | Core load probe and initial libretro API check |
| `LibretroSession.cpp` | Native game session, video, audio, input and save states |
| `CMakeLists.txt` | Builds the JNI host shared library |
| Launcher background JPG | Required by the launcher screen |
| `prepare_launcher_icon.py` | Generates density-specific launcher icons |

## Build configuration

- Gradle Android plugin: 8.7.3
- Kotlin Android plugin: 2.0.21
- CI Gradle: 8.9
- JDK: 17
- compileSdk: 35
- minSdk: 26
- targetSdk: 35
- Android namespace: `com.nascar.rumble`
- Application ID: `com.nascar.rumble.buriklite`
- Native ABI filter: `armeabi-v7a` only

The namespace is intentionally unchanged because the native host exports JNI symbols for `com.nascar.rumble.MainActivity`. The application ID is separate so Burik Lite can coexist with the main app.

There is no Gradle wrapper in the source baseline. CI installs Gradle 8.9 explicitly, so the workflow does not depend on a wrapper script.

## Native dependency chain

1. CMake compiles `LibretroHost.cpp` and `LibretroSession.cpp` into `libnara_libretro_host.so`.
2. CI clones PCSX-ReARMed and checks out pinned commit `739260736b4d6ab22921ffd2391762476199c434`.
3. CI builds the libretro core with the Android NDK for ARMv7-A.
4. CI packages the core as `lib/arm64-v8a/libpcsx_rearmed_libretro.so`.
5. The JNI host loads that core at runtime through `dlopen`.

A second ABI cannot be enabled by changing `abiFilters` alone. Both the JNI host and PCSX-ReARMed core must be built for that ABI, and both must be packaged together.

## Static checks completed

- All 11 Kotlin external JNI declarations have matching native JNI exports in the imported C++ sources.
- The build workflow pins the upstream PCSX-ReARMed commit.
- The workflow checks the core ELF class, machine, native dependencies and required libretro exports.
- The workflow checks the JNI host's required JNI exports, including save/load state methods.
- The workflow is scoped to this compatibility branch and manual dispatch; it does not create a PR against the main project.
- Package identity is distinct from the main app.

## Risks and items for the next audit pass

1. **ABI:** The current build is ARM32-only. Public records for X6525 are not sufficient to certify the exact ABI of the tester's handset. Do not claim installation compatibility until the real device is checked or an ARM32 build is prepared and verified.
2. **Launcher icon source:** The icon-generation script downloads an image from an external host. This is an avoidable network dependency and should be made deterministic before relying on repeatable CI.
3. **Background bitmap memory:** The launcher decodes its background JPG at full source resolution. Inspect source dimensions and measure/limit decoded bitmap size for Android Go devices.
4. **Video conversion cost:** The native video callback converts pixels one by one into the Android window buffer. FPS and thermal behavior need real-device measurement before optimization.
5. **Audio path:** The per-pull temporary native vector was removed in commit `28588fc2f087fef14621582a35449271ed882e68`; device testing is still needed to check for underruns and lifecycle regressions.
6. **Runtime:** No installation, startup, gameplay, memory or thermal test has been performed on the target handset. CI can validate compilation and packaging only.

## Current decision

Use ARM32 (`armeabi-v7a`) as the compatibility baseline for the Indonesia retail target family. CI validates compilation and packaging only; real-device installation and runtime testing remain required. The first CI build should be treated as a compile/package validation only, followed by artifact inspection and then real-device installation testing.


## Follow-up runtime review

- The audio consumer in `MainActivity.kt` already reuses one `ShortArray(1024)`; the native side now fills that array directly instead of allocating a fresh vector and copying it on every pull.
- The audio ring buffer is statically bounded to 176,400 stereo samples (approximately 344 KiB at 16-bit PCM), so it is not an unbounded memory-growth path.
- The video callback's per-pixel conversion remains a CPU-cost candidate, but changing pixel conversion without frame-time measurements could introduce color-format or stride regressions. Keep it unchanged until target profiling.
- The AudioTrack shutdown path joins the writer thread for 300 ms before releasing the track. Whether blocking writes reliably unblock on the target Android build is not proven by static review; test pause/resume and exit before changing this lifecycle path.
- The save-state path permits up to 128 MiB of transient native memory. This is a defensive ceiling, not a measured allocation. Record actual `retro_serialize_size()` on device before reducing it.
- The startup probe calls `retro_init()` and `retro_deinit()` once before the user loads a game. This verifies core initialization but may contribute to launch-time CPU/memory pressure; profile it on X6525 before moving or removing it.
