<div align="center">

# 🌫️ Silent Hill Collection — Native Android Port (ARM64 · Vulkan)

**100% Native AOT x86 → ARM64 Static Recompilation of Silent Hill 2 (Xbox), Silent Hill 3 (PC), Silent Hill 4 (Xbox) & Chaos Legion (PC Bonus) for Android Vulkan**

**Current release: `v1.6.0`** — All 4 titles playable (including **Chaos Legion** at 55–60 FPS!), **Pure-GPU Vulkan 1.1 Compute VS + ARM64 NEON** dual-path for legacy Mali-G57 (Helio G99), **SH3 Manual Mouse Cursor & Archive Mod Picker**, and **Physical Gamepad Analog L2/R2** across all games.

See [CHANGELOG.md](CHANGELOG.md) for full release notes.

[![Platform](https://img.shields.io/badge/Platform-Android%2010%2B%20(ARM64--v8a)-3DDC84?logo=android&logoColor=white)](https://github.com/luhaouyu/SilentHillCollection/releases)
[![Graphics](https://img.shields.io/badge/Graphics-Vulkan%201.1%2B-AC162C?logo=vulkan&logoColor=white)](#architecture--tools)
[![PGO](https://img.shields.io/badge/Optimized-Clang%20PGO%20%2B%20ThinLTO-7C3AED?logo=llvm&logoColor=white)](#architecture--tools)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/luhaouyu/SilentHillCollection?label=Latest%20APK&color=crimson)](https://github.com/luhaouyu/SilentHillCollection/releases)
[![Downloads](https://img.shields.io/github/downloads/luhaouyu/SilentHillCollection/total?label=Downloads&color=orange)](https://github.com/luhaouyu/SilentHillCollection/releases)

<br/>

<img src="docs/screenshots/launcher.png" alt="Silent Hill Collection Android Launcher" width="100%" />

*Dual-Mode 3-Game Collection Launcher (3D Mirror Carousel & Vertical List) with custom video/image backdrops, frosted-glass sheets, and instant game discovery.*

</div>

---

> **⚠️ Legal Disclaimer:** This project contains **zero copyrighted game assets, BIOS files, ISOs, or game data**. You must supply your own legally owned Original Xbox disc images (SH2 & SH4) and Windows PC game files (SH3). *Silent Hill* is a registered trademark of Konami Digital Entertainment.

---

## 🎮 Included Games — One Unified x86 → ARM64 Vulkan Architecture

Every title runs as a **100% Ahead-Of-Time (AOT) statically recompiled native ARM64 shared library** built by our **own unified x86 recompiler (`xbe_recomp`) + unified Vulkan 1.1+ renderer (`vk_backend.cpp`)** inside its own isolated Android process — **no emulator, no JIT/dynarec, no BIOS, no third-party emulation core**.

| Game | Source Edition | Native Engine / Process | Status | Highlights |
| :--- | :--- | :--- | :---: | :--- |
| **Silent Hill 2: Restless Dreams** *(USA)* | Original Xbox (`XDK 3925`) | `libsh2recomp.so` (`:sh2`) | ✅ **Playable (60/90 FPS)** | Smooth Free OTS TPP Camera + Wall & Body Collision Guard, Custom FOV, Pure-GPU Compute VS + ARM64 NEON fallback for legacy Mali VK 1.1, Live Cutscene 30→60/90 FPS Sync |
| **Silent Hill 3** *(EN)* | Windows PC (`PE32 sh3.exe`) | `libsh3pcrecomp.so` (`:sh3`) | ✅ **Playable (60 FPS)** | Static x86→ARM64 Recomp (17,737 funcs), Manual Touchpad Mouse & Puzzle Cursor, Crisp Native Res Scaling, Built-in Archive Mod Manager (`MODS`), Free OTS Camera, True Hor+ Widescreen |
| **Silent Hill 4: The Room** *(USA)* | Original Xbox (`XDK 5849`) | `libsh4recomp.so` (`:sh4`) | ✅ **Playable (60 FPS)** | Room 302 FPV & native Otherworld TPP, Pure-GPU Compute VS + ARM64 NEON fallback for legacy Mali VK 1.1, Wide Frustum Culling Fix, Hor+ Fill Screen, XMV FMV |
| **Chaos Legion** *(EN · Bonus)* | Windows PC (`PE32 ChaosLegion.exe`) | `libchaosrecomp.so` (`:chaos`) | ✅ **Playable (55–60 FPS)** | Static x86→ARM64 Recomp (7,919 funcs), Single-Pass Direct-to-Backbuffer Vulkan (`rp=1`), True 360° Analog + Wall-Safe Touch Orbit Camera, Full Draw Distance & Widescreen Culling, Zero-Stall FUSE Dir Cache |

---

## 📸 Screenshots

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/sh2_tpp.png" alt="Silent Hill 2 OTS TPP Camera 60 FPS" /><br/>
      <sub><b>Silent Hill 2: Restless Dreams</b> — Free OTS TPP Camera locked at 60 FPS on Mali-G57</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/sh4_room302.png" alt="Silent Hill 4 Room 302 60 FPS" /><br/>
      <sub><b>Silent Hill 4: The Room</b> — Room 302 locked at 60 FPS on UNISOC T7250 / Mali-G57</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/sh4_cutscene.png" alt="Silent Hill 4 Cutscene" /><br/>
      <sub><b>Widescreen Cutscenes & Weathered Touch Pad</b> — Realistic moss & dried-blood steel buttons</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/launcher_custom_bg.png" alt="Custom Background Launcher" /><br/>
      <sub><b>Custom Launcher Background</b> — Pick any Image (JPG/PNG/WEBP) or Looping Video (MP4)</sub>
    </td>
  </tr>
</table>

---

## ✨ Full Feature List

### 🎬 Collection Launcher
- **Custom Background Picker (`BG`)**: Use any gallery **Image (`JPG`/`PNG`/`WEBP`)** or **looping muted Video (`MP4`)**, or auto-load 
- **100% Isolated Multi-Process Architecture (`:sh2`, `:sh3`, `:sh4`, `:chaos`)**:
  - Launcher uses 0 MB of native engine RAM.
  - Exiting a game cleanly terminates its isolated process and reclaims 100% of memory.
  - Built-in real-time GitHub Releases update checker with changelog popup.
- **Zero-Friction Auto Discovery**:
  - Auto-scans `/storage/emulated/0/SilentHillCollection/` (including `sh3_pc/` for Silent Hill 3 PC and `chaos_legion/` for Chaos Legion PC).
  - Preserves existing **Silent Hill 2** saves & ISOs in `/storage/emulated/0/SilentHill2/`.

### 🎥 Unified Vulkan 1.1+ Graphics & Camera
- **Single Shared Native Vulkan Renderer (`vk_backend.cpp`)** powering all 4 games (Adreno, Mali & PowerVR TBDR optimized):
  - **Hardware BC1–BC3 → ETC2/EAC O(1) Transcoder** on Mali, PanVK, PowerVR & non-BC Adreno GPUs (cuts texture VRAM & bandwidth **4×–8×** vs BGRA8).
  - **Android Swapchain Pre-Rotation (`preTransform`)**, **Vulkan 1.3 Extended Dynamic State**, **Early-Z/FPK Opaque Pixel Shaders**, **`STORE_OP_NONE` Read-Only Depth**, and pre-pass texture uploads (zero mid-pass TBDR tile flushes).
  - **Legacy Mali-G57 Vulkan 1.1 (`r32p1`, e.g. Helio G99) Pure-GPU Compute Vertex Engine**: Automatically runs NV2A vertex shaders for SH2 & SH4 on the GPU via Vulkan 1.1 Compute Shaders (with automatic 4-wide ARM64 NEON fallback), eliminating black screens, cutscene flicker, and CPU vertex bottlenecks.
  - **Chaos Legion Single-Pass Vulkan Fast Path & Zero-Stall FUSE Cache**: Uses Capcom's Direct-to-Backbuffer path (`rp=1`, `2–3 ms` render time, 55–60 FPS), preserves full `zFar=1024` draw distance & 16:9/20:9 frustum culling, guards Ultimate framebuffer-feedback glow & libvorbis OOB reads, and caches Android FUSE directory listings in RAM to eliminate Stage 1 / cutscene loading stalls.
  - **Pipeline warmup**: replays saved pipeline recipes at startup using the Vulkan driver cache. New draws wait for an exact pipeline, including blend and color write state. Disk writes run in the background.
  - **3-Tier big.LITTLE CPU Affinity** pinning game & render threads to big cores + Android ADPF hints.
  - **AMD FidelityFX FSR 1.0 (FP16 Single-Pass EASU + RCAS)** filter in Settings, alongside Sharpen, Vivid, CRT, and FXAA.
  - Translates **Xbox NV2A** vertex/pixel combiners AND **PC Direct3D 8 (`vs_1_1`, `ps_1_1`–`ps_1_4`)** bytecode natively into FP16-optimized HLSL → SPIR-V via in-process `glslang`.
  - Hidden-visibility, `__restrict`, `-ffp-contract=fast` FMA + **Clang ThinLTO** (optional PGO) recompiled ARM64 codegen.
- **Free Over-The-Shoulder (OTS) TPP Camera *(Silent Hill 2)***:
  - Toggle between **Free OTS TPP** and **Classic Fixed Camera** live in Settings.
  - Smooth exponential wall-collision spring, multi-angle corner whiskers, left-shoulder fallback, and tight-space body-exclusion cylinder prevent both abrupt snapping and clipping into James; right-side touch drag / Right Stick orbits smoothly; L2 re-centers.
  - Adjustable **Custom FOV Slider**.
- **Display & Performance Controls**:
  - **Aspect Ratio**: `4:3` · `16:9 Widescreen` · `Fill` (true Hor+ widescreen with wide CPU frustum culling & edge-to-edge cutout support).
  - **Frame Rate Targets**: `30 FPS` · `60 FPS` · `90 FPS` (with hybrid sleep+spin pacing & live cutscene/ADXT 30 FPS subtitle sync in SH2 that automatically unlocks back to 60/90 FPS after every cutscene) + VSync toggle.
  - **Internal Resolution Scaling**: `75%` · `100% (Native)` · `150%` · `200%` + Anisotropic Filtering (`1x–16x`) + FXAA.
  - **Performance defaults**: **Film Grain / Noise OFF**, **SH3 Realtime Shadow OFF** (skips three render passes; toggleable in the overlay), **Verbose Logging OFF** (`icall:` sampling only when enabled for debugging; `perf:` telemetry always logged).

### 🎮 Controls, Audio & Diagnostics
- **Photorealistic Mobile Touch Controls (`LiquidGlassPadView`)**:
  - Custom weathered steel, moss & dried-blood frames with game-specific survival horror icons (`Action`, `Run`, `Light`/`Equip`, `Map`/`Cancel`, `L1/L2/R1/R2`, D-Pad, Analog Stick).
  - Full **Interactive Layout Editor**: drag, resize, adjust opacity, or reset anytime.
- **Full Physical Gamepad Support (Bluetooth & USB)**:
  - Works across the Launcher and all 4 games via SDL3 Gamepad API + Android `InputDevice` analog trigger forwarding (`AXIS_LTRIGGER`/`AXIS_BRAKE`, `AXIS_RTRIGGER`/`AXIS_GAS`, and digital `L2`/`R2` buttons), mapped to Xbox XAPI for SH2/SH4 and DirectInput8 / DualShock2 analog packets for SH3 PC & Chaos Legion.
- **SH3 PC Manual Mouse & Puzzle Cursor**:
  - Toggle the dedicated on-screen **Mouse** button during point-and-click puzzles (such as keypads and bookshelves) to move a smooth relative touchpad cursor and click directly.
- **Native Low-Latency 48 kHz Audio**:
  - **SH2 / SH4**: Custom Xbox DirectSound HLE + 3D spatial rolloff + Criware ADX / XMV streaming via SDL3 AudioStream.
  - **SH3 PC**: Real-time 48 kHz stereo float DirectSound8 mixer via SDL3 AudioStream.
- **In-Game Console Overlay Menu & Live Log Viewer**:
  - Real-time FPS / frame-time HUD, live settings without restart, minimalist crimson progress-bar boot screen, and log viewer/exporter.
  - **Native in-game saves only** (Save Anywhere / overlay save tab removed in `v1.5.1`); optional SH3 `icall:` CPU sampling under **LOGS → Verbose Logging** for profiling.

---

## 🛠️ Architecture & Tools

All three games share **one unified static-recompilation & Vulkan engine**:

| Component | Technology / Tool | Role |
| :--- | :--- | :--- |
| **Unified x86 Recompiler** | `xbe_recomp` (`C++20` + Zydis) | AOT translates both **Xbox XBE** (`default.xbe`) and **Windows PE32** (`sh3.exe`) x86 → C++ → ARM64 native code |
| **Xbox Runtime HLE** | `sdk/runtime/` (`XDK 3925` & `5849`) | Native Xbox kernel, XAPI, Direct3D 8 NV2A, DirectSound & XISO mounting for SH2 & SH4 |
| **Win32 / DX8 Bridge** | `engine/win32/` (`C++20`) | Native Win32 (`KERNEL32`, `USER32`, `WINMM`, `GDI32`, `ADVAPI32`, `OLE32`) + `Direct3D8`, `DirectSound8`, `DirectInput8` COM bridge for SH3 PC |
| **Unified GPU Backend** | `engine/video/vk_backend.cpp` (`Vulkan 1.1+`) | Single Vulkan renderer for NV2A & PC D3D8 fixed-function + SM1.1–1.4 shaders |
| **Shader Compiler** | `KhronosGroup/glslang` (in-process) | Runtime HLSL → SPIR-V compilation on Android with disk cache |
| **Window / Input / Audio** | `SDL3` (`release-3.4.16`) | Android `ANativeWindow`, Bluetooth/USB Gamepad, 48 kHz low-latency audio |
| **Build & CI** | Android NDK r28 (`Clang 19` + PGO + ThinLTO) · CMake 3.31 · Gradle 8.7 | Automated GitHub Actions release builds (`arm64-v8a`, 16 KB page-size aligned) |

---

## 📥 Setup & Installation

### Requirements
- **Android 10+** (`API 29+`) — **64-bit (`arm64-v8a`) ONLY**
- **Vulkan 1.1+** capable GPU (Adreno 6xx/7xx, Mali-G57/G68/G77/G78/Immortalis, Xclipse)

### Steps
1. Download the latest APK from **[Releases](https://github.com/luhaouyu/SilentHillCollection/releases)** and install it.
2. Place your legally owned game files:
   - **Silent Hill 2 & Silent Hill 4 (Original Xbox ISOs):**
     ```text
     /storage/emulated/0/SilentHillCollection/
     ├── Silent Hill 2 - Restless Dreams.iso
     └── Silent Hill 4 - The Room.iso
     ```
   - **Silent Hill 3 (Windows PC files — `sh3.exe` + `data/` folder):**
     ```text
     /storage/emulated/0/SilentHillCollection/sh3_pc/
     ├── sh3.exe
     └── data/
     ```
   - **Chaos Legion *(Bonus Game)* (Windows PC files — `ChaosLegion.exe` + game folders):**
     ```text
     /storage/emulated/0/SilentHillCollection/chaos_legion/
     ├── ChaosLegion.exe
     └── TIM/ ...
     ```
3. Launch **Silent Hill Collection**, grant **All files access**, pick your game, and tap **PLAY**.

### SH3 PC Archive Mods (`MODS` Button)

Select **Silent Hill 3** in the launcher and tap **MODS** to import `.zip` / `.arc` archive mod packs cleanly, or extract replacement `.arc` files manually into `sh3_pc/mods/data/` mirroring `sh3_pc/data/` (for example, `sh3_pc/mods/data/chrpl.arc`). Keep the original `sh3_pc/data/` intact. Switch between **Original**, imported packs, or **Manual** right from the launcher.

### Check an Xbox ISO (`CEK ISO` Button)

Select **Silent Hill 2** or **Silent Hill 4** and tap **CEK ISO**. The launcher verifies non-empty game files offline against reference SHA-256 digests so you can spot truncated or corrupted ISOs immediately.

### Verified Executables
| Game | Expected File | Verified SHA-1 |
| :--- | :--- | :--- |
| **Silent Hill 2: Restless Dreams** | Original Xbox ISO (`default.xbe`) | `d17c832b5a2ea08ec98360e2e5e16e012793caa2` |
| **Silent Hill 3** | Windows PC (`sh3_pc/sh3.exe` + `data/`) | `aa2aca6dba19bf510c9c2e92eefdc15e98266581` |
| **Silent Hill 4: The Room** | Original Xbox ISO (`default.xbe`) | `b1de953b8a85c99a60442ab9c3e0a5e60c8823f9` |
| **Chaos Legion** *(Bonus)* | Windows PC (`chaos_legion/ChaosLegion.exe`) | `e92a05946c13d293cc9b29d5d23de7d8296b1d69` |

---

## 📊 Tested Performance

| Device / SoC | GPU | Recommended Settings | Performance |
| :--- | :--- | :--- | :--- |
| **TECNO KN3 (UNISOC T7250)** | Mali-G57 (Vulkan 1.3) | 100% Scale · 60 FPS · Grain OFF · Shadows OFF | **SH2:** 54–60 FPS · **SH3 PC:** 58–60 FPS · **SH4:** 57–60 FPS · **Chaos Legion:** 55–60 FPS (`rp=1`, `2–3 ms`) |
| **MediaTek Helio G99** | Mali-G57 MC2 (Vulkan 1.1) | 75–100% Scale + FSR 1.0 · 60 FPS · Aniso 2x | **SH2 / SH4 (Compute VS):** 50–60 FPS · **SH3 PC / Chaos Legion:** 55–60 FPS |
| **Snapdragon 680 / 7xx / 8xx** | Adreno 6xx / 7xx | 100–200% Scale · 60/90 FPS · Aniso 4x–8x | **SH2 / SH4 / SH3 PC / Chaos Legion:** 60–90 FPS |

---

## 🏗️ Building from Source

1. Place your legally extracted game executables in:
   - `assets/sh2/default.xbe`
   - `assets/sh3_pc/sh3.exe`
   - `assets/sh4/default.xbe`
2. Ensure **Android SDK (`platform-34`)**, **NDK `28.2.13676358`**, **CMake `3.31.6`**, **JDK 17**, and a host C++20 compiler (`g++`/`clang++` + `ninja`) are installed.
3. Run:
   ```bash
   chmod +x build.sh gradlew
   ./build.sh
   ```
   The compiled APK will be generated at `android/build/outputs/apk/release/android-release.apk`.

---

## 🙏 Credits & Acknowledgments

### Author & Maintainer
- **Carmenestar (`luhaouyu`)** — Creator & lead maintainer of **Silent Hill Collection** (`https://github.com/luhaouyu/SilentHillCollection`): unified Vulkan 1.1+ Android renderer (`vk_backend.cpp`), PE32/Win32/DX8/DirectSound8/DirectInput8 bridges, SH2/SH3/SH4/Chaos Legion ARM64 ports, OTS TPP camera, Compute VS / NEON dual-path, multi-process Android launcher, touch pad (`LiquidGlassPadView`), and CI/PGO build system.

### Games & Original Creators
- **Konami / Team Silent** — Original creators of *Silent Hill 2*, *Silent Hill 3*, and *Silent Hill 4: The Room*.
- **Capcom** — Original creator of *Chaos Legion*.

### Open-Source Components & Toolchain
| Project | Version | License | Used for |
| :--- | :--- | :--- | :--- |
| [SDL3](https://github.com/libsdl-org/SDL) | `release-3.4.16` | zlib | Android `ANativeWindow`, Vulkan surface, Bluetooth/USB gamepad, 48 kHz low-latency audio stream |
| [Khronos glslang](https://github.com/KhronosGroup/glslang) | `15.1.0` | BSD-3-Clause / Apache-2.0 | In-process HLSL (D3D8 / NV2A) → SPIR-V shader compilation with disk cache |
| [Zydis](https://github.com/zyantific/zydis) | `4.1.1` | MIT | x86 instruction decoding in the `xbe_recomp` static recompiler |
| [tomlplusplus](https://github.com/marzer/tomlplusplus) | `3.4.0` | MIT | `config/*.toml` and `settings.toml` parsing |
| [XboxXBE-Recomp](https://github.com/TGP482/XboxXBE-Recomp) (`sdk/tools`) | bundled / `main` | see upstream | Base `xbe_recomp` / `xbe_symbols` recompiler SDK extended for PE32 + unified Vulkan |
| [Khronos Vulkan Headers](https://github.com/KhronosGroup/Vulkan-Headers) | Android NDK r28 | Apache-2.0 | Vulkan 1.1+ / 1.3 extended dynamic state, dynamic rendering |
| [AMD FidelityFX FSR 1.0](https://github.com/GPUOpen-Effects/FidelityFX-FSR) | in-house FP16 EASU+RCAS | MIT | Optional FSR 1.0 upscaling filter |
| **Android NDK r28 (Clang 19)**, **CMake**, **Gradle 8.7** | NDK `28.2.13676358` | Apache-2.0 / GPL | AOT ARM64 codegen, optional Clang PGO + ThinLTO, 16 KB page-aligned APK |

---

## 📄 License & Copyright

**Copyright © 2026 Carmenestar ([luhaouyu](https://github.com/luhaouyu))** — Official repository: [`https://github.com/luhaouyu/SilentHillCollection`](https://github.com/luhaouyu/SilentHillCollection)

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) and [NOTICE](NOTICE) files for full details.

> **Redistribution Notice (GPL-3.0 Sections 4, 5(a) & 6):** Forks or mirrors must keep original copyright and author attribution intact, carry prominent notices stating any modifications and dates, and publish the **exact Corresponding Source Code** for any modified or re-signed APK binaries distributed.
