#!/usr/bin/env bash
# Starts a NeoForge server, checks with commands that damage, resistances, frost and the settings work there, and stops it. The game tests
# cover the details, but only run on Fabric. Arguments are passed to Gradle, e.g. -Pminecraft=26.2.
set -uo pipefail
cd "$(dirname "$0")/.."
log=$(mktemp)

# The server gets settings of its own while this runs.
settings=neoforge/run/config/damagetypes/mob_resistances.json
if [[ -e $settings ]]; then mv "$settings" "$log.settings"; fi
trap 'rm -f "$settings"; if [[ -e $log.settings ]]; then mv "$log.settings" "$settings"; fi' EXIT

# Waits for a line in the server's log. Any further arguments are a command to repeat until it is there.
wait_for() {
	local line=$1
	shift
	for _ in {1..1200}; do
		if grep -qE "$line|BUILD FAILED" "$log"; then break; fi
		if (($#)); then echo "$*"; fi
		sleep 1
	done
}

{
	wait_for 'Done \('
	sed 's/^\t*//' <<-'COMMANDS'
		forceload add 0 0
		summon minecraft:cow 0 300 0 {NoAI:1b,Health:10f,Tags:["normal"]}
		summon minecraft:cow 2 300 0 {NoAI:1b,Health:10f,Tags:["resistant"]}
		summon minecraft:cow 4 300 0 {NoAI:1b,Health:10f,Tags:["immune"]}
		summon minecraft:cow 6 300 0 {NoAI:1b,Health:10f,Tags:["poisoned"]}
		summon minecraft:spider 8 300 0 {NoAI:1b,Tags:["spider"]}
	COMMANDS
	# Commands can't find the cows until their chunk has loaded.
	wait_for '\] cows loaded' 'execute if entity @e[tag=normal] if entity @e[tag=resistant] if entity @e[tag=immune] if entity @e[tag=poisoned] if entity @e[tag=spider] run say cows loaded'
	sed 's/^\t*//' <<-'COMMANDS'
		attribute @e[tag=resistant,limit=1] damagetypes:frost_resistance base set 50
		attribute @e[tag=immune,limit=1] damagetypes:poison_speed_resistance base set 100
		damage @e[tag=normal,limit=1] 4 damagetypes:frost
		damage @e[tag=normal,limit=1] 2 damagetypes:fire
		damage @e[tag=resistant,limit=1] 4 damagetypes:frost
		effect give @e[tag=immune] minecraft:poison 1000
		effect give @e[tag=poisoned] minecraft:poison 1000
	COMMANDS
	# The first cow lost 40% of its health to frost.
	wait_for '\] chill works' 'execute if entity @e[tag=normal,nbt={active_effects:[{id:"damagetypes:chill"}]}] run say chill works'
	echo 'effect give @e[tag=resistant] damagetypes:frozen 1000'
	echo 'effect give @e[tag=resistant] damagetypes:shocked 1000'
	wait_for '\] icicles work' 'execute if entity @e[type=minecraft:block_display] if entity @e[tag=resistant,nbt={active_effects:[{id:"damagetypes:shocked"}]}] run say icicles work'
	# Once poison has hurt the cow without resistance, it has had the time to hurt the immune one too.
	wait_for '\] poison works' 'execute if entity @e[tag=poisoned,nbt=!{Health:10f}] run say poison works'
	# The server has made the file by itself. Spiders can't be poisoned until the change is loaded.
	if grep -q '^{' "$settings"; then echo 'say settings created'; fi
	echo '{ "minecraft:spider": { "poison_duration": 0 } }' >"$settings"
	echo reload
	wait_for 'Applied effect (Poison|1) to Spider' 'effect give @e[tag=spider] minecraft:poison 1000'
	echo 'gamerule damagetypes:max_poison_doses'
	for tag in normal resistant immune; do
		echo "data get entity @e[tag=$tag,limit=1] Health"
	done
	echo stop
} | ./gradlew --no-daemon --max-workers=2 "$@" :neoforge:runServer 2>&1 | tee "$log"

health=$(grep -oE 'has the following entity data: [0-9.]+f' "$log" | grep -oE '[0-9.]+f' | paste -sd ' ')
if [[ $health != '4.0f 8.0f 10.0f' ]]; then
	echo "Expected health 4.0f 8.0f 10.0f (hit twice, resistant, immune to poison), got: $health"
	exit 1
fi
for check in '\] chill works' '\] icicles work' '\] settings created' 'max_poison_doses.* 1$' 'Applied effect (Poison|1) to Spider'; do
	if ! grep -qE "$check" "$log"; then
		echo "Missing: $check"
		exit 1
	fi
done
echo 'NeoForge damage, resistances, frost and settings work.'
