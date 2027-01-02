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
import java.util.List;
import java.util.Map;

/**
 * Renders species accessories through the vanilla render-state pipeline:
 * one EntityModel per material passed to SubmitNodeCollector#submitModel.
 * Each species has its own geometry and material set (dragon: scale/horn/membrane/dark,
 * fox: fur/cream/tip/dark, protogen: fur/light/plate/screen/glow).
 */
public class SpeciesPartsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final int SCREEN_COLOR = 0x12151E;

	private static final Map<String, List<String>> MATERIALS = Map.of(
			Species.DRAGON.id(), List.of("scale", "horn", "membrane", "dark"),
			Species.FOX.id(), List.of("fur", "cream", "tip", "dark"),
			Species.PROTOGEN.id(), List.of("fur", "light", "plate", "screen", "glow")
	);

	/** Species id -> material -> model. */
	private final Map<String, Map<String, SpeciesAccessoryModel>> models = new LinkedHashMap<>();

	public SpeciesPartsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
		PlayerModel parentModel = getParentModel();
		for (Species species : Species.values()) {
			List<String> materials = MATERIALS.get(species.id());
			if (materials == null) {
				continue;
			}
			Map<String, SpeciesAccessoryModel> byMaterial = new LinkedHashMap<>();
			for (String material : materials) {
				byMaterial.put(material, new SpeciesAccessoryModel(parentModel, species.id(), material));
			}
			models.put(species.id(), byMaterial);
		}
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float limbSwing, float limbSwingAmount) {
		ClientRenderData.FurExtras extras = ((FabricRenderState) state)
				.getDataOrDefault(ClientRenderData.KEY, ClientRenderData.FurExtras.EMPTY);
		PlayerFurData data = extras.data();
		Map<String, SpeciesAccessoryModel> byMaterial = models.get(data.species());
		if (byMaterial == null || state.isInvisible) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
		for (Map.Entry<String, SpeciesAccessoryModel> e : byMaterial.entrySet()) {
			int rgb = colorFor(data.species(), e.getKey(), data);
			collector.submitModel(e.getValue(), state, pose,
					SpeciesTextures.renderType(e.getKey(), rgb), light, overlay, state.outlineColor);
		}
	}

	private static int colorFor(String speciesId, String material, PlayerFurData data) {
		if (Species.DRAGON.id().equals(speciesId)) {
			return switch (material) {
				case "scale" -> data.primary();
				case "horn" -> data.secondary();
				case "membrane" -> data.accent();
				case "dark" -> derivedDark(data.primary());
				default -> data.primary();
			};
		}
		if (Species.FOX.id().equals(speciesId)) {
			return switch (material) {
				case "fur" -> data.primary();
				case "cream" -> data.secondary();
				case "tip" -> data.accent();
				case "dark" -> derivedDark(data.primary());
				default -> data.primary();
			};
		}
		if (Species.PROTOGEN.id().equals(speciesId)) {
			return switch (material) {
				case "fur" -> data.primary();
				case "light" -> data.secondary();
				case "plate" -> data.accent();
				case "glow" -> data.glow();
				case "screen" -> SCREEN_COLOR;
				default -> data.primary();
			};
		}
		return data.primary();
	}

	/** Very dark, slightly tinted recess derived from the main color - near black, not pure black. */
	private static int derivedDark(int primary) {
		int r = Math.min(255, (int) (((primary >> 16) & 0xFF) * 0.26F) + 12);
		int g = Math.min(255, (int) (((primary >> 8) & 0xFF) * 0.22F) + 10);
		int b = Math.min(255, (int) ((primary & 0xFF) * 0.26F) + 12);
		return (r << 16) | (g << 8) | b;
	}
}
