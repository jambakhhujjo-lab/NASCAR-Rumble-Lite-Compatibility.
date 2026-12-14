# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (Run #26 retry passed; latest artifact independently audited)

## 1. Project boundary and rules

- Repository: jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility
- Branch: compat/smart8-x6525-4gb-baseline
- Target: Infinix Smart 8 Indonesia, model X6525; reported 4 GB RAM / 128 GB; Unisoc T606, Mali-G57 MP1; Android 13 Go / XOS 13.
- ABI fixed: 32-bit ARM armeabi-v7a only.
- Scope is narrowly focused on APK installability, launcher Activity registration, ARM32 native packaging/loading, and first startup.
- Do not investigate mapping/gameplay/audio unless evidence shows a direct install/startup blocker.
- 100% free. No paid cloud/device service, no billing, and no emulator reruns without hardware acceleration.
- Do not use the friend's phone as an uncontrolled beta-test device.
- Main NASCAR Rumble repository remains untouched. No PR, merge, cherry-pick, or sync back.

## 2. Source/build baseline

- Imported source baseline: main repo branch feature/touch-controls-editor at commit 56c9e76c7d02f65c686df1a7de28b5fa80c6933d (read-only provenance).
- Namespace com.nascar.rumble; application ID com.nascar.rumble.buriklite.
- AGP 8.7.3; Kotlin 2.0.21; Gradle 8.9; JDK 17.
- compileSdk 35; minSdk 26; targetSdk 35.
- Native ABI filter: armeabi-v7a only.
- JNI host: libnara_libretro_host.so.
- Core: libpcsx_rearmed_libretro.so, PCSX-ReARMed pinned at 739260736b4d6ab22921ffd2391762476199c434, ARMv7 NEON.
- Both native libraries must be ELF32/ARM and packaged under lib/armeabi-v7a/.

## 3. Previously completed work and artifact evidence

- Independent compatibility repository/branch and minimal app subset established.
- Launcher background decode uses RGB_565.
- App icon uses NASCAR Rumble PS1 cover.
- Native audio pull allocation/copy optimization exists, but audio is outside the current milestone.
- ARM32 migration is complete in Gradle, NDK core build, packaging, and ELF verification.
- Run #20 (ID 49294770658) built and uploaded artifact ID 16755490954.
- Run #20 archive SHA-256: d970a63953ee7cd56d4891b6e5e560ae4cf3d2b5b1a3689f0453129c556a7c65.
- Run #20 APK SHA-256: 4301d0c4014706221d896d1e33c17fba9b6d6582e01e4d91d1f0394391efda27.
- Run #20 independent audit passed ZIP integrity, APK package/version/SDK metadata, debug v2 signature, ABI path, ELF32/ARM host and core, native dependency allowlists, and JNI/core exports.
- Run #20 emulator job failed before boot due missing hardware acceleration. No install/startup test ran. Do not rerun that emulator job.

## 4. Source audit: startup blocker and fix

Finding:
- MainActivity previously loaded nara_libretro_host in the companion object initializer.
- If Android's dynamic linker failed to load the JNI host, class initialization could fail before onCreate. The existing try/catch in onCreate could not catch this failure, and the app could exit before showing its launcher/error state.

Fix committed:
- Moved System.loadLibrary("nara_libretro_host") into onCreate, inside the existing try/catch path.
- Host load success is tracked with nativeHostLoaded.
- PCSX core probe success is tracked with nativeCoreReady, requiring the RUNTIME_PROBE_OK result.
- Host failure now produces NATIVE_HOST_LOAD_FAILED in the launcher status.
- Core load/probe failure produces CORE_LOAD_FAILED in the launcher status.
- Game launch is blocked unless both host and core are ready.
- Surface, audio, input, pause/resume, save, and unload native calls are gated on successful core readiness so the launcher can remain open if native loading fails.
- This is defensive startup behavior, not proof that the native libraries will load successfully on X6525.

Commits:
- 0286ab434a81ed18c4d60d5ee8f7cacd32b4a215 - move JNI host load into guarded Activity startup.
- b092a6053a193d965473fa58cced5763da8610e8 - gate native lifecycle calls on successful core probe.

## 5. Free static install/startup contract

Added scripts/verify_startup_contract.py:
- Parses AndroidManifest.xml and verifies .MainActivity has MAIN/LAUNCHER and exported=true.
- Verifies namespace, applicationId, minSdk 26, targetSdk 35, and armeabi-v7a-only ABI.
- Rejects broad storage permissions.
- Verifies host/core System.loadLibrary calls are inside Activity startup in the expected order.
- Verifies core probe, launcher initialization, native readiness flags, game-launch gate, JNI declarations, CMake host target, and native lifecycle readiness guards.
- Clearly reports this as a source-only static check, not an APK install or runtime test.

Checker commits:
- 8916bab039fc985e582fc6c364154a9a34051111 - initial checker.
- f399b40902a8a70f1b07928addb22276ab114415 - guarded startup assertions.
- e63631fb5a4ba19a4cecd32f943ebc81dcf0c76c - verify lifecycle calls are gated on successful core readiness.

Workflow:
- Commit e01bf83714169b511eb1c62c675bb54b4895116c removes unsupported Android x86_64 emulator job and adds static startup contract.
- Workflow now performs ARM32 core build, APK build, static startup contract, APK metadata/signature/alignment/ELF/JNI checks, and artifact upload only.
- No emulator job in corrected workflow. No paid services used.

## 6. CI status and artifact audit

Run #21, ID 49309715793:
- Automatically triggered by initial script commit before workflow correction.
- Build-core succeeded and uploaded artifact; old emulator smoke job was still running at last check.
- Not manually rerun. Ignore emulator result for app compatibility.

Run #22, ID 49309753479:
- Corrected workflow, no emulator job.
- Build, startup contract, APK static checks, and artifact upload all succeeded.
- This run predates the JNI host-load source fix.

Run #23, ID 49310639422:
- Build succeeded.
- Startup checker failed because this run captured the earlier checker assertion that still required JNI host load in the class initializer.
- This is an obsolete test expectation, not a Kotlin compile or APK build failure. Checker was corrected in commit f399b40.

Run #24, ID 49310765796:
- Built source commit f399b40902a8a70f1b07928addb22276ab114415, including guarded host loading in onCreate.
- ARMv7 core build, Gradle APK build, updated startup contract, APK static verification, and artifact upload all succeeded.
- Artifact ID: 16765040218.
- Artifact archive SHA-256: 963a3a6420aafb6c204dd69504fdc090e0002bd74fc59f34176e9925682a13b6.
- Independent archive ZIP integrity passed; archive digest matched GitHub artifact digest.
- APK size: 3,341,683 bytes.
- APK SHA-256: 6d7119313fe3712e1b3c4b739c6ff8f5fe0c816826b5fe69d4a2d36568fe39c2.
- Duplicate APK filenames in artifact were byte-identical; embedded checksum matched.
- Package com.nascar.rumble.buriklite; version 0.1.0 (1); minSdk 26; targetSdk 35.
- Debug RSA 2048 signature; APK Signature Scheme v2 verified by CI. ZIP integrity passed.
- Only ABI payload is armeabi-v7a.
- Independently extracted host and core are ELF32/ARM EABI5.
- Host dependencies: liblog.so, libandroid.so, libdl.so, libm.so, libc.so.
- Core dependencies: libm.so, libdl.so, libc.so.
- All expected JNI host exports and libretro core exports found independently.
- This is static artifact evidence only; no APK install, Activity launch, or physical dynamic linker test occurred.

Run #25, ID 49311195771:
- Automatically triggered by follow-up native lifecycle gating commit b092a60.
- ARMv7 core build, Gradle APK build, static startup contract, APK verification, and artifact upload all succeeded.
- Artifact ID 16766005022.
- Archive SHA-256: fa45ab900699d72e5662c7e6f4c8c3d80d312f2f5c16b9456ae200b7e0b0d23d.
- APK SHA-256: 70984431c761b0a49cdde11f83dc742119eb73fbb966e16e0b1a160ff1fe4bfe.
- Independent ZIP integrity and archive digest passed; embedded APK checksum matched; duplicate APK files were byte-identical.
- Package/version/SDK and debug v2 signature metadata passed.
- Both native payloads independently verified ELF32/ARM EABI5. Host/core dependencies were expected, and required JNI/libretro exports were found.
- This artifact includes native lifecycle calls gated on successful core readiness. It is still static evidence only, not a device install/startup test.

Run #26, ID 49311231485:
- Automatically triggered by latest checker update e63631f.
- Initial Gradle attempt was rate-limited by Maven Central (HTTP 429) while resolving kotlin-reflect, before Kotlin compilation.
- Only the failed build job was retried. The retry completed successfully; no emulator job was present or rerun.
- ARMv7 core build, ELF checks, Gradle APK build, latest startup-contract checker, APK static verification, and artifact upload all succeeded.
- Artifact ID: 16764641855; artifact size 5,054,440 bytes; GitHub artifact SHA-256: 757e1129aa1e30ce18cabb85bbf1cb1e799fde0c1ec07f12133584692cc436a7.
- Downloaded archive independently matched the GitHub SHA-256 and passed ZIP integrity.
- APK SHA-256: 247a6edddce6b7df75992d0c78ea4b2a637a586c27ca3269eb27bdc6aabfbc90. Duplicate APK copies were byte-identical and the embedded checksum matched.
- Package com.nascar.rumble.buriklite; version 0.1.0 (1); minSdk 26; targetSdk 35.
- Debug RSA 2048 signature; APK Signature Scheme v2 verified by workflow report.
- Only native ABI is armeabi-v7a. Host and core independently verified ELF32/ARM EABI5.
- Host dependencies: liblog.so, libandroid.so, libdl.so, libm.so, libc.so. Core dependencies: libm.so, libdl.so, libc.so.
- Expected JNI host exports and libretro core exports were independently found.
- This remains build/static evidence only; no install, Activity launch, or physical X6525 linker/runtime test occurred.

## 7. Evidence separation

**Passed:**
- Run #20 build and independent static APK audit.
- Run #22 corrected workflow build/static verification.
- Run #24 and #25 builds and independent APK audits.
- Run #26 latest source/checker build, static startup contract, APK verification, artifact upload, and independent archive/APK/native payload audit.
- Source inspection confirms native host load now happens inside onCreate and failures are caught for launcher display; native lifecycle calls are gated on successful core readiness.

**Not yet proven:**
- Actual APK installation on X6525.
- Whether Android 13 Go accepts and launches this APK.
- Whether the physical Android ARM32 dynamic linker loads the JNI host and PCSX core successfully.
- Whether the launcher survives first launch on target hardware.

Do not call the APK device-tested or final runtime-ready. Build/static success is not physical install/startup proof.

## 8. Next actions

1. Preserve Run #26 artifact as the latest independently audited build for source commit e63631f.
2. Do not start another build unless source changes or a specific defect is found.
3. Next meaningful compatibility proof requires a controlled, no-cost install/startup check on the actual X6525; do not use the friend's phone as an uncontrolled beta test.
4. If target hardware is not available with permission, keep the physical-runtime status explicitly unverified.

## Operating rule

Work only in this compatibility repository and branch. Keep ABI armeabi-v7a only. 100% free. No unsupported emulator reruns. No unrelated gameplay/mapping/audio investigations. Update this checkpoint and Issue #1 after each meaningful result. Build/static success is not physical runtime proof.
