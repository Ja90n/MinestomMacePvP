# Vanilla oracle

`VanillaParityTest` compares this library to the real game. Its expected values are not calculated by hand, they are
recorded by `VanillaOracle`, which starts Mojang's own server (the headless GameTest server that is part of the
server jar), sets up every scenario using vanilla's classes and writes down what happened.

```bash
./run.sh          # records src/test/resources/vanilla/*.csv for 26.2
./run.sh 26.3     # or for another version, vanilla's class names may have changed
```

- Columns starting with `in.` describe the scenario, columns starting with `out.` are the results on vanilla.
- Velocities are in blocks per tick. An empty result means that it can not be observed in vanilla
  (the server restores the velocity of players after sending it to the client).
- Scenarios are generated using fixed seeds, so recording again gives the same files.
- To add a scenario, add it to `VanillaOracle`, run the script and replay it in `VanillaParityTest`.

The server jar is downloaded from Mojang to `build/` (ignored by git) and is subject to the
[Minecraft EULA](https://www.minecraft.net/eula). No Minecraft code is part of this repository.
