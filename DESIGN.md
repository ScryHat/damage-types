# Damage Types: the design

Minecraft has weapons that hurt, fire that burns, and a few odd kinds of magic, but mostly damage is just damage. This mod
gives other mods a shared set of damage types that each feel different: frost slows you down until you freeze, lightning
jumps between targets, spirit damage steals health.

It is a library. On its own it changes almost nothing in the game. It is there so that several mods can add ice spells,
flaming swords or lightning-proof armor that all work together.

**Status (December 2026):** everything under "The types" and "Shared rules" is in version 0.3.0. The
ideas under "For later" aren't built. **All numbers are starting points** to be tuned by playing.

One heart is 2 health, and all damage here is in health.

## The types

| Type | In short | What resists it |
|---|---|---|
| [Physical](#physical) | Ordinary hits | Armor, physical resistance |
| [Fire](#fire) | Can leave the target burning | Armor, fire resistance |
| [Frost](#frost) | Slows, then freezes | Frost resistance, but not armor |
| [Lightning](#lightning) | Unpredictable, shocks and jumps on | Armor, lightning resistance |
| [Arcane](#arcane) | Plain magic | Arcane resistance, but not armor |
| [Spirit](#spirit) | Steals health | Spirit resistance, but not armor |
| [Chaos](#chaos-and-poison) | What poison deals | Nothing |

The resistances are new. Each is a percentage that armor, potions, enchantments or anything else in another mod can give:
25% takes a quarter off, 100% makes you immune, and a negative one makes you weaker to it. Whole species can be weak (double
damage), resistant (half) or immune. This mod only adds one:
Blazes, Magma Cubes and Striders are weak to frost. [Server owners can change all of it](#shared-rules).
Apart from chaos, Minecraft's Protection enchantment and Resistance effect also help against all of them.

### Physical
Swords, arrows, mob attacks, falls and explosions, just as they are now. It has no special effect.

### Fire
The hit is ordinary. What's new is that fire can set a target burning with any strength, for example 5 damage a second for 8
seconds, where Minecraft always burns for 1 a second. It looks like normal fire and water puts it out.

Minecraft's Fire Resistance potion still blocks all of it.

### Frost
Every mob and player has a chill meter from 0 to 100.

- A frost hit adds 2 for each percent of the target's maximum health that it took. Taking a quarter of its health adds 50.
- The meter drains by 10 a second, quickly enough that you have to keep hitting.
- The fuller it is, the slower the target moves and attacks, up to 80% slower. That includes mobs' arrows and spells, Creeper
  fuses, and how fast players swing, draw a bow and eat.
- **At 100 the target freezes for 3 seconds.** Icicles grow around it, and it can't move, attack, shoot, cast, eat or use
  anything. The meter goes back to 0, so freezing it again takes just as much as the first time.

Players and mobs follow the same rules. Bosses have none of their own: they have so much health that they are hard to freeze.

### Lightning
Each hit does three things:

- **Varied damage:** it deals anywhere from 50% to 150% of its damage.
- **Shock:** for 3 seconds, the next direct hit on the target deals 25% more, whatever type it is. Then the shock is over.
  Burning and poison don't get the bonus and don't use it up.
- **Chain:** it has a 30% chance to jump to the nearest enemy within 4 blocks, for half the damage. It can jump twice, and never
  hits the same target again.

A player's lightning jumps to hostile mobs, and to neutral ones such as wolves or Endermen only while they are angry at that
player. Villagers, animals and other players are safe, unless you aim at them. A mob's lightning jumps to players and
whatever else that mob attacks. A game rule, off by default, lets lightning jump to anything nearby except your pets, your
team and players you can't hurt.

Lightning bolts from thunderstorms stay as they are, but lightning resistance helps against them.

### Arcane
Our name for the magic that is already in the game: Harming potions, Evokers, Guardians, dragon's breath, the Warden's sonic
boom. It has no special effect. It is the type for plain magic spells in other mods.

### Spirit
Spirit damage only drains. The attacker heals 20% of the health they take, up to 2 health (one heart) a second from all
targets together.

It can't take more than the attacker is able to heal from. Someone who misses 2 health can deal up to 10 spirit damage, and
someone at full health deals none. If the same attack also does other damage, that still lands.

Undead can't be drained, and neither can things that aren't alive, such as golems.

Withering counts as spirit damage, so spirit resistance helps against it, but it doesn't drain and otherwise works as always.

> **When adding a mob:** if it deals spirit damage, also give it some other damage. Otherwise it can't do anything while it is
> at full health.

### Chaos and poison
Nothing resists chaos: no armor, no enchantment, no potion.

It is what the Poison effect deals. Poison still can't kill you, though other chaos damage can.

**Poison can stack.** Every bite, sting or potion adds a dose that hurts at its own speed and runs out by itself. A game rule
sets how many can hurt at once. It is 1 by default, which is how the base game works: only the strongest poison counts. At 5,
five doses of Poison I hurt five times as much as one. Milk cures them all.

Since you can't resist the damage, resisting poison means resisting the effect itself. Gear can make poison:

- run out sooner,
- hurt less often,
- or not work on you at all.

## Shared rules

**Burning doesn't stack**, and neither does [poison](#chaos-and-poison) unless a game rule says so. A target has one burn. When
it gets another, from anywhere, it keeps the highest damage and the longest time left of the two.

**Hits close together all count.** Normally, Minecraft ignores most damage for half a second after a hit. Here, that half
second is separate for each type and each attacker. A sword that deals physical and frost damage gets both, and two players
casting at the same target don't cancel each other out.

**Areas on the ground apply the effect, not hits.** Burning ground sets you on fire, an icy patch keeps you chilled, and a
toxic cloud poisons you. So standing in one keeps the effect going, and it runs out after you leave. It never
adds up while you stand there: a toxic cloud is one dose of poison. This is advice for mods, not something the game enforces.

**Server owners decide what mobs resist.** A settings file on the server sets how much any mob, from Minecraft or another
mod, resists each type: from immune, through half and normal, to taking up to five times the damage. It can name one mob or a
whole group, such as all undead. For poison it sets whether a mob can be poisoned, for how long, and how often it hurts.
There is no setting for chaos, because nothing resists it.

By default nothing is changed, so mobs keep what the game gives them: Blazes are immune to fire, Witches shrug off 85% of
arcane damage, and undead and spiders can't be poisoned. A second file lists all of these. Any of them can be changed too, so
a Blaze can be made to burn.

A few of Minecraft's rules can't be set, because they aren't about a type of damage: which mobs can't wither, fall or freeze in
powder snow, the way Endermen dodge arrows, and mobs' natural armor.

**Other mods can change the numbers.** Gear and enchantments can raise how much an attacker's frost chills, how much their
lightning varies, shocks and jumps, and how much their spirit damage drains.

## For later

None of this is built or decided yet.

- **Explosions:** whether they should be a type of their own.
- **Water and lightning:** something should happen when lightning meets water, but not what.
- **Enchantments that chill more**, so that smaller hits build up to a freeze. They belong in another mod; this one is
  ready for them.
- **Potions:** a weaker Fire Resistance that only reduces fire damage, and a separate potion for walking through lava. Also
  for another mod.

---

For how to use all this in a mod or data pack, see the [README](README.md).
