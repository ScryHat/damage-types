package com.scryhat.damagetypes;

/** The game rules, which the entrypoints register. */
public final class ModGameRules {
	private ModGameRules() {
	}

	public static void register() {
		Lightning.registerGameRules();
		Poison.registerGameRules();
	}
}
