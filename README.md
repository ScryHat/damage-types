# Damage Types

A Minecraft library mod (26.1 to 26.4, patches included) for **Fabric** and **NeoForge**, built from one codebase with
[Architectury](https://docs.architectury.dev/) (build tooling only: players don't need Architectury API).

**[Read the design](DESIGN.md)** for what each type does and why, without the code.

It sorts damage into kinds that other mods can deal, detect and resist. On its own it changes little: the
[Poison](#poison) effect works differently, but no mob or item has a resistance until a mod or data pack gives it one, or a server owner [sets it](#settings-for-mobs).

## The kinds

| Kind | Minecraft's own damage in it | Armor protects |
|---|---|---|
| `physical` | Weapons, mob attacks, arrows, explosions, falls, cactus | yes |
| `fire` | Fire, lava, magma blocks, fireballs | yes |
| `frost` | Powder snow, the Freezing effect | no |
| `lightning` | Lightning bolts | yes |
| `arcane` | Harming potions, Evokers, Guardians, dragon's breath, sonic booms, Thorns | no |
| `spirit` | The Wither effect, wither skulls | no |
| `chaos` | The Poison effect | no, and nothing else does either |

"Armor protects" is about the damage this mod adds, which follows the closest vanilla damage. Vanilla's own damage types
keep their rules.

Nothing resists `chaos`: not armor, Protection, the Resistance effect or the resistances below. There is no poison damage:
poison is an effect that deals `chaos` (see [Poison](#poison)).

Drowning, starving, suffocating, cramming, the void and `/kill` have no kind, so nothing resists them.

A mod's damage type that isn't in any of the tags below is physical if armor protects against it, and otherwise has no
kind.

## Data packs and commands

- **Deal it:** `/damage @s 4 damagetypes:frost`. Each kind has two damage types: `damagetypes:<kind>` for damage nobody
  caused (no knockback), and `damagetypes:<kind>_attack` for attacks.
- **Resist it:** the attribute `damagetypes:<kind>_resistance` is in percent, from -400 to 100. 25 takes a quarter off,
  100 is immune, -100 doubles the damage. Works anywhere attributes do: items, effects, enchantments, `/attribute`.
- **Resist poison:** the attributes `damagetypes:poison_duration_resistance` and `damagetypes:poison_speed_resistance`, and the
  entity type tag `damagetypes:immune_to/poison`. See [Poison](#poison).
- **Species:** put entity types in the tags `damagetypes:weak_to/<kind>` (takes double), `damagetypes:resistant_to/<kind>`
  (half) or `damagetypes:immune_to/<kind>`. These multiply with the attribute. Blazes, Magma Cubes and Striders are weak
  to `frost`, and nothing else is in these tags.
- **What lightning, frost and spirit do besides hurting** has [attributes](#attributes-of-the-attacker) too.
- **Sort other damage types:** add them to the damage type tag `damagetypes:<kind>`, or `damagetypes:untyped` for no
  kind. If one is in several, a special kind wins over physical.

There is no attribute or species tag for `chaos`.

Resistances apply before armor, shields and enchantments. Vanilla's rules still apply on top: Fire Resistance blocks all
`fire` damage, and Witches take less `arcane`. This mod's
`frost` isn't vanilla's freezing damage, so Blazes take double instead of five times as much and the `freeze_damage` game
rule doesn't turn it off.

## Settings for mobs
Server owners can set what any mob resists, without a data pack, in `config/damagetypes/mob_resistances.json`. The mod makes
the file, with an explanation in it, when a server or single-player world first starts. Changes apply on the next start or
with `/reload`, also to mobs that are already there.

```json
{
	"#minecraft:undead": { "poison_duration": 50 },
	"minecraft:blaze": { "fire": 50, "frost": -200 },
	"othermod:ice_golem": { "frost": 100, "fire": -100 }
}
```

- Mobs go by their id, and groups of them by an entity type tag with `#` in front. A mob's own entry wins over its groups,
  and later groups over earlier ones.
- The types are `physical`, `fire`, `frost`, `lightning`, `arcane` and `spirit`, in percent like the attributes: 100 is immune,
  50 takes half, 0 is normal, -100 takes double. The lowest is -400.
- For poison, `poison_duration` and `poison_speed` work like the [attributes](#poison) of those names: a `poison_duration` of
  100 can't be poisoned, and anything less can.
- A setting replaces what the mob has for that type otherwise, from Minecraft or from the tags above. Attributes still
  multiply with it.
- What isn't in the file stays as it is. Mistakes are skipped with a warning in the log, and a file that can't be read counts
  as empty.

`default_mob_resistances.json`, next to it, lists what mobs have without any settings, other mods' included. It is written
again at every start and reload, only for reference.

Some of Minecraft's rules can't be set here, because they aren't about a type of damage or aren't a percentage:

- immunity to one thing only: the Wither effect (Wither Skeletons, the Wither), falling, and freezing in powder snow (Polar
  Bears and Snow Golems, for example)
- dodging or ignoring projectiles, as Endermen, Breezes and Shulkers do, and what the Wither and the Warden ignore in some states
- the armor some mobs have, and mobs that water hurts
- rules that other mods write into their own mobs' code. Their fire immunity can be changed, unless their code overrides that
  too.

A mob that is fireproof in Minecraft but not in the settings takes fire damage and burns, but players on a dedicated server
don't see flames on it.

In code, `MobResistances.get(type, kind)` is the setting, or null. `Resistances.multiplier` already includes it.

## Using it from a mod

```java
// Deal damage: from an attacker, from a projectile, or from nobody.
target.hurtServer(level, DamageKind.FROST.source(level, attacker), 4);
target.hurtServer(level, DamageKind.FROST.source(level, projectile, shooter), 4);
target.hurtServer(level, DamageKind.FROST.source(level), 4);

// Which kind is this damage? Null if it has none.
DamageKind kind = DamageKind.of(damageSource);

// Resistances: the attribute, and what damage is multiplied by.
Holder<Attribute> attribute = Resistances.attribute(DamageKind.FROST);
float multiplier = Resistances.multiplier(target, DamageKind.FROST);
```

### Hits close together
For half a second after a hit, Minecraft ignores others, except for what they deal above it. This mod's damage has a half
second of its own for each kind and attacker. So a sword's 7 physical and 3 frost both count, and so do two players'
spells, but one player's frost hits can't land in full more than twice a second. Damage nobody caused has one for each
kind.

An elemental weapon deals its extra damage in the same hit, without knocking back a second time:

```java
target.hurtServer(level, DamageKind.FROST.extra(level, attacker), 3);
```

Damage types of other mods can work like this too: add them to the damage type tag `damagetypes:own_cooldown`. Vanilla's
own damage keeps Minecraft's rule.

### Burning
`DamageKind.FIRE` is only the hit. To also set the target on fire, with any strength:

```java
Burning.ignite(target, attacker, 5, 8);  // 5 damage a second for 8 seconds
```

A target has one burn. Whenever it is set on fire again, by anything, it keeps the highest damage and the longest time left
of the two. Minecraft's own fire counts as 1 a second, so Fire Aspect and standing in fire or lava keep a stronger burn
going too.

To players it is ordinary fire: same flames, water puts it out, and Fire Protection and Fire Resistance work.

### Chill and freeze
This mod's `frost` damage also chills, by itself. Vanilla's freezing doesn't, but any damage type in the damage type tag
`damagetypes:chills` does.

- **Chill** slows movement and attacks. Every mob and player has a chill meter from 0 to 100. A frost hit adds 2 for each percent of
  maximum health it takes, and the meter drains 10 a second by itself, so building it up takes hits in quick succession.
  Everything is up to 80% slower: movement, mobs' attacks, shots and spells, Creeper fuses, and players' attack speed,
  bows and eating. Mining isn't slowed. Players see it as the effect `damagetypes:chill`, with 10 levels.
- **Freeze**: a full meter freezes the target for 3 seconds (the effect `damagetypes:frozen`). It can't move, attack, shoot,
  cast or use anything, but it can still be pushed. The meter is emptied, and stays empty until it thaws, so freezing it
  again takes as much as the first time.

There are no exceptions for bosses: their health makes them hard to freeze.

The attribute `damagetypes:action_speed`, from 0 to 1, is what slows actions, and 0 is frozen. A mob that acts outside its
AI can check `Frost.actsThisTick(mob)`.

```java
Frost.addChill(target, 20);     // like a hit that took 10% of its health, but without damage
Frost.keepChilled(target, 30);  // at least 30: for areas, safe every tick, and never freezes
Frost.freeze(target);
Frost.isFrozen(target);
Icicle.surround(level, entity, () -> stillThere);  // the icicles, around anything
```

### Lightning
This mod's `lightning` damage does three things by itself. Vanilla's lightning bolts don't, though lightning resistance
works on them, but any damage type in the damage type tag `damagetypes:shocks` does.

- **Varied damage:** each hit deals between 50% and 150% of its damage.
- **Shock:** for 3 seconds, the next direct hit on the target deals 25% more, and ends the shock (the effect
  `damagetypes:shocked`). It works for damage of any kind, except over time and from the surroundings, such as burning,
  poison or a fall. The hit that shocks doesn't get it. Add your own damage over time to the damage type tag
  `damagetypes:over_time`.
- **Chain:** each hit has a 30% chance to jump to the nearest enemy within 4 blocks that it can see, for half the
  damage. It jumps twice at most, never to the same target again, and each jump shocks too. The first target can be
  anything.
  - Enemies of a player are hostile mobs, and neutral ones such as Endermen or wolves while they are angry at that player.
  - Enemies of a mob are players it is hostile to and whatever else it attacks. Pets go by their owner.
  - The game rule `damagetypes:lightning_chains_hit_anything`, off by default, lets it jump to anything nearby, except the
    attacker, their mount, pets and team, and players they can't hurt.

`Lightning.shock(target, attacker)` shocks without damage.

### Spirit
This mod's `spirit` damage only drains, like any damage type in the damage type tag `damagetypes:drains`. Vanilla's Wither
effect, which is `spirit` damage too, works as always.

- The attacker heals 20% of the health the target loses, but at most 2 health a second from all targets together.
- A hit can't take more than the attacker can heal from. Missing 2 health allows 10 damage, and at full health they deal
  none. Other damage in the same attack still lands.
- Undead and things that aren't alive can't be drained and take none: the entity type tag `damagetypes:cannot_drain`.
- Damage that nobody caused has nobody to heal, and just hurts.

**Any mob that deals spirit damage should also have some other damage to deal while it is at full health.** Otherwise it
does nothing until something hurts it.

### Attributes of the attacker
These change the numbers for whoever has them, so weapons, enchantments and mobs can all use them.

| Attribute | Default | |
|---|---|---|
| `damagetypes:chill_strength` | 0 | How much more frost chills, in percent |
| `damagetypes:lightning_min_damage` | 50 | The least that lightning deals, in percent |
| `damagetypes:lightning_max_damage` | 150 | The most that lightning deals, in percent |
| `damagetypes:shock_strength` | 25 | How much more the hit after a shock deals, in percent |
| `damagetypes:chain_chance` | 30 | How likely lightning is to jump, in percent |
| `damagetypes:chain_range` | 4 | How far it jumps, in blocks |
| `damagetypes:chain_jumps` | 2 | How often it jumps at most |
| `damagetypes:spirit_drain` | 20 | How much of the health taken heals, in percent |
| `damagetypes:spirit_drain_limit` | 2 | The most health to heal in a second |

They have methods in `Frost`, `Lightning` and `Spirit`, such as `Lightning.chainChance()`. The other numbers are constants
at the top of those classes.

### Poison
To poison something, give it Minecraft's Poison effect as usual. This mod changes how it works, for all poison:

- It deals `chaos`, so Protection and the Resistance effect no longer reduce it. It still never kills, but `chaos` dealt
  directly can.
- Other hits can't swallow its damage.
- Each time something is poisoned adds a dose, with the speed of its own level and its own time. How many doses hurt at once is
  up to the game rule `damagetypes:max_poison_doses`, from 1 to 100:
  - At 1, the default, poison doesn't stack. As in the base game, the highest level hurts, and a longer one takes over again
    when it runs out.
  - Above 1, the strongest doses hurt together. `/gamerule damagetypes:max_poison_doses 5` lets five of them stack.
- Each dose deals 0.8 damage a second at level I, 1.7 at II and 2 above that, as in the base game. Players see one effect, with
  the highest level.
- Areas never stack, whatever the game rule says: lingering potions, and whatever uses `Poison.keepPoisoned`.
- The Poison effect is otherwise the usual one, so milk and honey cure all doses.

```java
Poison.keepPoisoned(target, 40, 0);  // for areas: at least 2 seconds of Poison I, safe every tick
Poison.doses(level, target);         // how many hurt it now
```

What resists poison resists the effect, not the damage. Both attributes are in percent and work anywhere attributes do:

- `damagetypes:poison_duration_resistance` (`Poison.durationResistance()`) makes new poison shorter. At 100 the entity can't
  be poisoned, and poison it already has ends.
- `damagetypes:poison_speed_resistance` (`Poison.speedResistance()`) makes poison hurt less often: half as often at 50, never
  at 100.

Species in the entity type tag `damagetypes:immune_to/poison` can't be poisoned, like the ones Minecraft exempts (undead
and spiders). They do take `chaos` damage.

### Areas on the ground
A lingering area, such as the fire a fireball leaves behind, should apply the lingering effect of its kind and keep
refreshing it, instead of dealing hits: `Burning.ignite` for fire, `Frost.keepChilled` for frost, `Lightning.shock` for
lightning, `Poison.keepPoisoned` for poison.

- The fireball's hit and its area don't compete: a burn never shares its half second with fire hits.
- Standing in it keeps the effect going, and leaving lets it run out.
- Overlapping areas don't add up, because the highest damage and longest time win.

It is safe to apply these every tick. This is advice, not a rule the mod enforces: an area that has to hit can still deal
damage as usual, at most twice a second for each kind and attacker.

### Setup
To build against it, get the jars from the download catalog in `build.gradle`:

```gradle
repositories {
	exclusiveContent {
		forRepository {
			ivy {
				url = 'https://raw.githubusercontent.com/ScryHat/scryhat-mc-mods/main/mods'
				patternLayout { artifact '[organisation]/[module]/[organisation]_[module]_[classifier]_[revision].[ext]' }
				metadataSources { artifact() }
			}
		}
		filter { includeGroup 'damagetypes' }
	}
}

dependencies {
	// <Minecraft version>:<mod version>:<loader>. Common code can use the fabric jar.
	implementation 'damagetypes:26.4:0.3.0:fabric'
}
```

Then require it, so that players are told when it is missing. In `fabric.mod.json`:

```json
"depends": { "damagetypes": ">=0.3.0" }
```

In `neoforge.mods.toml`:

```toml
[[dependencies.yourmod]]
modId = "damagetypes"
type = "required"
versionRange = "[0.3.0,)"
ordering = "AFTER"
side = "BOTH"
```

Players install it on both the server and every client.

## Requirements
- JDK 25 (Eclipse Temurin)

## Layout
- `common/`: the mod itself. Plain Minecraft code only.
- `fabric/`: the Fabric entrypoint, `fabric.mod.json` and the game tests (`src/gametest`, not in the release jar).
- `neoforge/`: the NeoForge entrypoint and `META-INF/neoforge.mods.toml`.
- `versions/`: a file for each Minecraft version the mod is released for.

The little code that differs between Minecraft versions is in `common/src/mc<version>`, named after the first version it is
for. Each file in `versions/` says which one it uses.

## Build & run
```
./gradlew build releaseJars    # release jars, staged in build/release/<MC version>:
                               #   damagetypes_<MC version>_fabric_<version>.jar
                               #   damagetypes_<MC version>_neoforge_<version>.jar
./gradlew :fabric:runClient    # launch Minecraft with the mod on Fabric
./gradlew :neoforge:runClient  # ... or on NeoForge
./gradlew :fabric:runGametest  # headless game tests
.github/neoforge_test.sh       # checks damage, resistances, frost and settings on a NeoForge server
```

These use Minecraft 26.4. Add e.g. `-Pminecraft=26.2` to any of them for another version.

### Minecraft versions
Each major Minecraft version has a file in `versions/` with the versions of Minecraft, Fabric Loader, Fabric API and
NeoForge to build with. Its jars are built for the first release of that version and also run on its patches.
Add `-Pnewest_patch` to any run command to use the newest patch instead; CI tests both. When a new patch comes out,
update `minecraft_patches` and the `newest_*` versions in the file. Only if a patch breaks the mod does it need jars of its own.

To support another major version, add a file to `versions/`, and the version to the test matrix in
`.github/workflows/release.yml`.

## Releasing
Only a root `release.json` requests publication. For a new Damage Types release, set `version` to match
`mod_version` in `gradle.properties`, keep `channel` at `stable`, and put the release notes in `changelog`.
A version bump or a `CHANGELOG.md` edit alone does not request a release.

On a push to `main`, the shared [ScryHat workflow](https://github.com/ScryHat/scryhat-mc-mods) runs only after
all eight jars pass metadata and catalog compatibility checks and both loaders pass server tests on the first
release and newest patch of each Minecraft version. Pull requests touching the mod, `v*` tags and manual runs
only run checks; they cannot publish.
