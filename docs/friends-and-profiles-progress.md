# Profile and friends work in progress

These changes are on the development branch, not in the published V1.1 bundle. They have not been exercised in a running Minecraft client.

## Local profiles and Minecraft friends

- The active local profile ID, profile data, and local Minecraft friends are written together in `config.json` under the client data directory. Existing `.soulbound` or `.vapeclient` directories are reused when appropriate. A corrupt config is copied aside before replacement.
- Local changes are saved after a short quiet period, independently of cloud autosave, with a best-effort final snapshot on shutdown. Abrupt termination before a snapshot or a disk failure can still lose recent edits. Reload replaces profile data rather than appending duplicates.
- Local friend additions, aliases, targeting changes and removals request a local save. Online-synchronized entries are transient and do not replace or delete a same-name local friend.
- Cross-process profile tests and headless local-friend tests use real persistence/model code with game/UI doubles. They do not prove game-thread or in-game GUI behavior.

## Online friends

The default service is an **experimental per-install loopback service**, not a shared Internet friends network. Two installations cannot discover one another through their separate local stores. Online friends and requests require both users to authenticate with distinct accounts against the **same compatible HTTP and Zeus backend**; no such shared service is supplied or validated here. `VAPE_ONLINE_BASE_URL` and `VAPE_ZEUS_ADDRESS` configure the respective endpoints. The client discovers the embedded Zeus port if its locally bound service had to probe a fallback port.

**Do not expose the experimental service to the public Internet or use sensitive credentials with it.** Its current account/bootstrap design is not secure public authentication, Zeus is unencrypted, and the existing HTTP client accepts unverified TLS certificates. A trusted, isolated test environment is required; a production shared service needs proper authentication, encryption, certificate validation and access controls first.

The request UI waits for service confirmation, keeps uncertain updates visible, and reports disconnection or timeout. Invitation, cancellation, acceptance, removal and persistence have been tested with real loopback sockets and the file-backed service; client callback and timeout behavior has been tested with Netty's embedded channel. Those tests do not validate real Minecraft, a deployed backend, or interoperability with an unrelated service.
