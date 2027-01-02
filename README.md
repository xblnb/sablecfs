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

The solver set also includes charge-constrained floating-conductor electrostatics, a 3D steady
conduction solver with floating current electrodes, and an axisymmetric time-harmonic
A-formulation for eddy currents, induced electric fields and complex impedance. See
[docs/fem-quasistatic-extensions.md](docs/fem-quasistatic-extensions.md) for formulas, APIs and
measured limits.

Solved magnetic fields can be published through `SableFieldRegistry`; the electron gun samples
registered fields with RK4 and falls back to its uniform 0.20 mT field only when a dimension has
no registered field. See [docs/fem-bridge.md](docs/fem-bridge.md).

Press `V` in game to cycle a local B/E field-line overlay. The server samples the registered
solvers and the client only draws bounded, direction-arrowed lines. See
[docs/field-vision.md](docs/field-vision.md).

In creative mode, take the **Field Coil** from Tools & Utilities: right-click a block or air to
publish a solved 100 Hz coil/core field, and shift-right-click to clear it. No commands needed.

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

## License

SableCFS is licensed under the [MIT License](LICENSE). Template, OpenCFS and
Sable Companion notices are in [NOTICE](NOTICE) and
[TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt).
