# InevitableClient V1.1

InevitableClient V1.1 is an independent, source-based Windows x64 rebrand of the recovered Vape 4.21.58 client; it is not an official Vape product. The [V1 release](https://github.com/arsnexc/Vape-v421/releases/tag/InevitableClientV1) remains available separately.

## Changes since V1

- **Triggerbot:** tracks modern synthetic clicks through vanilla's click queue and rechecks the target, input, cooldown, world and player at consumption. Disabling the module, changing worlds or releasing a required activation input cancels its pending tracked clicks without deliberately removing other owners' input. On Minecraft 1.20.6 and later, a tracked click fails closed if the required consumption and attack-loop hooks are unavailable; older versions retain the untracked input path.
- **SilentAura on 1.7.10:** the direct-target path handles only the aura's own clicker requests and rejects stale, disabled, out-of-range or otherwise ineligible requests rather than consuming unrelated modules' clicks. The direct attack still runs on the clicker worker, and its repeated checks are not atomic.
- **KnockbackDelay:** held packets are associated with their original player, world, handler and connection; disable schedules a same-session flush, while stale-session batches are discarded. Replays are queued on the connection's event loop and use the final packet from the receive event, including a replacement made by a later listener. Backtrack and the inbound heartbeat queue avoid independently retaining an already-canceled packet.
- **InventoryFill:** samples one delay per click interval rather than rerolling every render frame, including at the maximum slider setting. The existing timing generator still scales the configured CPS range by 1.5; the displayed setting is not a hard CPS limit.

The new regression suites exercise these paths with modeled game bindings, input counters and network/event-loop doubles. The build also includes the previous V1 features and headless checks described in the [V1 notes](https://github.com/arsnexc/Vape-v421/blob/InevitableClientV1/docs/releases/InevitableClientV1.md).

## Files and verification

`InevitableClientV1.1.exe` embeds `InevitableClientNative.dll` and its Java payload. The optional accompanying DLL must match the embedded copy. The published `SHA256SUMS.txt`, parity report and ClamAV report refer to the exact artifacts from the successful release CI run. The release workflow checks version, embedded payload and scan hashes before publication; these checks do not establish gameplay equivalence or safety.

Existing configuration-directory precedence and compatibility identifiers remain as described in the V1 notes. Back up settings, profiles and scripts before testing.

## Important limits

- The changes have **not** been tested in live Minecraft or against Minemen, Donut, PvP Club, or their anti-cheat systems. Compatibility work for every module is unfinished; no server bypass or all-module compatibility is claimed. Actual Netty ordering, packet-module coexistence, world transitions and the SilentAura worker-thread interaction remain to be validated in game.
- Known mapping and display problems, especially on Minecraft 1.20.1, remain; 26.3 and snapshots are unsupported. See the [compatibility notes](https://github.com/arsnexc/Vape-v421/blob/InevitableClientV1.1/README_EN.md#minecraft-compatibility).
- The Windows build is unsigned. A prior build was reported to VirusTotal, but its detection labels were not provided. A clean single-engine ClamAV scan does not explain that report or prove a release safe. Keep flagged files quarantined and do not add antivirus exclusions until independently investigated.
- Scripts can execute arbitrary Java code and are not sandboxed. Use the software only with a valid license and authorization, and follow applicable rules and laws. The experimental service limitations in the V1 notes still apply.
