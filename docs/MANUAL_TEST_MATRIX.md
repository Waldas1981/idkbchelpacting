# Manual In-Game Test Matrix (`26.3`)

Run these checks with **JDK 25** and internet access to Mojang/Fabric Maven.

## 1. Automated Build & Unit Tests

- [ ] `./gradlew test` — confirms `CombatMathTest`, `CombatBrainTest`, `ServerPolicyTest`, and `SparBotConfigTest` compile and pass on JUnit 5.
- [ ] `./gradlew build` — produces `build/libs/sparbot-0.1.0+26.3.jar` and `-sources.jar` with zero compilation errors.

## 2. Offline Single-Player (`./gradlew runClient`)

- [ ] Launch a new Survival world with commands enabled (Normal difficulty) and confirm `run/config/sparbot.json` is generated with all fail-closed flags `false`.
- [ ] Run `/sparbot status` — verify policy shows `ALLOWED` (offline single-player) and `0/2` active bots.
- [ ] Run `/sparbot spawn` — verify `[BOT] Trainer-1 (intermediate)` spawns ~4 blocks ahead, shows the orange/slate/cyan training-dummy texture, displays its always-visible nameplate, glows, and wears iron armor + diamond sword + shield.
- [ ] Attempt to rename the bot with a Name Tag or `/data` — confirm the `[BOT]` prefix remains enforced.
- [ ] Spawn up to `maxActiveBots` (2), then try a 3rd — verify it is rejected cleanly.
- [ ] Switch to `/gamemode creative` and `/gamemode spectator` — confirm the bot goes `IDLE` and stops swinging.
- [ ] Run `/gamerule pvp false` — confirm the bot pauses in `IDLE` and sends a yellow chat notice (throttled, not spammed).
- [ ] Run `/difficulty peaceful` — confirm the bot warns on spawn and deals no damage; set back to `/difficulty normal`.
- [ ] Test `/sparbot mode idle`, `strafe_only`, `defensive`, `duel`.
- [ ] Test `/sparbot difficulty beginner`, `intermediate`, `advanced` — confirm reaction delay, aim smoothness, W/S-tap sprint resets, crit jumps/particles, shield blocking, and axe shield-breaks feel tiered and fair.
- [ ] **Speed benchmark:** Sprint side-by-side with an `advanced` bot on flat ground; confirm the bot (`CONSERVATIVE_MOB_BASE_SPEED = 0.27`) never outruns a vanilla sprinting player (`~5.612 b/s`). Record measured speed if tuning is desired.
- [ ] **Reach check:** Verify the bot never lands hits beyond `3.0` blocks (eye-to-hitbox) or through solid walls.
- [ ] **Shield & axe check:** Hold a shield against `intermediate`/`advanced` — confirm bot swaps to diamond axe after reaction delay, disables shield for 5s, and swaps back to sword. Strike a blocking bot with a player axe — confirm shield break sound plays and bot cannot immediately re-raise its shield.
- [ ] **Arena leash check:** Lead the bot past `arenaRadius` (24 blocks) — confirm it transitions to `RETURN_TO_ANCHOR` and stops chasing; teleport far away and confirm recovery without leaving the world dirty.
- [ ] **Temporary blocks (opt-in):** Set `allowBlockPlacement: true` in `sparbot.json`, run `/sparbot reload`, equip `diamond_full` on `advanced`, and verify placed cobwebs/planks stay inside `arenaRadius`, do not replace fluids or suffocate the player, respect `/gamerule mob_griefing false`, and are automatically removed on expiry or `/sparbot stop`.
- [ ] **No loot/persistence:** Kill the bot and confirm zero XP and zero item drops. Spawn another bot, save & reload the world, and confirm it was not persisted (`noSave()`).
- [ ] **Manual `/summon` guard:** Verify `sparbot:sparring_bot` is rejected by `/summon` (`noSummon()`).
- [ ] **LAN safety check:** With an active bot, click *Open to LAN* — verify the bot is automatically despawned within 1 second (20 ticks) while `allowLanIntegratedServer=false`.
- [ ] **Stop & despawn:** Verify `/sparbot despawn`, `/sparbot despawn all`, and `/sparbot stop` remove bots and clean tracked blocks.

## 3. Private Dedicated Server (`./gradlew runServer`)

- [ ] Confirm a non-operator player cannot see or run `/sparbot`.
- [ ] With default `sparbot.json`, confirm `/sparbot spawn` as OP level 2 is **denied** (`allowDedicatedServer=false`).
- [ ] Set `allowDedicatedServer=true` (leaving `acknowledgePrivateAuthorizedOnly=false`), `/sparbot reload` — confirm still **denied**.
- [ ] Set `acknowledgePrivateAuthorizedOnly=true`, `server-ip=`, `white-list=false`, `max-players=8` — confirm **denied** (non-loopback without whitelist).
- [ ] Enable `white-list=true` (or bind `server-ip=127.0.0.1`) with `max-players <= 10` — confirm **allowed** and verify knockback feels responsive (`ClientboundSetEntityMotionPacket`).
- [ ] While a bot is active, run `/whitelist off` — confirm the bot is automatically despawned within 1 second.
- [ ] Disconnect the owning player while a bot is active — confirm their bot and temporary blocks are cleaned up immediately.
- [ ] Stop the server (`stop`) with a bot and temporary blocks active — confirm clean shutdown with no lingering tracked blocks on restart.
