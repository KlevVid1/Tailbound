package dev.tailbound.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tailbound.Species;
import dev.tailbound.Tailbound;
import dev.tailbound.client.render.SpeciesPartsLayer;
import dev.tailbound.client.screen.FurScreen;
import dev.tailbound.net.BitePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

public final class TailboundClient implements ClientModInitializer {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Tailbound.id("main"));

	public static KeyMapping menuKey;
	public static KeyMapping biteKey;
	private static int ticksInWorld;

	@Override
	public void onInitializeClient() {
		menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.tailbound.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, CATEGORY));
		biteKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.tailbound.bite", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) {
				ticksInWorld = 0;
				return;
			}
			ticksInWorld++;
			applyWingFallSpeed(client.player);
			while (menuKey.consumeClick()) {
				client.setScreenAndShow(new FurScreen(Tailbound.dataOf(client.player)));
			}
			while (biteKey.consumeClick()) {
				if (ClientPlayNetworking.canSend(BitePayload.TYPE)) {
					ClientPlayNetworking.send(BitePayload.INSTANCE);
				}
			}
			// Species is chosen once, after the first join to the world:
			// wait a second for a synced attachment, then force the selection screen.
			if (client.gui.screen() == null && ticksInWorld >= 20
					&& !Species.isChosen(Tailbound.dataOf(client.player).species())) {
				client.setScreenAndShow(new FurScreen(Tailbound.dataOf(client.player)));
			}
		});

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
			if (entityType == EntityTypes.PLAYER && renderer instanceof AvatarRenderer avatar) {
				helper.register(new SpeciesPartsLayer(avatar));
			}
		});
	}

	/**
	 * Wings: keep the vanilla Slow Falling effect (no fall damage, reduced gravity)
	 * but let the dragon descend a little faster than vanilla slow falling.
	 */
	private static void applyWingFallSpeed(LocalPlayer player) {
		var cfg = Tailbound.config();
		if (!cfg.perksEnabled || !Species.DRAGON.id().equals(Tailbound.dataOf(player).species())) {
			return;
		}
		if (player.onGround() || player.onClimbable() || player.isInWater() || player.isFallFlying()
				|| player.isPassenger() || player.isSpectator() || player.getAbilities().flying) {
			return;
		}
		if (!player.hasEffect(MobEffects.SLOW_FALLING)) {
			return;
		}
		Vec3 mv = player.getDeltaMovement();
		if (mv.y < 0.0) {
			double cap = -Math.max(0.5, Math.min(3.0, cfg.dragonFallSpeed));
			if (mv.y > cap) {
				player.setDeltaMovement(mv.x, Math.max(cap, mv.y - 0.04), mv.z);
			}
		}
	}
}
