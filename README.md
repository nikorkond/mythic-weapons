# Mythic Weapons

A Forge mod for Minecraft Java 1.20.1 that adds four mythic weapons. Each weapon has abilities that cost **Power**. It counts **unique kills** and can be upgraded on an anvil to **tier II** (25 unique kills) and **tier III** (50 unique kills).

![The four weapons](preview/all.png)

## Installation

You need **Minecraft Java 1.20.1** with **Forge 47.x** (made with 47.4.29). Download `mythicweapons-<version>.jar` from [Releases](../../releases) and put it in the `mods` folder (on Windows: `%APPDATA%\.minecraft\mods`), then start the Forge 1.20.1 profile. On a server the jar goes in the server's `mods` folder, and players need the mod too. The mod needs **[Curios API](https://www.curseforge.com/minecraft/mc-mods/curios)** (5.4 or newer) on the server and on every client.

| | Weapon | Right Click | Sneak + Right Click | Passive | Damage (I → II → III) | Speed (I → II → III) |
|---|---|---|---|---|---|---|
| <img src="preview/rootspear.png" width="48"> | **Rootspear** | Throw (1 Power) | Lunge (1 Power) | Speed while held | 6 → 8 → 10 | 1.0 → 1.1 → 1.2 |
| <img src="preview/crimson_cleaver.png" width="48"> | **Crimson Cleaver** | Crimson Slash (2 Power) | — | heals part of the damage dealt | 9 → 11 → 13 | 0.8 → 0.8 → 0.9 |
| <img src="preview/void_edge.png" width="48"> | **Void Edge** | Void Step (1 Power) | — | extra damage from behind, Void Mark | 7 → 9 → 11 | 1.6 → 1.6 → 1.7 |
| <img src="preview/storm_hammer.png" width="48"> | **Storm Hammer** | Tremor (1 Power) | Thunder (3 Power) | — | 10 → 12 → 14 | 0.7 → 0.7 → 0.8 |

## Abilities

Each tier makes the abilities stronger. The values are listed as tier I / II / III.

**Rootspear**
- Throw: 12 / 15 / 18 damage to the target, and the spear comes back at once. Tier II adds Slowness III for 3 s. At tier III, roots hold the target in place for 2 s.
- Lunge: leap in the direction you look. Tier II leaps further, with slow falling. Tier III leaps furthest and also gives Strength I for 4 s.
- Agility: while held, Speed II / Speed II and Jump Boost / Speed III and Jump Boost II.

**Crimson Cleaver**
- Crimson Slash: 9 / 11 / 13 damage that sets targets on fire. It covers a 120° arc of 3 blocks / 180° of 4 blocks / a full circle of 5 blocks. From tier II it leaves fire on the ground. At tier III each enemy hit heals you 1 heart.
- Blood Hunger: every hit heals 10% / 20% / 30% of the damage dealt.

**Void Edge**
- Void Step: teleport behind the target, up to 12 / 12 / 16 blocks away. From tier II you turn invisible (2 s, then 3 s at tier III). At tier III the target gets Weakness II.
- Backstab: hits from behind deal +50% / +75% / +100% damage.
- Void Mark: a backstab marks the target for 5 / 6 / 8 s (a violet ring over its head; a marked player gets a message). Void Step finds your marked target without looking at it (up to 24 / 24 / 32 blocks, even behind walls) and costs no Power; the step uses up the mark. Void Step never lands you inside a wall.

**Storm Hammer**
- Tremor: slam the ground and knock back enemies within 4 / 5 / 6 blocks. From tier II they are stunned (1 s, then 2 s at tier III).
- Thunder: lightning strikes the target you look at, up to 32 blocks away. Tier II adds bolts on the 2 nearest enemies, and tier III on the 4 nearest.

## How it works

- **Power:** 0 to 5. While you hold a mythic weapon, the Power bar takes the place of the experience bar, in the weapon's colours. It charges up: you regain 1 Power every 20 seconds and 1 for each kill.
- **Cooldowns:** every ability also has its own cooldown, shorter at higher tiers: Throw 6/5/4 s, Lunge 5/4/3 s, Crimson Slash 8/7/6 s, Void Step 6/5/4 s, Tremor 8/7/6 s, Thunder 20/16/12 s. The weapon's hotbar slot shows the right-click cooldown as a white sweep and the sneak ability's cooldown as a thin coloured bar along the top. A soft chime plays when an ability is ready. Cooldowns carry over relogging and death.
- **Unique kills:** each mob type counts once, and each player counts once.
- **Upgrade:** hold the weapon and Sneak + Right Click an anvil. You need 25 unique kills for tier II and 50 for tier III. Upgraded weapons get the enchantment glint.
- **Protected:** mythic weapons cannot be enchanted and never lose durability. A dropped weapon is not destroyed by cactus, fire, lava, explosions or lightning, and it does not despawn. If it falls into the void, it comes back to the player who threw it or to solid ground. Mythic weapons can only be stored in chests and barrels: any other container, modded ones included (ender chest, shulker boxes, furnaces, hoppers, backpacks, minecarts...), gives the weapon back, and automation spits it out beside the block. A weapon picked up from the ground goes to your main inventory, never into a backpack. Weapons cannot be hidden inside backpacks or other container items either: they are taken out at once, also from backpacks stored in chests, barrels or the ender chest.
- **Tooltip:** each weapon's tooltip uses its own colours and shows its stats, abilities and progress to the next tier.
- **Visual effects:** every ability has its own particle effects, such as a leaf helix for the thrown spear, a crescent that sweeps around the Crimson Slash, a collapsing rift for Void Step, a shockwave of ground debris for Tremor and a charged ring under each lightning bolt. Hits, kills and upgrades have effects in the weapon's colours. When you stand still for 3 seconds, particles start to come off the held weapon (more with each tier). At tier III, two motes also circle around you. The server sends these particles, so other players see them too.

## Altars

Weapons are not crafted on a crafting table. Each weapon has its own **altar**. Right click the altar with its offering in your inventory, and a five-second ritual creates the weapon: colours spiral into the altar, then a harmless lightning bolt strikes and the weapon is left floating one block above the ground. A sign above the altar lists the offering, each item with its icon, name and a counter: green when you have enough, red when you don't. In creative mode the ritual is free. Each altar works **once**: it crumbles when the weapon appears.

![Altars](preview/altars.png)

| Altar | Creates | Offering |
|---|---|---|
| Root Altar | Rootspear | 32 blocks of emerald, 1 sniffer egg, 5 wild armor trims, 3 netherite ingots, 2 sticks, 64 moss blocks |
| Crimson Altar | Crimson Cleaver | 16 blaze rods, 32 nether wart, 32 blocks of gold, 3 netherite ingots, 3 netherite scrap, 1 nether star |
| Void Altar | Void Edge | 8 ender chests, 16 ender pearls, 1 netherite sword, 16 echo shards, 2 netherite ingots, 64 amethyst shards |
| Storm Altar | Storm Hammer | 32 blocks of iron, 64 blocks of copper, 16 lightning rods, 2 sticks, 3 netherite ingots, 16 blocks of redstone |

Altars cannot be mined in survival. They are meant to be placed in a structure by a map maker or an admin.

The mod includes shrines with altars. They never generate in the world. Place them with a command:

| Shrine | Altar | Size (blocks) | Command |
|---|---|---|---|
| Root shrine | Root Altar | 43 × 38 × 48 | `/place template mythicweapons:rootspear_shrine ~ ~ ~` |
| Crimson shrine | Crimson Altar | 19 × 57 × 19 | `/place template mythicweapons:crimson_cleaver_shrine ~ ~ ~` |
| Void shrine | Void Altar | 37 × 22 × 37 | `/place template mythicweapons:void_edge_shrine ~ ~ ~` |
| Storm shrine | — (place the Storm Altar yourself) | 63 × 37 × 63 | `/place template mythicweapons:storm_hammer_shrine ~ ~ ~` |

Operators can save their own builds of any size (up to 512 blocks per side) with `/mw save <from> <to> <name>`. The structure block stops at 48. Add `true` at the end to save entities too.

All four weapons and their altars are in the **Mythic Weapons** creative tab. The game text is available in English and Polish.

## The Blood Ring

An operator starts the event with `/mw start ring [player]`. The chosen player gets the **Blood Ring**, worn in the Curios ring slot. The ring gives blood powers and has rules of its own. In time a **False God** calls the wearer, talks to them and gives orders. What follows is for the players to find out.

- Whoever wears the ring, or carries what it leaves behind, cannot hold mythic weapons. They drop and cannot be picked up.
- **Heart Jar:** a glass bottle in the middle of the crafting grid with 8 nether stars around it. It holds what the ring leaves behind for a while. Like the weapons, it cannot be destroyed.
- The Blood Sea is a dimension of its own. It ends 4000 blocks from its centre, where the blood falls into the void.
- The ring speaks to its wearer when it matters, and a diary of its last wearer waits near home. It is not written in plain letters.
- **Kids mode:** `/mw kidsmode on|off` (operators). A player killed because the ring demands it keeps their inventory and experience for that death.

### Blood altar and blood moon

- **Blood moon:** every 20th night the moon turns red. Nobody can sleep through it, and a player who dies drops their head. The **Compass of the Blood Moon** (a compass with 4 Blood of Prey around it) counts the nights that are left.
- **Blood of Prey:** whoever has the ring's blood fills glass bottles with it. It is the base of the mod's own brews.
- **Blood altar:** for the one who carries what the ring leaves behind. It makes short potions (20 s), the only ones they can drink. The **Blood Candle** begins the trial that makes the altar stronger.
- **Blood Altar Manual:** a picture book about the altar and the bottles of blood: how to build and wake the altar, every potion with its ingredients, tier II, Blood of Prey and the Blood Vial. Crafted from a book and 1 Blood of Prey.

![Blood Altar Manual](preview/blood_manual.png)

- **Potion of Fury (I and II, also as a splash potion):** brewed in an ordinary brewing stand from Blood of Prey. Great strength, but it blinds you.

## The Pantheon

The other side: a main god, **THE HOLY**, and four lesser gods. The mod has their statues to build with (creative mode; they cannot be broken in survival). The gods speak in riddles and give orders, which show as quest panels on the left of the screen (the O key hides them).

![Statues of the gods](preview/statues.png)

- **The prophecy:** `/mw start dream <x y z> [player]` (operators). The world remembers the coordinates, so later `/mw start dream [player]` is enough. The next time that player goes to bed, they have a dream, and wake up knowing where the Pantheon is.
- Right click a statue to talk to the god. He only promises to come: go to bed, and you meet him in a dream (one god each night). THE HOLY gives all his orders that way, a lesser god only the first time; otherwise the statue answers itself. **THE HOLY**, **Kairos** (the scales), **Xiuhtecuhtli** (fire), **Nestis** (fasting) and **Alyg** (blindness: his cloth must be worn for his order; if you lose it, ask his statue again).
- **Ranks:** the gods' orders and your level in the Bible lead from the bottom up. The rank is shown before your name; each one comes with a reward. Whoever has the Blood Ring or the heart has no rank, and the statues do not speak to them.

  | Rank | What it needs | Reward |
  |---|---|---|
  | Novice | The first dream of THE HOLY (touch his statue, then sleep) | Wooden Cross |
  | Monk | Level 5. THE HOLY: 100 zombies; 25 skeletons in one night; one whole night without sleeping or dying | 3 Small Holy Water; you can make Holy Water |
  | Priest | Level 12. Xiuhtecuhtli: 60 burning creatures. Nestis: 60 monsters without eating | Silver Cross; you can craft it |
  | Inquisitor | Level 20. Kairos: 40 creatures that hit you first. Alyg: 30 monsters while blind. THE HOLY: the Wither | Golden Cross; you can craft it |

- **Holy Water** (from the rank of Monk): right click the statue of THE HOLY with a glass bottle (once a day) for a small one, or make it yourself in a cauldron, each size from the one before:
  - small: a full water cauldron, a Gold Ingot, a Wooden Cross (10 s);
  - medium: 3 small ones poured into a cauldron, a Golden Apple, a Silver Cross (20 s);
  - large: 3 medium ones, a Ghast Tear, a Golden Cross (30 s, and the undead come for you).

  Throw the item in, then hold the cross up next to the cauldron until the light goes out: by day, under the open sky, without rain. You get 2 bottles. The cauldron tells you what it still needs. Sneak and right click with an empty hand to take the item back out; an empty bucket pours Holy Water away. If you lower the cross, you start again; if someone with the Blood Ring or the heart comes close, the water turns to blood.

  Drink it to remove bad effects and heal, or sneak and right click to throw it: it burns the undead and anyone with the Blood Ring. The player with the heart takes no hit, but is set on fire (3, 5 or 8 s) and gets Weakness, Nausea and Blindness for a short time (6, 8 or 11 s).
- **Crosses** (wooden, silver, golden): hold right click to raise one. It pushes the undead away; silver and gold also burn them. Anyone with the Blood Ring or the heart is pushed too, and cannot hold one; the heart's player takes no hit, but is set on fire and gets Weakness and Nausea (gold: Blindness too). Silver and gold are crafted with holy water.
- **The Bible:** THE HOLY gives it to you with his first order. Right click opens it. Click a statue with it to see the upgrades of that god, Shift + click to choose the god (after you have done his order): two of them can be with you at a time, THE HOLY always is. Quests in the book (four a day, three a week, drawn at random from 23) give XP: click a finished one to collect it. Every 300 XP is a level, and every level gives 2 points for upgrades. Dying takes nothing. Upgrades of a god work only while that god is with you, and none work for whoever has the Blood Ring or the heart. The three great powers (Mask of the Sun, Judgement, Eclipse) are used with Shift + right click with the Bible, each once in 5 minutes. Operators can set a level with `/mw bible <level> [player]`.
- Operators can start a meeting with `/mw start <kairos|xiuhtecuhtli|nestis|alyg> [player]`, test the orders with `/mw quest <done|reset> [player]`, and set a rank with `/mw rank <none|novice|monk|priest|inquisitor> [player]`.

None of the mod's items show up in **Just Enough Items** (JEI), so they cannot be looked up there. JEI is not required.

## Development

You need JDK 17. The build uses Forge 47.4.29 and the Gradle wrapper.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
.\gradlew.bat build        # jar in build/libs/
.\gradlew.bat runClient    # start the game with the mod
```

The 3D models come from `tools/gen-models.mjs` (`node tools/gen-models.mjs .`). The script writes the item models, a pixel-art texture for each weapon, the Blockbench projects in `blockbench/` and the images in `preview/`. Running it again overwrites any changes made by hand in Blockbench.

To test a tier without collecting kills: `/give @s mythicweapons:storm_hammer{MythicTier:3}`. More details are in [CLAUDE.md](CLAUDE.md).

## Credits

The look of the **Void Edge** is inspired by artwork of a dark longsword with a glowing violet fuller and a violet gem in the cross guard (author unknown). Earlier versions are kept in `tools/gen-models.mjs` (`VOID_STYLE`): `longsword`, inspired by a fan render of a glowing violet longsword; `crystal`, inspired by "Enderwalk" by ALISHMII; and `ring`, inspired by "VOID" by VIK CLEO NATURIN. The models and textures in this mod are our own pixel-art versions, not copies of the artworks.

The statues and the gods are based on player skins from NameMC (authors unknown). If one of them is yours, open an issue and you will be credited, or the skin will be removed.

## License

MIT, see [LICENSE](LICENSE).
