package dev.tailbound;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Simple JSON config in config/tailbound.json. */
public final class TailboundConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Enables species attribute/effect perks (dragon wings, speed, hunger...). */
	public boolean perksEnabled = true;
	/** Wet fur slowdown for non-humans. */
	public boolean wetFurEnabled = true;
	/** Joke content: bald ape surcharge, bite, messages. */
	public boolean jokesEnabled = true;
	/** Allows furries to bite humans (0.5 heart) and predators to bite animals for food. */
	public boolean biteEnabled = true;
	/** Allows predator species to bite animals and restore hunger. */
	public boolean animalBiteEnabled = true;
	/** Damage dealt to an animal per bite. */
	public double animalBiteDamage = 2.0;
	/** Hunger points restored when a predator bites an animal (1 point = half a drumstick). */
	public int animalBiteHunger = 2;
	/** Hunger points restored when a predator bites a human (slightly less than from animals). */
	public int humanBiteHunger = 1;
	/** Racial damage uses a damage type that ignores armor and enchantments. */
	public boolean racialDamageBypassesArmor = true;
	/** Seconds between bites. */
	public int biteCooldownSeconds = 10;
	/** Dragon wing fall speed cap in blocks per tick while slow falling (vanilla slow falling is ~0.49). */
	public double dragonFallSpeed = 0.7;

	public static TailboundConfig load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("tailbound.json");
		TailboundConfig config = new TailboundConfig();
		try {
			if (Files.exists(path)) {
				TailboundConfig loaded = GSON.fromJson(Files.readString(path), TailboundConfig.class);
				if (loaded != null) {
					config = loaded;
				}
			} else {
				Files.createDirectories(path.getParent());
				Files.writeString(path, GSON.toJson(config));
			}
		} catch (IOException | RuntimeException e) {
			Tailbound.LOGGER.warn("Could not read config, using defaults", e);
		}
		return config;
	}

	public void save() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("tailbound.json");
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(this));
		} catch (IOException e) {
			Tailbound.LOGGER.warn("Could not save config", e);
		}
	}
}
