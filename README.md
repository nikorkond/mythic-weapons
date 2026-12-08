# Mythic Weapons

A Forge mod for Minecraft Java 1.20.1 that adds four mythic weapons. Each weapon has abilities that cost **Power**. It counts **unique kills**, and after 10 of them you can upgrade it to **tier II** on an anvil.

> Work in progress: the code has not been compiled or tested in game yet, so there is no release jar.

| | Weapon | Right Click | Sneak + Right Click | Passive | Damage / speed (I → II) |
|---|---|---|---|---|---|
| <img src="preview/rootspear.png" width="48"> | **Rootspear** | Throw (1 Power) | Lunge (1 Power) | Speed II while held | 6 / 1.0 → 8 / 1.1 |
| <img src="preview/crimson_cleaver.png" width="48"> | **Crimson Cleaver** | Crimson Slash (2 Power) | — | heals 10% / 20% of damage dealt | 9 / 0.8 → 11 / 0.8 |
| <img src="preview/void_edge.png" width="48"> | **Void Edge** | Void Step (1 Power) | — | +50% / +75% damage from behind | 7 / 1.6 → 9 / 1.6 |
| <img src="preview/storm_hammer.png" width="48"> | **Storm Hammer** | Tremor (1 Power) | Thunder (3 Power) | — | 10 / 0.7 → 12 / 0.7 |

## Abilities

**Rootspear**
- Throw: 12 damage to the target, and the spear comes back at once. Tier II: 15 damage and Slowness III for 3 s.
- Lunge: leap in the direction you look. Tier II: a longer leap with slow falling.
- Agility: Speed II while held. Tier II: also Jump Boost.

**Crimson Cleaver**
- Crimson Slash: a 120° slash, 3 blocks long, for 9 damage that sets targets on fire. Tier II: 180°, 4 blocks, 11 damage, and it leaves fire on the ground.
- Blood Hunger: every hit heals you for part of the damage dealt.

**Void Edge**
- Void Step: teleport behind the target, up to 12 blocks away. Tier II: you also turn invisible for 2 s.
- Backstab: hits from behind deal extra damage.

**Storm Hammer**
- Tremor: slam the ground and knock back enemies within 4 blocks. Tier II: 5 blocks, and they are stunned for 1 s.
- Thunder: lightning strikes the target you look at, up to 32 blocks away. Tier II: three bolts, at the target and the two nearest enemies.

## How it works

- **Power:** 0 to 5, shown on the action bar (◆◇). You regain 1 Power every 20 seconds and 1 for each kill.
- **Unique kills:** each mob type counts once, and each player counts once. The count is shown in the item tooltip.
- **Upgrade:** once a weapon has 10 unique kills, hold it and Sneak + Right Click an anvil. It becomes tier II and gets the enchantment glint.

## Crafting (temporary)

Every recipe is shaped on a crafting table. Later versions will replace them with a ritual.

- **Rootspear:** a diagonal line. Put a block of emerald in the top right, a moss block in the center and a stick in the bottom left.
- **Crimson Cleaver:** a diagonal line. Put a block of redstone in the top right, a netherite ingot in the center and a blaze rod in the bottom left.
- **Void Edge:** a diagonal line. Put an echo shard in the top right, a diamond sword in the center and crying obsidian in the bottom left.
- **Storm Hammer:** the top row is iron block, lightning rod, iron block. Below that, put a stick in the center and another stick under it.

All four weapons are also in the **Mythic Weapons** creative tab. The game text is available in English and Polish.

## Development

You need JDK 17. The build uses Forge 47.4.29 and the Gradle wrapper.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
.\gradlew.bat build        # jar in build/libs/
.\gradlew.bat runClient    # start the game with the mod
```

The 3D models come from `tools/gen-models.mjs` (`node tools/gen-models.mjs .`). The script writes the item models, the shared texture palette, the Blockbench projects in `blockbench/` and the images in `preview/`. Running it again overwrites any changes made by hand in Blockbench. More details are in [CLAUDE.md](CLAUDE.md).

## License

All Rights Reserved: the mod's own code and assets have no open-source license yet. `LICENSE.txt` is the Forge MDK license and covers the Forge files that came with the MDK.
