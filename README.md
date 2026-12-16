# idkbchelpacting

**SparBot (Private PvP Practice)** — a server-authoritative, clearly labeled Fabric PvP sparring-bot mod targeting **Minecraft: Java Edition `26.3`** (Java 25).

> **Authorized practice only.** SparBot is intended strictly for single-player worlds and private servers you own or have explicit permission to test on. It is **not** a client-side automation/cheat mod and refuses to run on public or unwhitelisted dedicated servers.

## Key Features & Safety Guardrails

- **Server-authoritative entity (`sparbot:sparring_bot`):** Extends `PathfinderMob` with a vanilla player hitbox (`0.6 × 1.8`, eye height `1.62`). The client entrypoint only registers the renderer and model layer — zero input, aiming, or packet automation exists on the client.
- **Always clearly labeled (no disguise mode):** Permanent `[BOT] <name> (<difficulty>)` nameplate (external renames are ignored), fixed high-visibility orange/slate/cyan training-dummy texture, and optional glowing outline (`botGlowingOutline`, default `true`).
- **Fail-closed authorization policy (`ServerPolicy`):**
  - Offline single-player worlds: allowed by default.
  - LAN-published integrated worlds: **blocked** unless `allowLanIntegratedServer=true`.
  - Dedicated servers: **blocked** unless `allowDedicatedServer=true`, `acknowledgePrivateAuthorizedOnly=true`, `max-players <= maxAllowedDedicatedSlots` (default `10`, hard cap `20`), **and** either `server-ip` is loopback (`localhost`, `127.x.x.x`, `::1`) or `white-list=true` (default on fresh 26.3 servers).
  - Re-checked every second (20 ticks) and on `/sparbot reload`; revoking policy immediately despawns all bots.
- **No persistence, drops, or world griefing:** Registered with `noSummon()`, `noSave()`, and `noLootTable()`. Bots never drop gear or XP, cannot pick up loot, target only the assigned Survival/Adventure sparring partner, and respect the `pvp` game rule. Optional temporary obstacles (`cobweb`/`oak_planks`) default to **off** (`allowBlockPlacement=false`), also require `mob_griefing=true`, stay inside `arenaRadius`, and auto-clean on expiration, death, despawn, disconnect, or server shutdown.
- **Vanilla Java Edition 26.3 combat discipline:**
  - Reach hard-capped at `3.0` blocks (eye-to-AABB); movement stays within vanilla player sprint limits.
  - Explicit attack cooldown (`clamp((t + 0.5) / (20 / speed), 0, 1)`), quadratic damage scaling (`0.2 + 0.8 * p^2`), and cooldown reset on weapon swap.
  - `84.8%` threshold for sprint-knockback (with W-tap / S-tap sprint reset and `0.6×` attacker slowdown) and critical hits (`1.5×` while falling and not sprinting).
  - Frontal 180° shield blocking with vanilla 5-tick startup delay and 5-second axe shield-disable timer.
  - Reaction delays and smooth turn-rate clamping across `beginner`, `intermediate`, and `advanced`.
  - Uses `ClientboundSetEntityMotionPacket` for knockback sync (since `Entity#hurtMarked` was removed in 26.3).
- **Intentionally excluded:**
  - **"dtapping"** — left unimplemented because the term has conflicting meanings across PvP communities (Crystal PvP double-tap, A/D strafe tapping, Mace double-tap, or literal double-tap W). See `docs/RESEARCH_AND_CHANGELOG.md`.
  - **1-tick attribute swapping** — excluded as a bug/exploit (temporarily reverted in 26.2-pre3).

## Toolchain & Requirements

Verified on `2026-12-16`:

| Component | Version |
| --- | --- |
| Minecraft: Java Edition | `26.3` (`~26.3` in `fabric.mod.json`) |
| Java JDK | **25** (e.g., Eclipse Temurin 25) |
| Gradle Wrapper | `9.8.2` |
| Fabric Loom | `1.19-SNAPSHOT` (`net.fabricmc.fabric-loom`) |
| Fabric Loader | `0.20.1` |
| Fabric API | `0.169.4+26.3` |

*Note: Minecraft `26.4` was released on `2026-12-08` with breaking command/renderer/sound API changes; this repository intentionally stays pinned to `26.3`.*

## Installation & Running

1. Install **JDK 25**.
2. Build and run unit tests:
   ```bash
   ./gradlew build
   ```
   (On Windows: `gradlew.bat build`.)
3. Copy `build/libs/sparbot-0.1.0+26.3.jar` (not `-sources.jar`) plus **Fabric API `0.169.4+26.3`** into your `mods/` folder.
   - Install on the **server and joining clients** (clients need the mod to render `sparbot:sparring_bot` and its custom texture).
4. Or launch a dev client/server directly:
   ```bash
   ./gradlew runClient
   ./gradlew runServer
   ```

## Commands (Operator Level 2 / Gamemaster)

All commands require `Permissions.COMMANDS_GAMEMASTER`:

- `/sparbot spawn [difficulty] [mode] [loadout]` — spawn a bot 4 blocks in front of you targeting only you.
  - `difficulty`: `beginner` | `intermediate` | `advanced`
  - `mode`: `idle` | `strafe_only` | `defensive` | `duel`
  - `loadout`: `training` | `sword` | `axe_shield` | `diamond_full`
- `/sparbot despawn` — remove your bots (and clear their tracked temporary blocks).
- `/sparbot despawn all` / `/sparbot stop` — immediately remove **all** bots across all dimensions.
- `/sparbot mode <mode>` — update active bot practice mode.
- `/sparbot difficulty <difficulty>` — update active bot difficulty tier.
- `/sparbot loadout <loadout>` — equip a different practice kit.
- `/sparbot status` — show authorization policy status and active bot telemetry.
- `/sparbot reload` — reload and re-validate `config/sparbot.json`.

*Tip:* Use `/difficulty normal` for 1:1 weapon damage values. Because `SparringBotEntity` sends `DamageSources#mobAttack`, vanilla scales damage down on Easy, up `1.5×` on Hard, and zeroes it on Peaceful.

## Configuration (`config/sparbot.json`)

Generated automatically on first launch with fail-closed defaults:

```json
{
  "allowLanIntegratedServer": false,
  "allowDedicatedServer": false,
  "acknowledgePrivateAuthorizedOnly": false,
  "maxAllowedDedicatedSlots": 10,
  "maxActiveBots": 2,
  "arenaRadius": 24.0,
  "maxSessionTicks": 12000,
  "repathIntervalTicks": 5,
  "botGlowingOutline": true,
  "allowBlockPlacement": false,
  "temporaryBlockLifetimeTicks": 160,
  "maxTemporaryBlocksPerBot": 8,
  "scaleMobAttackByDifficultyNote": true,
  "shieldDisableTicks": 100,
  "defaultDifficulty": "intermediate",
  "defaultMode": "duel",
  "defaultLoadout": "axe_shield"
}
```

## Documentation

- `docs/RESEARCH_AND_CHANGELOG.md` — dated verification notes, 26.3 API/combat findings, and design decisions.
- `docs/MANUAL_TEST_MATRIX.md` — in-game verification checklist covering `runClient` and `runServer`.

## License

MIT — see `LICENSE`.
