# StructuraTwin — Android Building Infrastructure Mapping & Digital Twin System

A complete, offline-first native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **Google ARCore + Depth API**, **CameraX**, and a native **OpenGL ES 3D Building Engine**.

## Core Capabilities

1. **Automatic Building Scanning (`ArScanController` & `FallbackSensorScanner`)**:
   - Probes Google ARCore, Depth API, Gyroscope, Accelerometer, and Rotation Vector hardware at runtime.
   - Uses ARCore plane finding (`HORIZONTAL_AND_VERTICAL`) + Depth API when supported to measure walls, floors, ceilings, and room boundaries.
   - Gracefully falls back to **CameraX + IMU Heading/Step Dead-Reckoning** on non-ARCore devices.
   - Never fabricates geometry; every element is explicitly tagged as `AR Detected`, `Sensor Estimated`, or `Manual Entry`, with accuracy indicators and resumable scan checkpoints.
2. **Interactive 2D Floor Plan Editor**:
   - Multi-floor architecture, walls (exterior/interior/fire-rated), rooms, corridors, doors, windows, access control points, emergency exits, staircases, elevators, CCTV cameras with **wall-occluded raycasted FOV coverage zones**, fire safety equipment, evacuation routes, and MEP infrastructure.
   - Metric grid, snapping, drag-to-move, rotation, range sliders, live distance (`m`) and area (`m²`) measurement tools, visibility layers, and undo/redo history.
3. **Interactive 3D Digital Twin Viewer (OpenGL ES)**:
   - Multi-floor extruded 3D visualization with Orbit Isometric, Top-Down, and First-Person views, individual floor hide/show toggles, exploded floor spacing slider, and 3D CCTV coverage cones.
4. **Security, Fire Safety & Smart Asset Management**:
   - Every asset includes UID, category, floor/room location, description, installation date, status, editable notes, and timestamped maintenance/inspection logs.
5. **Offline Persistence & Multi-Format Export**:
   - Room SQLite database + automatic local JSON backups.
   - Export & share **PDF Floor Plans**, **PNG Blueprints**, **3D Wavefront `.OBJ` Models**, **Project `.JSON`**, and **Asset Inventory `.CSV`**.

## How to Build the Installable APK on GitHub (No PC Required)

1. Create a new repository on GitHub (e.g., `StructuraTwin-Android`).
2. Extract `StructuraTwin-Android-GitHub.zip` and upload all files (including `.github/workflows/build-apk.yml`) to the `main` branch.
3. Open the **Actions** tab in your GitHub repository.
4. The **Build StructuraTwin Android APK** workflow will run automatically (or click **Run workflow**).
5. Once the workflow finishes (~2–4 minutes), scroll to **Artifacts** and download **`StructuraTwin-Debug-APK`** (unzip and install `app-debug.apk` directly on your Android phone).
