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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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
	private static final Identifier PROTOGEN_ARMOR = Tailbound.id("protogen_armor");
	private static final Identifier PROTOGEN_SPEED = Tailbound.id("protogen_speed");
	private static final Identifier PROTOGEN_REACH_ENTITY = Tailbound.id("protogen_reach_entity");
	private static final Identifier PROTOGEN_REACH_BLOCK = Tailbound.id("protogen_reach_block");
	private static final Identifier PROTOGEN_WET_EXTRA = Tailbound.id("protogen_wet_extra");
	private static final Identifier WET_FUR = Tailbound.id("wet_fur");

	/** Ticks of remaining wetness per player (so the slowdown lingers after leaving water/rain). */
	private static final Map<UUID, Integer> WET_TICKS = new HashMap<>();
	private static final int WET_DURATION = 100;

	/** Players currently carrying our own infinite night-vision effect (fox/protogen, for clean removal). */
	private static final Set<UUID> NIGHT_VISION_PLAYERS = new HashSet<>();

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
		boolean protogen = cfg.perksEnabled && species == Species.PROTOGEN;

		// Dragon: heavy, sturdy and slow; wings and fire resistance live below.
		updateModifier(player, Attributes.MOVEMENT_SPEED, DRAGON_SPEED, dragon,
				-0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		updateModifier(player, Attributes.KNOCKBACK_RESISTANCE, DRAGON_KNOCKBACK, dragon,
				0.5, AttributeModifier.Operation.ADD_VALUE);

		// Fox: fast, nimble and fragile; night vision is a single infinite ambient effect.
		updateModifier(player, Attributes.MOVEMENT_SPEED, FOX_SPEED, fox,
				0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		updateModifier(player, Attributes.MAX_HEALTH, FOX_HEALTH, fox,
				-2.0, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.SAFE_FALL_DISTANCE, FOX_SAFE_FALL, fox,
				1.5, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, FOX_FALL_DAMAGE, fox,
				-0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		if (fox && player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
		// Protogen: cybernetic plating, nanite repair and visor HUD.
		updateModifier(player, Attributes.ARMOR, PROTOGEN_ARMOR, protogen,
				3.0, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.MOVEMENT_SPEED, PROTOGEN_SPEED, protogen,
				-0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		updateModifier(player, Attributes.ENTITY_INTERACTION_RANGE, PROTOGEN_REACH_ENTITY, protogen,
				0.5, AttributeModifier.Operation.ADD_VALUE);
		updateModifier(player, Attributes.BLOCK_INTERACTION_RANGE, PROTOGEN_REACH_BLOCK, protogen,
				0.5, AttributeModifier.Operation.ADD_VALUE);
		if (protogen && player.tickCount % 80 == 0 && player.getFoodData().getFoodLevel() >= 14
				&& player.getHealth() < player.getMaxHealth()) {
			// Nanites: half a heart every 4 seconds while not too hungry.
			player.heal(1.0F);
		}
		applyNightVision(player, fox || protogen);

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
		// Protogen electronics also dislike water: another -10% while wet (total -20%).
		updateModifier(player, Attributes.MOVEMENT_SPEED, PROTOGEN_WET_EXTRA, wet > 0 && protogen && cfg.wetFurEnabled,
				-0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/**
	 * Racial night vision (fox, protogen): one infinite, ambient, hidden effect instead of a short
	 * effect refreshed every tick. Reapplying a 10-tick effect each tick caused visible flicker.
	 * The effect is only added/removed on state changes, so no per-tick packets are sent.
	 */
	private static void applyNightVision(ServerPlayer player, boolean active) {
		UUID uuid = player.getUUID();
		MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
		if (!active) {
			if (NIGHT_VISION_PLAYERS.remove(uuid) && isRacialNightVision(current)) {
				player.removeEffect(MobEffects.NIGHT_VISION);
			}
			return;
		}
		if (current == null || (isRacialNightVision(current) && !current.isInfiniteDuration())) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,
					MobEffectInstance.INFINITE_DURATION, 0, true, false, false));
			NIGHT_VISION_PLAYERS.add(uuid);
		} else if (isRacialNightVision(current)) {
			// Already infinite (ours) - leave it alone, do not re-add or send packets.
			NIGHT_VISION_PLAYERS.add(uuid);
		}
		// If the player has their own visible/finite night vision, leave it untouched;
		// the racial infinite effect is added once it expires.
	}

	/** Our ambient, hidden, level-0 night vision (also matches the old short leftover from 0.2.0 builds). */
	private static boolean isRacialNightVision(MobEffectInstance effect) {
		return effect != null && effect.isAmbient() && !effect.isVisible() && effect.getAmplifier() == 0;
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
