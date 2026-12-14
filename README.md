# NASCAR Rumble Burik Lite Compatibility

> **ISOLATED LOW-END DEVICE COMPATIBILITY WORKSTREAM**
>
> **NOT THE MAIN PROJECT. DO NOT MERGE BACK.**

This repository is an independent compatibility build derived from the NASCAR Rumble Android source. Its target is the Indonesian Infinix Smart 8, model **X6525**, reported as **4 GB RAM / 128 GB storage**.

## Strict scope

- Android package and installer compatibility.
- ARM32 ABI and native-library compatibility.
- Startup, memory pressure, and runtime stability on the target class of device.
- APK structure, artifact integrity, and real-device validation.

No unrelated gameplay or UI feature development. The main repository is read-only source material. No PR, merge, cherry-pick, or synchronization back to the main repository.

## Target device profile

- Model: Infinix Smart 8 Indonesia, X6525
- RAM/storage: 4 GB / 128 GB (reported)
- SoC: Unisoc T606; GPU: Mali-G57 MP1
- OS: Android 13 Go / XOS 13 (reported)
- Display: 6.6-inch IPS, 720 × 1612, up to 90 Hz

## Compatibility decision

- Selected ABI: **32-bit ARM `armeabi-v7a` only**.
- This is the explicit project target selected for the locally sold Indonesian variant family.
- The APK must package both the JNI host and PCSX-ReARMed core under `lib/armeabi-v7a/`.
- This project decision is not proof of successful installation or runtime operation on a physical X6525.

## Source baseline

- Read-only source repository: `jambakhhujjo-lab/NASCAR-Rumble-Android`
- Imported branch: `feature/touch-controls-editor`
- Source head at import: `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`
- Imported Android namespace remains `com.nascar.rumble` for JNI symbol compatibility.
- Application ID: `com.nascar.rumble.buriklite`, allowing coexistence with the main app.
- PCSX-ReARMed is built in CI from pinned upstream commit `739260736b4d6ab22921ffd2391762476199c434`; upstream source is not vendored here.

## Current implementation

- Independent compatibility repository and working branch: `compat/smart8-x6525-4gb-baseline`.
- Minimal launcher, touch overlay, controller mapping, JNI host, and native session source.
- Launcher background decode uses RGB_565 to reduce bitmap memory.
- Native audio pull fills the reusable Kotlin PCM buffer directly, avoiding a temporary native vector allocation and copy.
- PCSX-ReARMed is built for ARMv7 NEON.
- JNI host loading now happens inside Activity onCreate under error handling, rather than in a static initializer. A host/core load failure is displayed on the launcher; game launch and native callbacks are gated on successful native readiness.
- CI checks APK metadata, signature, ZIP alignment/integrity, JNI/core symbols, ELF32/ARM architecture, ABI packaging path, checksums, and a source-level install/startup contract. No emulator job is used.

## Latest verified artifact status

- GitHub Actions run #20, ID `49294770658`, produced an ARM32 debug APK and passed build plus static artifact checks.
- Artifact ID: `16755490954`.
- Artifact archive SHA-256: `d970a63953ee7cd56d4891b6e5e560ae4cf3d2b5b1a3689f0453129c556a7c65`.
- APK SHA-256: `4301d0c4014706221d896d1e33c17fba9b6d6582e01e4d91d1f0394391efda27`.
- APK package: `com.nascar.rumble.buriklite`; version `0.1.0 (1)`; minSdk 26; targetSdk 35.
- APK is debug-signed, contains only `armeabi-v7a`, and both native libraries were independently verified as ELF32/ARM.
- The artifact passed independent ZIP, checksum, package metadata, signature, native dependency, and ELF inspection.

## Runtime validation status

**Physical-device runtime is not yet verified.** Run #20's emulator job failed before the emulator booted because the GitHub-hosted Linux runner did not provide hardware acceleration. No install, startup, JNI runtime, game load, audio, controls, or gameplay test ran in that job. This is a CI environment failure, not evidence of an app crash or successful launch. A source-level fix now catches JNI host-load failures inside onCreate so the launcher can report the error instead of failing during class initialization; this fix still needs CI build/static verification and physical runtime testing.

Paid cloud/device testing is explicitly out of scope. The project will use free source/static checks and a physical handset test only if the device becomes available without cost.

## Validation rules

A successful Gradle build proves compilation and packaging only. Before any handoff, verify:
1. APK exists and passes ZIP integrity checks.
2. Package ID, version, min SDK, and target SDK.
3. Every packaged native library's ABI and ELF machine.
4. Required JNI/core symbols and native dependencies.
5. File size and SHA-256 checksum.
6. Installation and startup on an ARM32-capable physical target.
7. For the current milestone, prioritize install, first launch, and native host/core load. Gameplay, graphics, audio, input, save/load, and long-session testing are deferred.

Do not describe the APK as fully compatible or hand it over as runtime-tested until the relevant device tests have actually passed. A successful build or static audit is not proof that it installs or runs on the Infinix Smart 8.
