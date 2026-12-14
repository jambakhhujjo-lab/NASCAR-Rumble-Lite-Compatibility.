# Burik Lite Project Checkpoint

Last updated: 2026-12-14

## Fixed project boundaries

- Independent repository: `jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility`
- Working branch: `compat/smart8-x6525-4gb-baseline`
- Main NASCAR Rumble repository is read-only source material.
- No PR, merge, cherry-pick, or synchronization back to the main repository.
- Scope is limited to install/package compatibility, ABI/native support, startup, memory pressure, and runtime stability.

## Target handset

- Infinix Smart 8 Indonesia, reported model X6525.
- 4 GB RAM / 128 GB storage.
- Unisoc T606, Mali-G57.
- Android 13 Go / XOS 13.
- Exact Android user-space ABI on the tester's handset remains **unverified**.

## Completed checkpoints

1. **Repository isolation:** completed. Separate repository and compatibility branch exist.
2. **Target profile:** completed using the reported Indonesian 4/128 GB model. ABI remains an explicit open item.
3. **Source baseline import:** completed from `NASCAR-Rumble-Android` branch `feature/touch-controls-editor`, source commit `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`.
4. **Initial native + APK build:** completed. GitHub Actions run #3, commit `5071a45e7168f0bd46b06d83d7dba00906e8d7a8`, conclusion `success`.
5. **APK package verification:** completed. GitHub Actions run #4, commit `cbccc79b6c68760e1c22bad4a1c957509ccbad98`, conclusion `success`.
   - Artifact: `nascar-rumble-burik-lite-arm64-debug`
   - Artifact ID: `16723702690`
   - Artifact ZIP SHA-256: `8a680765100a303b768acb9b358e8109ace88cbccf385e8c3c5b5f578364ccf6`
   - APK size: 4,111,187 bytes
   - APK SHA-256: `79012e568d643f0cd56ec6bd6b94776edcec03fd5b3bc06e4a77594e86647030`
   - Package: `com.nascar.rumble.buriklite`
   - Version: `0.1.0 (1)`
   - minSdk 26; targetSdk 35
   - Native payload: `libnara_libretro_host.so` and `libpcsx_rearmed_libretro.so`, both under `arm64-v8a` only.
   - APK signature verified with Android debug key; this is not a production release signature.
   - ZIP alignment, package identity, native ELF architecture, JNI exports and required APK contents passed CI checks.

## Open checkpoints

6. **Real device ABI confirmation:** pending. Do not infer 32-bit-only or 64-bit support from the chipset, Go branding, or third-party model listings.
7. **Installation and first launch on X6525:** pending.
8. **Game load, video, audio, touch input and save-state runtime checks:** pending.
9. **RAM pressure, thermal behavior and longer session stability:** pending.
10. **Release candidate:** blocked until real-device validation is complete.

## Static review findings / next work

- The APK is ARM64-only. Do not hand it out as confirmed compatible until the handset ABI is known.
- The launcher currently decodes a 1672 × 941 background bitmap. Review decode memory and scaling before low-memory runtime testing.
- The launcher icon preparation script still downloads its source image during CI. Make this input deterministic in a later build-hygiene checkpoint.
- UI build label now matches package version 0.1.0 (commit `3741213511b88ffe153a11b80453bbbd693e836c`).
- CI run #5 is checking the JNI host's dynamic dependencies as well as the core; result pending.
- Extend CI to check the JNI host's dynamic dependencies as well as the core.
- A successful build and APK verification do not prove installation or gameplay on the target handset.

## Operating rule

For each code checkpoint: inspect likely failure modes first, make a bounded change, run CI, inspect failure logs or the produced APK, then update this checkpoint. Never claim runtime compatibility without real-device evidence.
