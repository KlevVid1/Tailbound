package dev.tailbound;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side racial perks. Everything here works on top of armor/equipment:
 * attribute modifiers and effects are never suppressed by what the player wears.
 */
public final class PerkHandler {
	private static final Identifier DRAGON_SPEED = Tailbound.id("dragon_speed");
	private static final Identifier DRAGON_KNOCKBACK = Tailbound.id("dragon_knockback");
	private static final Identifier FOX_SPEED = Tailbound.id("fox_speed");
	private static final Identifier FOX_HEALTH = Tailbound.id("fox_health");
	private static final Identifier FOX_SAFE_FALL = Tailbound.id("fox_safe_fall");
	private static final Identifier FOX_FALL_DAMAGE = Tailbound.id("fox_fall_damage");
	private static final Identifier WET_FUR = Tailbound.id("wet_fur");

	/** Ticks of remaining wetness per player (so the slowdown lingers after leaving water/rain). */
	private static final Map<UUID, Integer> WET_TICKS = new HashMap<>();
	private static final int WET_DURATION = 100;

	private PerkHandler() {
	}

	public static void onEndServerTick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			apply(player);
		}
	}

	private static void apply(ServerPlayer player) {
		TailboundConfig cfg = Tailbound.config();
		PlayerFurData data = Tailbound.dataOf(player);
		Species species = Species.byId(data.species());

		boolean dragon = cfg.perksEnabled && species == Species.DRAGON;
		boolean fox = cfg.perksEnabled && species == Species.FOX;

		// Dragon: heavy, sturdy and slow; wings and fire resistance live below.
		updateModifier(player, Attributes.MOVEMENT_SPEED, DRAGON_SPEED, dragon,
				-0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		updateModifier(player, Attributes.KNOCKBACK_RESISTANCE, DRAGON_KNOCKBACK, dragon,
				0.5, AttributeModifier.Operation.ADD_VALUE);

		// Fox: fast, nimble and fragile; night vision is refreshed every tick.
		updateModifier(player, Attributes.MOVEMENT_SPEED, FOX_SPEED, fox,
				0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		updateModifier(player, Attributes.MAX_HEALTH, FOX_HEALTH, fox,
				-2.0, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.SAFE_FALL_DISTANCE, FOX_SAFE_FALL, fox,
				1.5, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, FOX_FALL_DAMAGE, fox,
				-0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		if (fox) {
			if (player.getHealth() > player.getMaxHealth()) {
				player.setHealth(player.getMaxHealth());
			}
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 10, 0, true, false, false));
		}

		if (dragon) {
			// Wings: slow falling while airborne (not while gliding with an elytra, not in vehicles).
			if (!player.onGround() && !player.isFallFlying() && !player.isPassenger() && !player.isSpectator()) {
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, false));
			}
			// Dragons burn more energy.
			if (player.tickCount % 40 == 0) {
				player.causeFoodExhaustion(0.08F);
			}
		}

		// Wet fur: non-humans get slowed while wet; humans keep the "bald privilege".
		boolean furry = species.furry();
		UUID uuid = player.getUUID();
		int wet = WET_TICKS.getOrDefault(uuid, 0);
		if (furry && cfg.wetFurEnabled && player.isInWaterOrRain()) {
			wet = WET_DURATION;
		} else if (wet > 0) {
			wet--;
		}
		if (wet > 0) {
			WET_TICKS.put(uuid, wet);
		} else {
			WET_TICKS.remove(uuid);
		}
		updateModifier(player, Attributes.MOVEMENT_SPEED, WET_FUR, wet > 0 && furry && cfg.wetFurEnabled,
				-0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void updateModifier(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
	                                    Identifier id, boolean active, double amount, AttributeModifier.Operation op) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (active) {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
		} else if (instance.hasModifier(id)) {
			instance.removeModifier(id);
		}
	}
}
