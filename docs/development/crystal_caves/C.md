# C — Suspicious Stone

Workstream C started from the master conversation and commit `2fe62b2`. No context compaction occurred. No build, automated test, or game launch was performed. No structure or worldgen file was edited.

## Builder workflow

Use the creative tab for the default stone or give yourself stacks using the vanilla 1.21.1 block state component. Each preset has a tooltip. The inventory icon stays deepslate. The placed model follows the selected appearance.

```mcfunction
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"deepslate",event:"1",group:"1",result:"air"}] 64
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"cobbled_deepslate",event:"1",group:"2",result:"gravel"}] 64
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"smooth_basalt",event:"1",group:"3",result:"burst"}] 64
/give @s pp_legendarydungeons:suspicious_stone[minecraft:block_state={appearance:"tuff",event:"1",group:"4",result:"keep"}] 64
```

Other appearances include `stone`, `cobblestone`, `andesite` and `gravel`. Both event and group use integers 1 through 8, quoted in the item component. The event channel distinguishes neighboring obstacles. Groups divide a single obstacle into sections. The result is specified on each stone, so give a section the same result across its textures for a uniform transformation.

The item stores the preset in `minecraft:block_state`. Minecraft persists the four properties directly in chunk and structure palettes, avoiding individual block entities, custom networking and tick processing. The block uses obsidian properties and diamond tool requirements with no drops.

## Contract for D and E

- Detect `state.getBlock() instanceof SuspiciousStoneBlock` in `porker.pp_legendarydungeons.blocks`. Restrict changes to the controller's own bounded positions and matching `state.getValue(SuspiciousStoneBlock.EVENT)`. Never match global event or group numbers alone.
- D should register `SuspiciousStoneBlock.onUse((player, pos, state) -> { ... })` once during common startup. The callback receives a server player, immutable position and clicked state on main-hand-empty interaction. Server logic should validate controller membership and eligibility. Without a registered callback interaction passes through.
- E reads `GROUP` and `RESULT` via `state.getValue`. Intended `SuspiciousStoneBlock.Result` values are `AIR` for clearance, `GRAVEL` for loose rubble, `BURST` for air with extra effects and `KEEP` for ordinary lining via `state.getValue(SuspiciousStoneBlock.APPEARANCE).block().defaultBlockState()`. Group handling and transformations are downstream responsibilities.

## Manual checks on both loaders

Place each stack side by side in a disposable area. Confirm texture and F3 properties, then reload the area and check creative pick-block preserves each preset. Verify a second event channel on adjacent stones stays distinct. In unprotected terrain compare mining resistance against obsidian and check no drops. Verify controller interaction and transformations only after D and E are integrated.
