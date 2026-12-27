# FTB University 1.19 v1.5.3 (Path Traced + Distant Horizons)

FTB University 1.19 v1.5.3 (MC 1.19.2 Forge) with native Vulkan Hardware-RT + SER Path Tracing, Distant Horizons 3.5.0, and 1-click client & server installer.

![FTB University 1.19 rendered with native Vulkan Hardware Path Tracing + Distant Horizons (1.50 ms GPU)](screenshots/ftbuniversity_pathtraced.png)

## Features

- **Real-Time Vulkan Hardware Path Tracing:** Native hardware ray tracing (with NVIDIA SER, ReSTIR-GI, 5-pass SVGF denoising, ACES filmic tonemapping, dynamic torches/lanterns, and full modded block/texture support).
- **Distant Horizons Pre-Tuned for Path Tracing:** Automatically installs Distant Horizons (`3.5.0 (LGPL-3.0)`) with PT-tuned configs (`lodChunkRenderDistanceRadius = 128`, double-cloud prevention, seamless fog/depth handoff, silenced memory/compat warning spam, and server-side LOD streaming).
- **Bot-Ready Architecture:** Focused on Path Tracing + Distant Horizons out of the box, leaving an open door for future AI Companion Bot support.
- **Quality of Life & Controls:** Alpha 1.0.16 over-the-shoulder F5 camera (`F8`), responsive Path Tracer options UI (`Options -> Path Tracer...`), audio ON by default on first boot, and 100% multiplayer compatibility.
- **1-Click Client & Dedicated Server Installer:** Downloads official upstream modpack files directly from official CDNs and sets up either a MultiMC/Prism Launcher client instance or a ready-to-run dedicated server.

## Requirements

- **OS:** Windows 10/11 (64-bit) or Linux/macOS (via `python3 install.py`)
- **Launcher (Client):** [MultiMC](https://multimc.org/) or [Prism Launcher](https://prismlauncher.org/)
- **Java:** Java 17
- **Python:** Python 3.10+ (for running `install.py`)
- **GPU:** Vulkan Ray Tracing capable GPU recommended (NVIDIA RTX 20/30/40/50 series or AMD RX 6000/7000/9000 series)
- **RAM:** `8192 MB` allocated to Minecraft by default

## 1-Click Installation

### Client (MultiMC / Prism Launcher)

1. Download or clone this repository:
   ```powershell
   git clone https://github.com/MrMcClean1/Minecraft-FTB-University-1.19-Pathtraced.git
   cd Minecraft-FTB-University-1.19-Pathtraced
   ```
2. Double-click **`install.bat`** (or run `powershell -ExecutionPolicy Bypass -File install.ps1`).
3. Follow the prompt (auto-detects MultiMC or Prism Launcher, or pass `-LauncherDir "C:\Path\To\MultiMC"`).
4. Open MultiMC / Prism Launcher and launch **`FTB University 1.19 v1.5.3 (Path Traced + Distant Horizons)`**!

### Dedicated Multiplayer Server

Build a 100% multiplayer-compatible dedicated server folder (with client-only mods stripped and server-side Distant Horizons LOD streaming enabled):

```powershell
python install.py --server "C:\MinecraftServers\FTBUniversity-1.19"
```

Or on Windows:
```powershell
.\install.bat -Mode server -ServerDir "C:\MinecraftServers\FTBUniversity-1.19"
```

## In-Game Controls

- **`F6`**: Toggle Vulkan Path Tracing ON / OFF live
- **`F8`**: Cycle F5 camera style (Shoulder Right / Shoulder Left / Behind-the-Back)
- **`Options -> Path Tracer...`** (or Pause Menu -> `Path Tracer...`): Adjust bounces, reflections, render scale, Distant Horizons blend, sky/weather effects, and dimension presets

## Source Code & Licensing

- Full Minecraft `1.19.2` Path Tracer source code is included directly in `pathtracer/` (build with `./gradlew build`).
- All original code, configs, and installers in this repository are licensed under the **MIT License** (see [LICENSE](LICENSE)). Free to use, modify, and share with credit to **MrMcClean**.
- Upstream modpack and third-party mod attributions are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
