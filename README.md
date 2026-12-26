# SableCFS

A NeoForge 1.21.1 addon scaffold for building OpenCFS-calibrated finite-element
electromagnetic models for Sable sub-levels.

The runtime FEM core is `dev.electromagnetic.sablecfs.fem` as dependency-free
Java classes. As referring to OpenCFS's repository, this covers the axisymmetric and voxel magnetic solvers, a scalar electric-potential solver, their problem/solution types,
the async solve service, Maxwell stress integration and the small interfaces needed to supply
source fields, plus a uniform-field source used by the solver tests. Sable's static collision
boxes can now be recentred into an `AabbSolid` and converted by `SableFemBridge` into a
solver-ready voxel problem. `SableFemRuntime` solves on one background thread and applies the
measured local force/torque, multiplied by the physics time step, on Sable's pre-physics tick.

## Requirements

- Java 21
- Minecraft 1.21.1
- NeoForge 21.1.251
- Sable 2.0.7
- Sable Companion 1.6.0 (compile/API plus jar-in-jar via ModDevGradle)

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

## Credits

The Gradle and entry-point scaffold was adapted from
[YassiGame's Sable NeoForge template](https://github.com/YassiGame/Sable-NEO-1.21.1-Template-ModDevGradle),
which in turn derives from the [NeoForged MDK](https://github.com/NeoForged/MDK).
Template files remain under the terms in `TEMPLATE_LICENSE.txt`.

Sable is developed by RyanHCode and contributors:
[github.com/ryanhcode/sable](https://github.com/ryanhcode/sable).

## Electron gun

`/give @p sablecfs:electron_gun` gives the first diagnostic electron gun. Right-click a block
inside a Sable sub-level to store a local anchor and fire a 1.0 kV electron beam in the fixed
0.20 mT +Y uniform field; the selection stays anchored to the moving sub-level and is drawn as
a faint continuous line from the current muzzle to the sub-level's interpolated render pose.
The curved cyan Lorentz trajectory is sampled on the server, sent once as a polyline packet and
faded on clients for 24 ticks; other players in the level see it too. Right-click in the air
clears the selection. The trajectory is non-relativistic and this first item does not deposit
charge yet. The field is still fixed: no excitation-coil block or sampled `VoxelFemSolution` is
wired to the gun.

## License

SableCFS is licensed under the [MIT License](LICENSE). Template, OpenCFS and
Sable Companion notices are in [NOTICE](NOTICE) and
[TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt).
