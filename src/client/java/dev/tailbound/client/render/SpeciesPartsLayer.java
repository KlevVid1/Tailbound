package dev.tailbound.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tailbound.PlayerFurData;
import dev.tailbound.Species;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Quaternionf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders species accessories through the vanilla render-state pipeline:
 * one EntityModel per material passed to SubmitNodeCollector#submitModel.
 * Each species has its own geometry and material set (dragon: scale/horn/membrane/dark,
 * fox: fur/cream/tip/dark). The protogen uses an imported triangle mesh with
 * zone-tinted atlas textures instead (see {@link #submitProtogenMesh}).
 */
public class SpeciesPartsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final int SCREEN_COLOR = 0x12151E;

	private static final Map<String, List<String>> MATERIALS = Map.of(
			Species.DRAGON.id(), List.of("scale", "horn", "membrane", "dark"),
			Species.FOX.id(), List.of("fur", "cream", "tip", "dark")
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
		if (Species.PROTOGEN.id().equals(data.species())) {
			if (!state.isInvisible) {
				submitProtogenMesh(pose, collector, light, state, extras, data);
			}
			return;
		}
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


	// ------------------------------------------------------------------ protogen mesh

	/**
	 * Protogen head/tail are imported triangle meshes (from the source glTF model).
	 * We replay the same pivots/rotations the box pipeline uses: head/body base
	 * pose copied from the parent player model, ear twitch, tail spring physics,
	 * then submit each zone's triangles with its tinted atlas texture.
	 */
	private void submitProtogenMesh(PoseStack pose, SubmitNodeCollector collector, int light,
	                                AvatarRenderState state, ClientRenderData.FurExtras extras, PlayerFurData data) {
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
		PlayerModel parent = getParentModel();
		float age = state.ageInTicks;

		if (data.hasPart(Species.Part.VISOR)) {
			pose.pushPose();
			pose.rotate(new Quaternionf().rotationZYX(parent.head.zRot, parent.head.yRot, parent.head.xRot));
			for (ProtogenMeshGeometry.Group group : ProtogenMeshGeometry.groups()) {
				if (!"head".equals(group.attach)) {
					continue;
				}
				pose.pushPose();
				pose.translate(group.pivot[0] / 16.0F + data.offsets().x(Species.Part.VISOR) / 16.0F,
						group.pivot[1] / 16.0F + data.offsets().y(Species.Part.VISOR) / 16.0F,
						group.pivot[2] / 16.0F + data.offsets().z(Species.Part.VISOR) / 16.0F);
				if ("ear_left".equals(group.id)) {
					float twitch = (float) Math.sin(age * 0.15 + 0.4) * 0.035F + (state.isCrouching ? 0.05F : 0.0F);
					pose.rotate(new Quaternionf().rotationZYX(twitch, 0.0F, 0.0F));
				} else if ("ear_right".equals(group.id)) {
					float twitch = -(float) Math.sin(age * 0.17 + 1.7) * 0.035F - (state.isCrouching ? 0.05F : 0.0F);
					pose.rotate(new Quaternionf().rotationZYX(twitch, 0.0F, 0.0F));
				}
				pose.scale(data.scales().factor(Species.Part.VISOR, 0),
						data.scales().factor(Species.Part.VISOR, 1),
						data.scales().factor(Species.Part.VISOR, 2));
				submitTriangles(pose, collector, group, light, overlay, data);
				pose.popPose();
			}
			pose.popPose();
		}

		if (data.hasPart(Species.Part.TAIL)) {
			double[][] tail = TailPhysics.angles(state.id, Species.PROTOGEN.id(), state, extras);
			pose.pushPose();
			pose.rotate(new Quaternionf().rotationZYX(parent.body.zRot, parent.body.yRot, parent.body.xRot));
			int idx = 0;
			for (ProtogenMeshGeometry.Group group : ProtogenMeshGeometry.groups()) {
				if (!group.id.startsWith("tail_")) {
					continue;
				}
				float ox = idx == 0 ? data.offsets().x(Species.Part.TAIL) / 16.0F : 0.0F;
				float oy = idx == 0 ? data.offsets().y(Species.Part.TAIL) / 16.0F : 0.0F;
				float oz = idx == 0 ? data.offsets().z(Species.Part.TAIL) / 16.0F : 0.0F;
				pose.translate(group.pivot[0] / 16.0F + ox, group.pivot[1] / 16.0F + oy, group.pivot[2] / 16.0F + oz);
				pose.rotate(new Quaternionf().rotationZYX(0.0F, (float) tail[0][idx], (float) tail[1][idx]));
				if (idx == 0) {
					pose.scale(data.scales().factor(Species.Part.TAIL, 0),
							data.scales().factor(Species.Part.TAIL, 1),
							data.scales().factor(Species.Part.TAIL, 2));
				}
				submitTriangles(pose, collector, group, light, overlay, data);
				idx++;
			}
			pose.popPose();
		}
	}

	private static void submitTriangles(PoseStack pose, SubmitNodeCollector collector,
	                                    ProtogenMeshGeometry.Group group, int light, int overlay,
	                                    PlayerFurData data) {
		for (Map.Entry<String, List<ProtogenMeshGeometry.Tri>> entry : group.byZone().entrySet()) {
			ProtogenTextures.Zone zone = ProtogenTextures.Zone.byName(entry.getKey());
			int tint = switch (zone) {
				case FUR -> data.primary();
				case LIGHT -> data.secondary();
				case PLATE -> data.accent();
				case GLOW -> data.glow();
				// Painted visor: LED pixels are tinted by the glow slot.
				case FACE, SIDES -> data.glow();
			};
			List<ProtogenMeshGeometry.Tri> tris = entry.getValue();
			RenderType base = ProtogenTextures.renderType(zone, tint, false);
			collector.submitCustomGeometry(pose, base, (poseLast, consumer) ->
					emitTriangles(consumer, poseLast, tris, light, overlay));
			if (zone == ProtogenTextures.Zone.FACE || zone == ProtogenTextures.Zone.SIDES) {
				RenderType lights = ProtogenTextures.renderType(zone, tint, true);
				collector.submitCustomGeometry(pose, lights, (poseLast, consumer) ->
						emitTriangles(consumer, poseLast, tris, light, overlay));
			}
		}
	}

	private static void emitTriangles(VertexConsumer consumer, PoseStack.Pose pose,
	                                  List<ProtogenMeshGeometry.Tri> tris, int light, int overlay) {
		int ou = overlay & 0xFFFF;
		int ov = (overlay >> 16) & 0xFFFF;
		int lu = light & 0xFFFF;
		int lv = (light >> 16) & 0xFFFF;
		for (ProtogenMeshGeometry.Tri tri : tris) {
			// glTF triangles came in with the opposite winding in model space;
			// emit them reversed so backface culling keeps the outside faces.
			for (int i = 2; i >= 0; i--) {
				float[] v = tri.v[i];
				float[] uv = tri.uv[i];
				consumer.addVertex(pose, v[0] / 16.0F, v[1] / 16.0F, v[2] / 16.0F);
				consumer.setColor(255, 255, 255, 255);
				consumer.setUv(uv[0], uv[1]);
				consumer.setUv1(ou, ov);
				consumer.setUv2(lu, lv);
				consumer.setNormal(pose, tri.n[0], tri.n[1], tri.n[2]);
			}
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
