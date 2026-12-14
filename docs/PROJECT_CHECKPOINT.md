# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (Run #20 ARM32 artifact independently audited; runtime emulator blocked before boot)

## 1. Project boundary

- Independent repository: `jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility`
- Working branch: `compat/smart8-x6525-4gb-baseline`
- This checkpoint applies only to NASCAR Rumble Burik Lite.
- Main NASCAR Rumble repository is read-only source material and has not been opened or modified during this audit.
- Do not create a PR, merge, cherry-pick, or synchronize changes back to the main repository.
- Scope: package/install compatibility, ABI/native support, startup, memory pressure, and runtime stability. No unrelated gameplay or UI feature work.

## 2. Target profile and compatibility decision

- Target: Infinix Smart 8 Indonesia, model X6525.
- Retail configuration reported: 4 GB RAM / 128 GB storage.
- SoC: Unisoc T606; GPU: Mali-G57 MP1.
- OS profile: Android 13 Go / XOS 13.
- Project decision: target **32-bit ARM `armeabi-v7a` only** for the Indonesia retail firmware family, based on the user's confirmation that locally sold variants share the same hardware/firmware basis.
- This is the selected compatibility target, not proof of successful installation or runtime operation on a physical handset.

## 3. Source provenance and isolation

- Read-only source repository: `jambakhhujjo-lab/NASCAR-Rumble-Android`
- Imported branch: `feature/touch-controls-editor`
- Source commit at import: `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`
- Imported namespace remains `com.nascar.rumble` to preserve JNI symbol names.
- Burik Lite application ID: `com.nascar.rumble.buriklite`, allowing coexistence with the main app.
- PCSX-ReARMed source is fetched in CI at pinned commit `739260736b4d6ab22921ffd2391762476199c434`.

## 4. Current build configuration

- Android Gradle Plugin 8.7.3; Kotlin 2.0.21.
- CI Gradle 8.9; JDK 17; compileSdk 35; minSdk 26; targetSdk 35.
- Native ABI filter: `armeabi-v7a` only.
- JNI host and PCSX-ReARMed core must both be ARM32 and packaged under `lib/armeabi-v7a/`.
- PCSX core build target: `armv7neon`.
- Current artifact is debug-signed, not a production release.

## 5. Completed implementation work

1. Independent repository and branch established; main repo left untouched.
2. Minimal Android launcher, touch overlay, controller mapping, JNI host, and native session source imported.
3. Launcher background decode changed to RGB_565 to reduce bitmap memory.
4. Android app icon changed to the NASCAR Rumble PS1 front cover. In-app launcher/library background remains unchanged.
5. JNI audio pull changed to fill the reusable Kotlin ShortArray directly, removing a temporary native vector allocation and extra copy. Runtime audio behavior remains untested.
6. ARM32 migration completed: Gradle ABI filter, ARMv7 NEON core build, NDK compiler target, ELF checks, and APK native payload paths now target `armeabi-v7a`.
7. README corrected to remove stale ARM64-only/unverified-ABI wording and reflect the selected ARM32 target and current runtime validation limits.

## 6. Latest CI and independent artifact audit

Latest relevant workflow:
- Workflow run #20, ID `49294770658`.
- Head commit: `8923b142f6ad5327fcefcf5d19f9a0f47e5de7d6`.
- Build-core, APK build, static verification, and artifact upload succeeded.
- Emulator runtime job failed before emulator boot because the Linux runner lacked hardware acceleration; error reported that software CPU emulation with acceleration disabled is unsupported.
- No ADB emulator became available. Install, launch, JNI runtime, game load, graphics, audio, controls, lifecycle, and memory tests did not run. This is a CI host limitation, not evidence of app crash or successful startup.

Artifact:
- Artifact ID: `16755490954`.
- Name: `nascar-rumble-burik-lite-arm32-debug`.
- Archive size: 5,053,515 bytes.
- Archive SHA-256: `d970a63953ee7cd56d4891b6e5e560ae4cf3d2b5b1a3689f0453129c556a7c65`.
- Independently downloaded archive passed ZIP integrity; archive hash matched the CI digest.
- APK size: 3,341,683 bytes.
- APK SHA-256: `4301d0c4014706221d896d1e33c17fba9b6d6582e01e4d91d1f0394391efda27`.
- Embedded APK checksum matched the independently computed hash.
- Package: `com.nascar.rumble.buriklite`; version `0.1.0 (1)`; minSdk 26; targetSdk 35.
- Debug RSA 2048 signer; APK Signature Scheme v2 verified. V1=false is not automatically a problem for minSdk 26.
- Only native ABI payload is `armeabi-v7a`.
- Both `libnara_libretro_host.so` and `libpcsx_rearmed_libretro.so` were verified as ELF32/ARM EABI5 under `lib/armeabi-v7a/`.
- Native dependencies and required symbols passed static inspection.
- This is a good static artifact audit, not a runtime compatibility result. Do not hand off as device-tested or final release APK.

## 7. Source audit findings

Files inspected on the compatibility branch: `AndroidManifest.xml`, `MainActivity.kt`, `app/build.gradle.kts`, `CMakeLists.txt`, `LibretroHost.cpp`, and `LibretroSession.cpp`.

- Manifest uses Android Storage Access Framework through `ACTION_OPEN_DOCUMENT`; no broad storage permission is requested.
- JNI host is loaded in the `MainActivity` companion initializer. A failure in this initial `System.loadLibrary` can happen before `onCreate`, so the try/catch inside `onCreate` cannot catch that specific host-load failure. Static APK inspection confirms the ARM32 host is packaged, but only ARM32 device startup can verify linker behavior.
- `onCreate` loads PCSX-ReARMed and runs a native probe; probe errors are displayed as `CORE_LOAD_FAILED`.
- Game import uses a temporary `.part` file, validates copied size when available, then renames it. Single-file BIN/IMG/ISO/CHD/PBP is supported by the current UI; multi-file CUE import is explicitly unsupported.
- Surface/activity lifecycle stops the frame loop, saves state, stops audio, and attempts to restart when the surface is valid on resume. Static flow looks coherent but is not runtime-tested.
- Audio uses a dedicated AudioTrack streaming thread; actual sound quality, underruns, and shutdown behavior remain untested.
- Native video converts frames to RGBA on the CPU and calls `ANativeWindow_setBuffersGeometry` from the video callback. This is a performance measurement candidate on T606, not a confirmed bug; do not optimize without device measurements.
- No source changes were made during this audit step.

## 8. Free validation strategy and known limits

- Google Developer Device Platform's public catalog lists a physical Infinix SMART 8 / X6525 device, catalog ID `infinix-x6525-33`, with Automation and Streaming support.
- Actual access requires a Google Cloud project and may incur charges. No billing setup or paid session has been initiated.
- Current plan is to prioritize no-cost static checks, source audit, CI improvements that do not misrepresent x86 as ARM32 runtime, and a physical handset test when the friend's device is available.
- Emulator x86 with ARM translation is not accepted as proof of ARM32 compatibility on X6525.
- No install, first launch, gameplay, audio, memory, thermal, or long-session test has been performed on the physical X6525.

## 9. Next actions

1. Continue reviewing existing CI/test harness and identify free, valid checks for ARM32 packaging and host JNI behavior.
2. Add or improve deterministic tests only where they test real contracts and do not pretend to replace ARM32 device execution.
3. When the physical X6525 is available, test install/startup, native core load, game load, video, audio, touch/controller input, save/load, pause/resume, repeated launches, memory pressure, heat, and longer sessions.
4. Do not claim full compatibility or publish a runtime-tested release until physical-device evidence exists.

## Operating rule

For this Burik Lite repository only: inspect the likely failure path, make a bounded change, run CI, inspect logs and the actual artifact, then update this checkpoint. A successful build is not proof of runtime compatibility. Do not touch the main NASCAR Rumble repository, create a PR, merge, cherry-pick, or synchronize changes back.
