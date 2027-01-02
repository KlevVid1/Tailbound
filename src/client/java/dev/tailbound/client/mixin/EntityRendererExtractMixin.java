package dev.tailbound.client.mixin;

import dev.tailbound.PlayerFurData;
import dev.tailbound.Tailbound;
import dev.tailbound.client.render.ClientRenderData;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copies synced species data and motion from the player entity into the render state. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererExtractMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void tailbound$extractFur(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (entity instanceof Player player) {
			PlayerFurData data = player.getAttachedOrElse(Tailbound.FUR_DATA, PlayerFurData.DEFAULT);
			Vec3 v = player.getDeltaMovement();
			((FabricRenderState) state).setData(ClientRenderData.KEY,
					new ClientRenderData.FurExtras(data, !player.onGround(), player.isInWaterOrRain(),
							ClientRenderData.isAngry(player), v.x, v.y, v.z));
		}
	}
}
