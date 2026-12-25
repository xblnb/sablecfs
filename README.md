# SableCFS

An early NeoForge 1.21.1 addon scaffold for building OpenCFS-calibrated finite-element
electromagnetic models for Sable sub-levels.

The physics package has not been moved here yet. At this stage the project only proves the
toolchain, loads alongside Sable 2.0.7, and receives Sable's pre-physics tick event.

## Requirements

- Java 21
- Minecraft 1.21.1
- NeoForge 21.1.251
- Sable 2.0.7

## Build

```powershell
.\gradlew.bat build
```

On Linux or macOS:

```bash
./gradlew build
```

Useful development runs:

```powershell
.\gradlew.bat runClient
.\gradlew.bat runServer
.\gradlew.bat runData
```

If `maven.neoforged.net` is unavailable on your network, point the build at a
mirror or a local artifact cache with:

```powershell
.\gradlew.bat build -Pneoforged_repository=https://your-mirror.example/releases
```

## Layout

- `src/main/java/dev/electromagnetic/sablecfs/SableCfs.java`: common mod entry point
- `src/main/java/dev/electromagnetic/sablecfs/SableCfsClient.java`: client-only entry point
- `src/main/java/dev/electromagnetic/sablecfs/bridge/SablePhysicsHook.java`: Sable pre-physics tick hook
- `src/main/java/dev/electromagnetic/sablecfs/mixin`: example mixin wiring
- `src/main/resources`: mod metadata, mixin configuration and language files
- `.github/workflows/build.yml`: clean Java 21 build on every push and pull request

## Credits

The Gradle and entry-point scaffold was adapted from
[YassiGame's Sable NeoForge template](https://github.com/YassiGame/Sable-NEO-1.21.1-Template-ModDevGradle),
which in turn derives from the [NeoForged MDK](https://github.com/NeoForged/MDK).
Template files remain under the terms in `TEMPLATE_LICENSE.txt`.

Sable is developed by RyanHCode and contributors:
[github.com/ryanhcode/sable](https://github.com/ryanhcode/sable).
