<div align="center">

# 🏗️ StructuraTwin
### Building Infrastructure Mapping, 3D Reconstruction & Digital Twin System for Android

[![Build APK](https://github.com/shahalamlaskarofficial/StructuraTwin-Android/actions/workflows/auto-extract-build.yml/badge.svg)](https://github.com/shahalamlaskarofficial/StructuraTwin-Android/actions)
![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![ARCore](https://img.shields.io/badge/ARCore-Depth%20API%20%2B%20Fallback-00C4CC?style=for-the-badge&logo=google&logoColor=white)
![OpenGL ES](https://img.shields.io/badge/3D%20Engine-OpenGL%20ES-5586A4?style=for-the-badge&logo=opengl&logoColor=white)
![Offline First](https://img.shields.io/badge/Mode-100%25%20Offline--First-22C55E?style=for-the-badge&logo=sqlite&logoColor=white)

*Scan buildings with ARCore or IMU sensors, edit multi-floor 2D blueprints, inspect interactive 3D digital twins, and manage security, fire safety & MEP assets—completely offline.*

</div>

---

## ✨ Key Features

### 📡 1. Automatic Building Scanning
* 🎯 **ARCore + Depth API**: Detects horizontal floors, ceilings, and vertical wall planes in real time where supported.
* 🧭 **Smart Hardware Fallback**: Automatically switches to **CameraX + IMU Sensor Dead-Reckoning** (gyroscope, accelerometer, rotation vector) on phones without ARCore or depth sensors.
* 🏷️ **Honest Data Provenance**: Every element is tagged as `AR Detected`, `Sensor Estimated`, or `Manual Entry` with live accuracy indicators (`±m`)—zero fabricated geometry.
* 💾 **Scan Checkpoints**: Save scanning progress per floor and resume anytime.

### 📐 2. Interactive 2D Floor Plan Editor
* 🏢 **Multi-Floor Architecture**: Create, switch, and manage unlimited floors with optional structural wall & shaft copying.
* 🧱 **Full Infrastructure Palette**: Exterior, Interior & Fire-Rated walls, rooms, corridors, doors, windows, access-control points, staircases, elevators, and emergency exits.
* 📏 **Precision CAD Tools**: Metric grid, grid & endpoint snapping, drag-to-move, rotation, undo/redo history, layer visibility toggles, and live **Distance (m)** & **Area (m²)** measurement tools.

### 🧊 3. Interactive 3D Digital Twin Viewer
* 🎮 **Native OpenGL ES 3D Engine**: Smooth, hardware-accelerated multi-floor 3D rendering.
* 👁️ **Multiple Camera Modes**: Switch between **Isometric Orbit**, **Top-Down**, and **First-Person** interior inspection.
* 🪜 **Floor Controls**: Hide/show individual floors, separate levels with the **Explode** slider, and toggle 3D CCTV coverage cones.

### 🛡️ 4. Security, Fire Safety & MEP Infrastructure
* 📹 **CCTV Surveillance**: Place Dome, Bullet, and PTZ cameras with **wall-occluded raycasted Field-of-View (FOV) cones**, range sliders, and IP/status tracking.
* ⛔ **Restricted Areas**: Color-coded clearance zones (Levels 1–5) and Security Control Rooms (SOC).
* 🧯 **Emergency & Fire Safety**: Emergency exits, fire extinguishers, alarms, smoke detectors, hydrants, first-aid/AED stations, assembly points, and evacuation routes.
* ⚡ **Building Systems (MEP)**: Electrical rooms, distribution panels, water supply, plumbing risers, HVAC units, server rooms, network racks, and utility conduits.

### 🗂️ 5. Smart Asset Management & Multi-Format Export
* 🔍 **Building-Wide Search**: Filter assets across all floors by UID, name, category, room location, or status.
* 🛠️ **Maintenance & Inspection Logs**: Track installation dates, operational status, editable notes, and timestamped audit records.
* 📤 **Offline Exports**:
  * 📄 **PDF Floor Plans** (A3 landscape with architectural title block)
  * 🖼️ **High-Res PNG Blueprints**
  * 🧊 **3D Wavefront `.OBJ` Models** (compatible with Blender, AutoCAD, MeshLab)
  * 📊 **Asset Inventory `.CSV`**
  * 🔄 **Project Backup `.stwin.json`** (Import / Export + automatic local backups)

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | ![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white) Kotlin 2.0.21 |
| **UI Framework** | ![Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white) Material 3 (Dark & Light Themes) |
| **AR & Sensors** | ![ARCore](https://img.shields.io/badge/Google%20ARCore-00C4CC?style=flat-square) ARCore 1.46 + CameraX + Android SensorManager |
| **3D Graphics** | ![OpenGL](https://img.shields.io/badge/OpenGL%20ES%202.0-5586A4?style=flat-square&logo=opengl&logoColor=white) Custom Kotlin 3D Mesh Renderer |
| **Offline Database** | ![Room](https://img.shields.io/badge/Room%20SQLite-22C55E?style=flat-square&logo=sqlite&logoColor=white) Room + Kotlinx Serialization |
| **CI/CD** | ![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white) Automated Cloud APK Builds |

---

## 📂 Project Structure

```text
app/src/main/java/com/structuratwin/app/
├── data/
│   ├── model/         # Assets, Floors, Projects, Provenance & Maintenance models
│   ├── db/            # Room Database & DAO
│   └── repository/    # Offline persistence, auto-backups & HQ sample project
├── geometry/          # Snapping, hit-testing, area math & CCTV FOV raycasting
├── scanner/           # ARCore Depth Controller + IMU Fallback Sensor Scanner
├── viewer3d/          # Native OpenGL ES multi-floor 3D renderer
├── export/            # PDF, PNG, 3D .OBJ, CSV & JSON export engine
└── ui/
    ├── theme/         # Dark glassmorphic & Light Material 3 themes
    ├── viewmodel/     # Reactive state & Undo/Redo history
    └── screens/       # Dashboard, Scanner, 2D Editor, 3D Viewer, Inventory, Safety, Projects, Settings
