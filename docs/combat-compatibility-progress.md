# Compatibility progress

The requested scope is every module, with Minemen, Donut and PvP Club prioritized. That scope is **not complete**: no live Minecraft or server anti-cheat validation has been performed, and neither these names nor configured anti-cheat profile labels establish bypass effectiveness.

## V1.1 changes

| Area | Change | Headless coverage | Remaining validation |
| --- | --- | --- | --- |
| Triggerbot | Modern tracked clicks are revalidated at press and consumption; disable, world changes and required-input release invalidate the owner's pending click. Missing modern hooks fail closed. | Real controller, Triggerbot and click event with a modeled key counter and bindings; existing controller/combat suites. | Real game hook installation, threading, other modules and legacy untracked input. |
| SilentAura | The 1.7.10 direct-target path only consumes the aura clicker's own request and checks target, world, player, input and range before attacking. | Built handler with client-wrapper doubles. | The direct controller call is still on the clicker worker; checks are not atomic. Test in real 1.7.10 and alongside other modules. |
| KnockbackDelay | Session-bound packet holds, deferred connection-event-loop replay, context checks and cleanup; retain receive-event packet replacements from later listeners. | Real module with deterministic network/event-loop doubles, including invalidated target scans, disable, stale sessions and replaced packets. | Live Netty dispatch order, real connection changes and interactions with Velocity or other packet handlers. |
| Backtrack and inbound heartbeat queue | Do not newly retain a packet already canceled by an earlier listener; Backtrack still drains its own due packets first. | Built handlers with event and packet doubles. | Live listener ordering, concurrent queues and interaction with every packet module. |
| InventoryFill | Keep one sampled interval until a click instead of rerolling on every render frame, even at maximum CPS. | Real module with scripted timer, GUI and input doubles. | Live inventory behavior and actual click rates; existing 1.5× timing-generator scaling means displayed CPS is not a strict cap. |

Headless test counts are assertions against doubles, not measurements of server acceptance. The exact published artifacts must pass the Windows build, parity checks and scan on the release commit; a scan from one antivirus engine is not proof of safety. Additional module-by-module assessment and authorized live testing are still needed.
