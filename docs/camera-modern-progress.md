# Modern camera work

The 1.21.11-and-later Freecam and Freelook handlers restore the local player's temporary camera rotation after camera setup, even when the world-render phase is skipped. A Freecam session belongs to the world and player it captured: on a world change or respawn it stops affecting the replacement player, and its reserved fake-player ID is released without removing an entity from a different world. Freelook retains its game-thread cleanup and offscreen-pass guards.

For **1.21.11**, the Freecam terrain hook changes the culling argument passed to the section-occlusion graph only while a captured Freecam session is active. A change in culling mode invalidates the graph, including transitions through an offscreen pass; the vanilla asynchronous graph rebuild may take more than one frame. This does not change Minecraft's global culling option.

For **26.2**, a separate hook adjusts the extracted camera state's `smartCull` field. The game already invalidates its graph when that snapshot changes. When moving the fake body, the view-bobbing hook changes only the current frame's extracted option, not the user's real setting. These terrain and options hooks are not implemented for 26.1. Unsupported or absent mappings may leave the corresponding feature unavailable; the injection pipeline logs mapping failures.

## Checks and limitations

- Headless controller tests cover camera updates, skipped world rendering, offscreen passes, disabling, and replacement-world/player cleanup. A separate synthetic renderer executes the real event-bus and renderer transforms in sequence.
- `run_freecam_terrain_tests.py` executes rewritten fixture bytecode, including culling transitions and an in-flight asynchronous graph rebuild. It can optionally take `--reference-26 <local-class-jar>` to check the 26.2 `Camera` and `GameRenderer` class layouts and serialize the rewritten bytes offline. This reference check does not execute Minecraft. CI runs the synthetic tests with its Gradle-resolved Javassist dependency.
- No real Minecraft session or GPU rendering has been tested. In particular, modded renderer replacements, class-loader/injection ordering, terrain traversal, view bobbing, and multiplayer interaction still require live validation. These checks do not establish compatibility with any server or anti-cheat.
