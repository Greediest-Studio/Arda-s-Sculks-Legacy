# Tile work regression

Run the real Forge dedicated-server fixture from the repository root:

```powershell
.\gradlew.bat -PffdJar=D:/path/to/farmers-future-delight.jar -PtilePerformanceSmoke runServer
```

The fixture owns `build/integration/performance/run`; it never opens player saves.
It writes `build/integration/performance/report.json` and stops the test server.
The local developer has accepted the Minecraft EULA for these tests.

Checks exercise the transformed entry points:

- ItemStack NBT construction, chest loading and item-handler deserialization migrate
  legacy enchantments and potions, preserve unrelated NBT and discard unavailable rewards.
- The first FFD sensor update restores the template duration exactly once.
- A vanilla furnace repairs saved timing and completes the AS recipe at 1800 ticks;
  ordinary recipes and furnace subclasses retain their timing.
- World tick handlers perform no inventory reads across 10,000 unrelated containers.

`reobfTilePerformanceSmokeJar` produces a separate fixture mod for production mappings.
Install it alongside ASL and its prerequisites in a disposable client under `build`,
and set `-Darda.performanceReport=<absolute report path>`. It opens a flat test world,
runs the same assertions, and exits. Remove any earlier report before launching.
The fixture is excluded from release JARs. These checks validate behavior and removal
of world-wide scans; they are not a measurement of the full modpack's TPS improvement.
