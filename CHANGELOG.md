# Damage Types releases

Each release needs a `## <version>` section here before it is published: CI copies it into the
changelog in scryhat-mc-mods. Newest first.

## 0.1.0

First release. A library for other mods: on its own it changes nothing you'd notice in the game.

- Seven kinds of damage: physical, fire, poison, frost, lightning, arcane and soul. All of Minecraft's damage is sorted
  into them, except damage that nothing should resist, such as drowning and the void.
- A resistance attribute for each kind, on every mob and player, such as `damagetypes:frost_resistance`.
- Tags to make a whole species weak, resistant or immune to a kind, such as `damagetypes:weak_to/frost`.
- The Poison effect deals poison damage, which Minecraft otherwise doesn't tell apart from other magic.
- Hits close together count: this mod's damage isn't swallowed by the half second after another hit, such as a sword's.
- Burns of any strength. A target has one, and each new one keeps the highest damage and the longest time of the two.
