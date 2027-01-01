package dev.tailbound;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Furry -> human bite: exactly 0.5 heart (1.0 damage) and it goes through
 * armor and protection enchantments (via the tailbound:bite damage type).
 */
public final class BiteHandler {
	private static final Map<UUID, Long> NEXT_BITE = new HashMap<>();
	private static final double REACH = 3.0;
	private static final float BITE_DAMAGE = 1.0F;

	private BiteHandler() {
	}

	public static void tryBite(ServerPlayer attacker) {
		TailboundConfig cfg = Tailbound.config();
		if (!cfg.biteEnabled || !cfg.jokesEnabled) {
			return;
		}
		if (attacker.isSpectator()) {
			return;
		}
		PlayerFurData attackerData = Tailbound.dataOf(attacker);
		if (!attackerData.isFurry()) {
			return;
		}
		ServerLevel level = attacker.level();
		long now = level.getGameTime();
		long next = NEXT_BITE.getOrDefault(attacker.getUUID(), 0L);
		if (now < next) {
			long remaining = (next - now) / 20L + 1L;
			attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.cooldown", remaining));
			return;
		}

		ServerPlayer target = findTarget(attacker, level);
		if (target == null) {
			attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.no_target"));
			return;
		}

		DamageSource source = cfg.racialDamageBypassesArmor
				? bypassSource(level, attacker)
				: level.damageSources().playerAttack(attacker);
		boolean hurt = target.hurtServer(level, source, BITE_DAMAGE);
		if (hurt) {
			NEXT_BITE.put(attacker.getUUID(), now + Math.max(1, cfg.biteCooldownSeconds) * 20L);
			String attackerSpecies = Component.translatable("tailbound.species." + attackerData.species()).getString();
			attacker.sendSystemMessage(Component.translatable("message.tailbound.bite.success", target.getDisplayName()));
			target.sendSystemMessage(Component.translatable("message.tailbound.bite.hit", attackerSpecies));
		}
	}

	private static ServerPlayer findTarget(ServerPlayer attacker, ServerLevel level) {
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
			Vec3 to = candidate.getEyePosition().subtract(eye).normalize();
			if (look.dot(to) < 0.5) {
				continue;
			}
			if (distSq < bestDist) {
				bestDist = distSq;
				best = candidate;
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
