# Research Notes & Changelog

## Verified Target & Toolchain (`2026-12-16` UTC)

- **Minecraft: Java Edition `26.3`** ("Wilderness Bound", released `2026-09-15`, protocol `777`, data version `5023`, resource pack `97.1`, data pack `121.0`, requires Java SE 25). Confirmed `stable: true` via Fabric Meta (`https://meta.fabricmc.net/v2/versions/game`).
- **Latest stable note:** Minecraft `26.4` ("Deep Freeze") released `2026-12-08` with breaking command (`PermissionProviderCheck`, MC `StringArgument`/`IntegerArgument`), renderer, and sound changes. `fabric.mod.json` uses `"minecraft": "~26.3"` so the mod stays on the requested `26.3` version.
- **Fabric stack (unobfuscated Mojang names, `intermediary: 0.0.0`, no mappings block):**
  - Gradle Wrapper: `9.8.2` (`gradle-9.8.2-bin.zip`, `org.gradle.configuration-cache=true`), wrapper scripts and `gradle-wrapper.jar` copied verbatim from `FabricMC/fabric-example-mod@26.3`.
  - Fabric Loom: `net.fabricmc.fabric-loom` `1.19-SNAPSHOT` (matches `fabric-example-mod@26.3`; release `1.19` published `2026-10-23`, latest 1.19 tag `v1.19.7`).
  - Fabric Loader: `0.20.1` (`stable: true`).
  - Fabric API: `0.169.4+26.3` (released `2026-12-13`, chosen over template's `0.169.0+26.3` because it fixes `#5735` `COMMAND_SOURCE_STACK` `ClassCastException`).
  - Dependencies use standard `implementation` / `testImplementation "net.fabricmc:fabric-loader-junit:..."` with `splitEnvironmentSourceSets()` and `useJUnitPlatform()`.

## Verified `26.3` API & Combat Details

- **26.3 combat bugfixes & quirks:**
  - `MC-311607` / `MC-311705` (fixed in 26.3-RC1): `disable_blocking_for_seconds` vs `blocks_attacks` and axes disabling shields.
  - `MC-311799` (fixed in 26.3-RC3): sprint-attacking a player slows the attacker horizontally by `0.6×`.
  - Fresh 26.3 dedicated servers default to `white-list=true`.
  - Known 26.3 caveat: entity knockback sync bug was fixed only in `26.4-snapshot-6`.
  - `Entity#hurtMarked` is removed in `26.3`; sprint-knockback velocity updates are sent via `ClientboundSetEntityMotionPacket`.
  - `Entity#invulnerableTime` is private; read via `getInvulnerableTime()`.
  - 1-arg `LivingEntity#swing(InteractionHand)` is removed; using `Mob#swingForAttack(InteractionHand)`.
  - 3-arg `LivingEntity#knockback` is removed; using 5-arg `knockback(power, xd, zd, source, damage)`.
  - Commands use `source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)` (singular `GAMEMASTER`, OP level 2).
  - `Difficulty#getSerializedName()` is used instead of removed `getKey()`.
  - `SoundEvents.SHIELD_BREAK` is a `Holder.Reference<SoundEvent>` (unwrapped via `.value()`), while `PLAYER_ATTACK_CRIT`, `PLAYER_ATTACK_KNOCKBACK`, and `PLAYER_ATTACK_STRONG` are `SoundEvent`.
  - Client registration uses `EntityRenderers.register(...)` (not `EntityRendererRegistry`) and `HumanoidMobRenderer` + `HumanoidRenderState` (not `AvatarRenderState`, avoiding player-skin fallback).
- **Vanilla Java Edition melee rules enforced in `CombatMath` / `CombatBrain`:**
  - Survival `entity_interaction_range`: `3.0` blocks; hitbox `0.6 × 1.8`, eye height `1.62`.
  - Cooldown `T = 20 / attackSpeed` ticks (sword `1.6` → `12.5` ticks; diamond axe `1.0` → `20` ticks).
  - Charge `p = clamp((t + 0.5) / T, 0, 1)`; damage scale `0.2 + 0.8 * p^2`; special attacks require `p >= 0.848`.
  - Critical hit: `1.5×` while falling (`!onGround`, `vy < 0`, `fallDistance > 0`), not sprinting, not in water, not on climbable, not riding. Sprint-knockback takes priority over crits.
  - Shield: 5-tick startup delay, frontal 180° horizontal arc, axe disables for 5 seconds (`100` ticks).
  - `DamageSources#mobAttack` scales on players by world `Difficulty` (Peaceful `0`, Easy `min(d/2+1, d)`, Normal `1×`, Hard `1.5×`).

## Ambiguous / Excluded Mechanics

- **`dtapping` (unimplemented pending clarification):**
  1. Crystal PvP double-tap (melee KB + obsidian + 2+ End Crystals across consecutive damage windows to pop two totems or pop-and-kill).
  2. A/D-tapping (rhythmic strafe tapping for spacing/KB control without resetting sprint).
  3. Mace PvP double-tap (chaining breach/axe swap into density mace).
  4. Literal double-tap key (e.g., double-tap `W` to sprint) or generic two-hit combo.
- **1-tick attribute swapping:** Excluded because it is a Java Edition bug (removed in 26.2-pre2, temporarily reverted in 26.2-pre3).

## Changelog

### `0.1.0+26.3` (`2026-12-16`)
- Initial implementation of `sparbot` for Minecraft Java Edition `26.3` (Fabric, Java 25).
- Added pure-Java core (`CombatMath`, `CombatBrain`, `DifficultyProfile`, `PracticeMode`, `LoadoutPreset`, `ServerPolicy`, `SparBotConfig`) with JUnit 5 unit tests.
- Added server-authoritative `SparringBotEntity`, `ModEntityTypes`, `SparBotManager`, `ConfigManager`, and `/sparbot` commands.
- Added minimal client renderer (`SparBotClient`, `SparringBotRenderer`) with 64×64 RGBA robot texture and mod icon.
- Added Gradle 9.8.2 wrapper, GitHub Actions CI workflow (`.github/workflows/build.yml`), MIT `LICENSE`, and documentation.
