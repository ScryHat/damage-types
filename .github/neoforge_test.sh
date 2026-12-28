#!/usr/bin/env bash
# Starts a NeoForge server, checks with commands that damage and resistances work there, and stops it. The game tests
# cover the details, but only run on Fabric. Arguments are passed to Gradle, e.g. -Pminecraft=26.2.
set -uo pipefail
cd "$(dirname "$0")/.."
log=$(mktemp)

wait_for() {
	for _ in {1..1200}; do
		if grep -qE "$1|BUILD FAILED" "$log"; then break; fi
		sleep 1
	done
}

{
	wait_for 'Done \('
	sed 's/^\t*//' <<-'COMMANDS'
		forceload add 0 0
		summon minecraft:cow 0 300 0 {NoAI:1b,Health:10f,Tags:["normal"]}
		summon minecraft:cow 2 300 0 {NoAI:1b,Health:10f,Tags:["resistant"]}
		summon minecraft:cow 4 300 0 {NoAI:1b,Health:10f,Tags:["poisoned"]}
	COMMANDS
	sleep 5
	sed 's/^\t*//' <<-'COMMANDS'
		attribute @e[tag=resistant,limit=1] damagetypes:frost_resistance base set 50
		attribute @e[tag=poisoned,limit=1] damagetypes:poison_resistance base set 100
		damage @e[tag=normal,limit=1] 4 damagetypes:frost
		damage @e[tag=resistant,limit=1] 4 damagetypes:frost
		effect give @e[tag=poisoned] minecraft:poison 5
	COMMANDS
	sleep 3
	for tag in normal resistant poisoned; do
		echo "execute as @e[tag=$tag] run say $tag"
		echo "data get entity @e[tag=$tag,limit=1] Health"
	done
	sleep 2
	echo stop
} | ./gradlew --no-daemon --max-workers=2 "$@" :neoforge:runServer 2>&1 | tee "$log"

health=$(grep -oE 'has the following entity data: [0-9.]+f' "$log" | grep -oE '[0-9.]+f' | paste -sd ' ')
if [[ $health != '6.0f 8.0f 10.0f' ]]; then
	echo "Expected health 6.0f 8.0f 10.0f (hit, resistant to it, immune to poison), got: $health"
	exit 1
fi
echo 'NeoForge damage and resistances work.'
