# BizarreSMP Ability Cooldowns (source overlay)

This is a source overlay for the supplied BizarreSMP plugin JAR. The original plugin JAR is retained in `libs/`; this project replaces the ability activation listener, Flow Trim upkeep task, Flow Trim dismount event annotation, and `config.yml`. Other original trim implementations remain in the embedded JAR.

## Build

1. Upload the contents of this folder to a GitHub repository (keep the `libs` folder and hidden `.github` folder).
2. Open **Actions** → **Build BizarreSMP Configurable** → **Run workflow**.
3. Download the `BizarreSMP-Configurable` artifact.
4. Back up the server and replace the old plugin JAR with the newly built JAR. Do not keep both JARs in `plugins`.

Build target: Paper 1.21.11 / Java 21.

## Separate cooldown settings

On first startup, the plugin creates `plugins/BizarreSMP/ability-cooldowns.yml` with:

```yaml
bolt:
  charges: 3
  refill-seconds: 30
snout:
  cooldown-after-both-axes-seconds: 10
flow:
  dismount-grace-seconds: 4
  cooldown-after-dismount-seconds: 20
```

- **Bolt Trim:** 3 uses; after the third use, all 3 charges refill together after 30 seconds.
- **Snout Trim:** after both axes have been thrown, the ability is locked for 10 seconds.
- **Flow Trim:** Shift + F mounts the bubble. Shift-only dismount is allowed after the 4-second grace period. A 20-second cooldown begins after dismounting.

The separate file is read when the plugin starts. Restart the server after editing it.

## Existing activation settings

`config.yml` continues to control activation for other trims:
- `SHIFT_RIGHT_CLICK`: sneak + right click
- `SHIFT_SWAP`: sneak + F
- `RIGHT_CLICK`: right click
- `SWAP`: F

Flow Trim keeps its dedicated Shift + F mount input.

## Notes

This is an overlay, not a complete decompilation of the original plugin. It has not been compiled or tested on a live Paper server in this environment. Build it through the included GitHub Actions workflow and test it on a backup server before production use.


## WorldGuard protected regions

WorldGuard is an optional soft dependency. With WorldGuard installed, BizarreSMP blocks ability activation wherever WorldGuard resolves the `BUILD` flag to `DENY` for the player. Region owners, members, and other users allowed by the region protection rules are evaluated by WorldGuard.

The feature is controlled in `plugins/BizarreSMP/config.yml`:

```yaml
protected-regions:
  enabled: true
  bypass-permission: bizarresmp.admin
  message: "&cAbilities are disabled in protected regions."
```

- Set `enabled: false` to turn this integration off.
- Players with `bizarresmp.admin` bypass the restriction by default.
- Change `bypass-permission` to another permission node, or set it to an empty string to remove the bypass.
- The check uses WorldGuard's `BUILD` flag, so protected regions should have their normal build protection configured.
- WorldGuard 7.0.17 is a compile-only dependency for the Paper 1.21.11 target; install WorldGuard separately on the server.
