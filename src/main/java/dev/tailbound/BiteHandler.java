package dev.tailbound;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bite mechanic (key G):
 * - any furry -> human player: 0.5 heart (1.0 damage), bypasses armor/enchantments;
 *   predators also restore a small amount of hunger from this;
 * - predators -> animals: normal bite damage + hunger restored (more than from a human);
 * - one shared cooldown for all bites.
 */
public final class BiteHandler {
	private static final Map<UUID, Long> NEXT_BITE = new HashMap<>();
	private static final double REACH = 3.0;
	private static final float BITE_DAMAGE = 1.0F;

	private BiteHandler() {
	}

	public static void tryBite(ServerPlayer attacker) {
		TailboundConfig cfg = Tailbound.config();
		if (!cfg.biteEnabled || attacker.isSpectator()) {
			return;
		}
		PlayerFurData attackerData = Tailbound.dataOf(attacker);
		Species species = Species.byId(attackerData.species());
		boolean predator = species.predator();
		ServerLevel level = attacker.level();
		long now = level.getGameTime();
		long next = NEXT_BITE.getOrDefault(attacker.getUUID(), 0L);
		if (now < next) {
			long remaining = (next - now) / 20L + 1L;
			attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.cooldown", remaining));
			return;
		}

		// 1) humans: joke bite for furries, slightly less hunger for predators
		if (cfg.jokesEnabled && attackerData.isFurry()) {
			ServerPlayer human = findHumanTarget(attacker, level);
			if (human != null) {
				DamageSource source = cfg.racialDamageBypassesArmor
						? bypassSource(level, attacker)
						: level.damageSources().playerAttack(attacker);
				if (human.hurtServer(level, source, BITE_DAMAGE)) {
					setCooldown(attacker, now, cfg);
					int hunger = predator ? Math.max(0, cfg.humanBiteHunger) : 0;
					if (hunger > 0) {
						feed(attacker, hunger);
					}
					String attackerSpecies = Component.translatable("tailbound.species." + attackerData.species()).getString();
					if (hunger > 0) {
						attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.success.predator",
								human.getDisplayName(), hunger));
					} else {
						attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.success", human.getDisplayName()));
					}
					human.sendSystemMessage(Component.translatable("message.tailbound.bite.hit", attackerSpecies));
					return;
				}
			}
		}

		// 2) animals: predators only, restores more hunger than biting a human
		if (predator && cfg.animalBiteEnabled) {
			Animal animal = findAnimalTarget(attacker, level);
			if (animal != null) {
				boolean hurt = animal.hurtServer(level, level.damageSources().playerAttack(attacker),
						(float) Math.max(0.0, cfg.animalBiteDamage));
				if (hurt) {
					setCooldown(attacker, now, cfg);
					int hunger = Math.max(0, cfg.animalBiteHunger);
					if (hunger > 0) {
						feed(attacker, hunger);
					}
					attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.animal",
							animal.getDisplayName(), hunger));
					return;
				}
			}
		}

		attacker.sendSystemMessage(Component.translatable(predator
				? "message.tailbound.bite.no_target.predator" : "message.tailbound.bite.no_target"));
	}

	private static void setCooldown(ServerPlayer attacker, long now, TailboundConfig cfg) {
		NEXT_BITE.put(attacker.getUUID(), now + Math.max(1, cfg.biteCooldownSeconds) * 20L);
	}

	private static void feed(ServerPlayer player, int hungerPoints) {
		// 1 point = half a drumstick; small saturation bonus so it feels like a snack, not a full meal
		player.getFoodData().eat(hungerPoints, 0.15F);
	}

	private static ServerPlayer findHumanTarget(ServerPlayer attacker, ServerLevel level) {
		Vec3 eye = attacker.getEyePosition();
		Vec3 look = attacker.getLookAngle();
		ServerPlayer best = null;
		double bestDist = Double.MAX_VALUE;
		for (ServerPlayer candidate : level.getPlayers(p -> p != attacker)) {
			if (candidate.isSpectator() || candidate.isCreative()) {
				continue;
			}
			if (!Species.HUMAN.id().equals(Tailbound.dataOf(candidate).species())) {
				continue;
			}
			double distSq = candidate.distanceToSqr(attacker);
			if (distSq > REACH * REACH) {
				continue;
			}
			Vec3 to = candidate.getEyePosition().subtract(eye);
			if (to.lengthSqr() > 1.0E-6 && look.dot(to.normalize()) < 0.5) {
				continue;
			}
			if (distSq < bestDist) {
				bestDist = distSq;
				best = candidate;
			}
		}
		return best;
	}

	private static Animal findAnimalTarget(ServerPlayer attacker, ServerLevel level) {
		Vec3 eye = attacker.getEyePosition();
		Vec3 look = attacker.getLookAngle();
		Animal best = null;
		double bestDist = Double.MAX_VALUE;
		for (Animal animal : level.getEntitiesOfClass(Animal.class, attacker.getBoundingBox().inflate(REACH + 0.5), Animal::isAlive)) {
			double distSq = animal.distanceToSqr(attacker);
			if (distSq > REACH * REACH) {
				continue;
			}
			Vec3 to = animal.getBoundingBox().getCenter().subtract(eye);
			if (to.lengthSqr() > 1.0E-6 && look.dot(to.normalize()) < 0.45) {
				continue;
			}
			if (distSq < bestDist) {
				bestDist = distSq;
				best = animal;
			}
		}
		return best;
	}

	private static DamageSource bypassSource(ServerLevel level, ServerPlayer attacker) {
		Holder<DamageType> type = level.registryAccess()
				.lookupOrThrow(Registries.DAMAGE_TYPE)
				.getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, Tailbound.id("bite")));
		return new DamageSource(type, attacker);
	}
}
