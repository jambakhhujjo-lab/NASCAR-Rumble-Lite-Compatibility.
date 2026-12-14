# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (Run #20 artifact audited; free install/startup static contract added; unsupported emulator job removed)

## 1. Project boundary

- Independent repository: jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility
- Working branch: compat/smart8-x6525-4gb-baseline
- This checkpoint applies only to NASCAR Rumble Burik Lite.
- Main NASCAR Rumble repository is not opened or modified in this workstream.
- No PR, merge, cherry-pick, or synchronization to the main repository.
- Scope narrowed per user direction: installability, launcher Activity registration, ARM32 native packaging/load path, and app startup. Do not investigate unrelated controller mapping/gameplay/audio unless evidence shows it blocks installation or startup.
- 100% free: no paid cloud/device service, no billing setup, no paid testing suggestion, and no emulator reruns without hardware acceleration.
- The friend's handset is not to be used as an uncontrolled beta-test device.

## 2. Target profile and fixed compatibility decision

- Target: Infinix Smart 8 Indonesia, model X6525.
- Reported configuration: 4 GB RAM / 128 GB storage.
- SoC: Unisoc T606; GPU: Mali-G57 MP1.
- OS profile: Android 13 Go / XOS 13.
- ABI decision is fixed: **32-bit ARM armeabi-v7a only**.
- Do not reopen the ABI choice or add ARM64/x86 as target ABI.

## 3. Source and build configuration

- Read-only source baseline: jambakhhujjo-lab/NASCAR-Rumble-Android, imported branch feature/touch-controls-editor, source commit 56c9e76c7d02f65c686df1a7de28b5fa80c6933d.
- Android namespace: com.nascar.rumble (JNI compatibility).
- Application ID: com.nascar.rumble.buriklite.
- AGP 8.7.3; Kotlin 2.0.21; Gradle 8.9; JDK 17.
- compileSdk 35; minSdk 26; targetSdk 35.
- Native ABI filter: armeabi-v7a only.
- JNI host: libnara_libretro_host.so.
- PCSX-ReARMed core: libpcsx_rearmed_libretro.so, upstream pinned commit 739260736b4d6ab22921ffd2391762476199c434, built for ARMv7 NEON.
- Both native libraries must be ELF32/ARM and packaged under lib/armeabi-v7a/.

## 4. Completed implementation and audit

1. Isolated compatibility repository and branch established. Main repo remains untouched.
2. Minimal launcher, touch overlay, JNI host, and native session imported.
3. Launcher background decode changed to RGB_565.
4. Launcher icon changed to NASCAR Rumble PS1 cover.
5. Native audio pull optimized to fill reusable Kotlin PCM buffer directly. Audio runtime is not part of current install/startup scope.
6. ARM32 migration completed in Gradle, NDK build, packaging, and ELF checks.
7. Run #20 artifact independently downloaded and audited:
   - Run ID 49294770658; artifact ID 16755490954.
   - Archive SHA-256: d970a63953ee7cd56d4891b6e5e560ae4cf3d2b5b1a3689f0453129c556a7c65.
   - APK SHA-256: 4301d0c4014706221d896d1e33c17fba9b6d6582e01e4d91d1f0394391efda27.
   - APK package com.nascar.rumble.buriklite, version 0.1.0 (1), minSdk 26, targetSdk 35.
   - Debug signature v2 verified; APK ZIP and alignment checks passed.
   - APK contains only armeabi-v7a; host and core independently verified as ELF32/ARM EABI5; native dependencies and JNI/core exports passed static inspection.
8. Source audit:
   - Manifest has exported .MainActivity with MAIN/LAUNCHER filter and landscape orientation.
   - No broad storage permission is requested; game selection uses Storage Access Framework.
   - JNI host is loaded from the MainActivity companion initializer before onCreate. If this load fails, a try/catch inside onCreate cannot catch that initializer failure.
   - Core load and probeCore happen in onCreate inside a try/catch and display CORE_LOAD_FAILED on failure.
   - This is static source understanding only, not proof of successful linker/runtime behavior.

## 5. Latest CI status and change just made

Run #20:
- Build-core, APK build, static artifact verification, and artifact upload succeeded.
- Emulator runtime job failed before boot because the GitHub-hosted Linux runner lacked hardware acceleration. No install, launch, native runtime, or relaunch test ran.
- Do not repeat this emulator job or describe it as an app failure/success.

New free static startup check:
- Added scripts/verify_startup_contract.py.
- Checks manifest XML, MAIN/LAUNCHER Activity, exported flag, package ID, namespace, SDK levels, ARM32-only Gradle ABI, no broad storage permission, host/core System.loadLibrary calls, startup core probe, launcher initialization, JNI declarations, and CMake host target.
- Output explicitly labels itself STATIC_STARTUP_CONTRACT_OK and states that no APK install, ARM32 execution, or device startup was tested.
- This check does not replace a real install or runtime test.

CI workflow change:
- Added the static startup-contract check after APK compilation.
- Removed the Android x86_64 emulator runtime-smoke job. The previous runner could not boot without hardware acceleration, and x86 translation was not acceptable proof of physical ARM32 compatibility.
- Workflow now focuses on ARM32 core build, APK build, source contract, static APK/native checks, and artifact upload.
- No paid service is used or required.

Commits:
- 8916bab039fc985e582fc6c364154a9a34051111 - add static startup/install contract script.
- e01bf83714169b511eb1c62c675bb54b4895116c - remove unsupported emulator job and add startup-contract step.

CI note:
- Commit 8916bab automatically triggered run #21 while the previous workflow definition still contained the emulator job. This was an automatic push trigger, not a manual rerun. The workflow was then corrected in commit e01bf83. Check the run status, but do not manually rerun its emulator job.

## 6. Evidence status

**Passed (build/static evidence):**
- Run #20 compiled the ARM32 core and APK.
- APK metadata, ZIP integrity/alignment, signature, checksum, ELF architecture, native dependencies, JNI exports, and core exports passed independent/static verification.
- Source inspection confirms the launcher Activity and native load/probe call sequence.
- A deterministic source-level startup contract check has been added to CI.

**Not yet proven:**
- Actual APK installation on X6525.
- Whether Android 13 Go on the target accepts and launches this exact APK.
- Whether Android's ARM32 dynamic linker loads the JNI host and PCSX core successfully on the physical device.
- Whether the Activity survives first launch on the target.

No claim of physical install/startup success is allowed until such a test actually occurs. No final runtime-tested APK handoff yet.

## 7. Next actions

1. Check automatic run #21 and then the first run using the corrected workflow. Do not manually rerun the old emulator job.
2. Confirm the new static startup-contract step passes in CI.
3. Inspect the newly produced APK independently: package, min/target SDK, signature, ABI paths, ELF32/ARM, dependencies, JNI/core exports, ZIP integrity, checksum.
4. Keep source changes limited to defects directly affecting installability, launcher Activity registration, native library packaging/loading, or startup.
5. Physical X6525 install/startup/native-load testing is deferred until it can be done at no cost and without treating the friend as a beta tester.

## Operating rules

- 100% free. No Google Cloud billing, paid device labs, or paid service.
- Do not rerun emulator CI without hardware acceleration.
- Do not broaden into gameplay/control mapping/audio investigations absent a startup blocker.
- Keep armeabi-v7a only.
- Do not touch the main NASCAR Rumble repository or create PR/merge/cherry-pick/sync changes to it.
- Update this checkpoint and Issue #1 after every meaningful change/result.
- Build success and static audit are not physical runtime proof.
