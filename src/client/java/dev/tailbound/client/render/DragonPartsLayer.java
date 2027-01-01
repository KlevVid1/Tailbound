package dev.tailbound.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tailbound.PlayerFurData;
import dev.tailbound.Species;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders dragon accessories through the vanilla render-state pipeline:
 * one EntityModel per material passed to SubmitNodeCollector#submitModel.
 */
public class DragonPartsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private final Map<String, DragonAccessoryModel> models = new LinkedHashMap<>();

	public DragonPartsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
		PlayerModel parentModel = getParentModel();
		for (String material : new String[]{"scale", "horn", "membrane", "dark"}) {
			models.put(material, new DragonAccessoryModel(parentModel, material));
		}
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float limbSwing, float limbSwingAmount) {
		ClientRenderData.FurExtras extras = ((FabricRenderState) state)
				.getDataOrDefault(ClientRenderData.KEY, ClientRenderData.FurExtras.EMPTY);
		PlayerFurData data = extras.data();
		if (!Species.DRAGON.id().equals(data.species()) || state.isInvisible) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
		for (Map.Entry<String, DragonAccessoryModel> e : models.entrySet()) {
			int rgb = switch (e.getKey()) {
				case "scale" -> data.primary();
				case "horn" -> data.secondary();
				case "dark" -> {
					// very dark, slightly tinted recess derived from the scale color - near black, not pure black
					int p = data.primary();
					int r = Math.min(255, (int) (((p >> 16) & 0xFF) * 0.26F) + 12);
					int g = Math.min(255, (int) (((p >> 8) & 0xFF) * 0.22F) + 10);
					int b = Math.min(255, (int) ((p & 0xFF) * 0.26F) + 12);
					yield (r << 16) | (g << 8) | b;
				}
				default -> data.accent();
			};
			collector.submitModel(e.getValue(), state, pose,
					DragonTextures.renderType(e.getKey(), rgb), light, overlay, state.outlineColor);
		}
	}
}
