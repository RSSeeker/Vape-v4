# InevitableClient V1.2

Source-based Windows x64 build; not an official Vape product.

## Changes

- Restored the original pre-lunar launcher. Auto-inject defaults off for new installations; saved preferences are retained.
- Simple and Adaptive AimAssist remove continuous-mode retarget holds. Adaptive updates on the render thread; Kiss is removed from the mode selector.
- Accepted synthetic combat clicks clear the missed-swing input lockout, including tracked axe/mace clicks. Weapon recharge and server combat rules are not reset.
- AutoMace publishes its mace follow-up phase before dispatching the Stun Slam request. Local attack completion is not proof of shield disable or an accepted hit.
- AutoMace and Triggerbot provide an optional **Ignore recharge** switch, off by default. Early attacks may deal reduced damage. Other configured delay/CPS settings remain effective.
- Includes camera lifecycle/terrain-culling work, bounded unverified packet hints, loaded-data base-finding diagnostics, and copper-chest recognition. These cannot reveal terrain withheld by a server.

## Ban risk and limitations

**Combat automation and other modified-client features can result in bans. This release is not ban-safe, undetectable, or an anti-cheat bypass. Use only in single-player or where the server explicitly permits these features.** Disabling Ignore recharge does not make other modules safe to use on a server that prohibits them.

Changes have headless/synthetic regression coverage, not live Minecraft/server verification. Stun Slam reliability and live version compatibility remain unverified. Back up settings, profiles and scripts before testing. Scripts execute arbitrary Java and are not sandboxed.

## Artifacts

The release workflow requires successful CI for this exact commit, verifies versions and scanned hashes, and publishes the existing `InevitableClientV1.2.exe`, matching native DLL, checksum/parity reports, and scan reports without replacing previous releases.

The Windows binaries are unsigned. A prior VirusTotal alert remains unexplained. A clean single-engine ClamAV result is not proof of safety; do not add antivirus exclusions to bypass warnings.
