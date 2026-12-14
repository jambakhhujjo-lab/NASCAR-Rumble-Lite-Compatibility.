# NASCAR Rumble Burik Lite Compatibility

> **LOW-END DEVICE COMPATIBILITY EXPERIMENT**
>
> **NOT THE MAIN PROJECT. NOT A FEATURE-DEVELOPMENT BRANCH. DO NOT MERGE BACK.**

This repository is an isolated compatibility workstream derived from the NASCAR Rumble Android project. Its sole purpose is to investigate and improve installation and runtime compatibility on low-end Android devices, initially targeting the Infinix Smart 8 device family.

## Strict scope

- Verify Android package/install compatibility.
- Audit device ABI support and build every required native dependency for each supported ABI.
- Reduce memory pressure and improve startup/runtime stability on constrained devices.
- Validate APK packaging and installation with evidence from real devices.

## Out of scope

- No unrelated gameplay or UI feature development.
- No feature parity roadmap with the main project.
- No changes to the main repository.
- No pull requests, merges, cherry-picks, or synchronization back into `jambakhhujjo-lab/NASCAR-Rumble-Android`.

## Working rules

1. Keep this repository independent.
2. Treat the main repository as read-only source material.
3. Do not claim device compatibility based only on successful compilation.
4. Record exact device model, Android version, ABI list, physical RAM, install result, and runtime result for every test.
5. Do not publish a beta APK until its artifact, package metadata, native libraries, and checksums are verified.
6. Never infer the Android ABI from the CPU name alone.

## Initial target profile

- Device family: Infinix Smart 8
- Reported target SoC: Unisoc T606 / Mali-G57 MP1; not yet confirmed on the beta tester's exact handset.
- Regional variants exist. The Smart 8 name alone is not sufficient to identify the chipset; some regional listings use different SoCs and model identifiers.
- Android: Android 13 Go / XOS 13 is the reported target profile; exact firmware must be confirmed.
- Physical memory: 3 GB or 4 GB reported; exact capacity must be read from the device.
- Display: 6.6-inch, 720 × 1612; refresh rate depends on configuration.
- Exact model number, firmware ABI list, and physical RAM: **PENDING DEVICE EVIDENCE**.

**Important:** Cortex-A75/A55 CPU cores being 64-bit capable does not prove that the installed Android firmware exposes `arm64-v8a`. The device's reported ABI list must be checked before choosing ARM64-only, ARM32-only, or dual-ABI packaging.

## Current audit status

- Isolated repository initialized and renamed.
- Main source repository inspected read-only.
- Candidate source baseline: `feature/touch-controls-editor`, 76 commits ahead of `main`, 0 behind at the time of audit.
- Existing Android configuration currently packages `arm64-v8a` only.
- PCSX-ReARMed core and JNI host are separate native build outputs; supporting another ABI requires building and packaging both.
- No application source has been copied into this repository yet.
- No compatibility build has been started.
- Real-device model, ABI, and RAM evidence is still required before ABI-specific implementation.
