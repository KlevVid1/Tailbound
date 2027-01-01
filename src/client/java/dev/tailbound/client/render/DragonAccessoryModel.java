package dev.tailbound.client.render;

import dev.tailbound.PlayerFurData;
import dev.tailbound.Species;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One dragon accessory model for a single material (scale / horn / membrane).
 * Rendered through the same render-state pipeline as vanilla layers
 * (CapeLayer / Deadmau5EarsLayer): SubmitNodeCollector#submitModel calls
 * setupAnim, which copies the head/body pose from the parent PlayerModel and
 * animates wings and the 4-joint physics-driven tail chain.
 */
public class DragonAccessoryModel extends EntityModel<AvatarRenderState> {
	private final PlayerModel parent;
	private final ModelPart head;
	private final ModelPart body;
	private final Map<String, ModelPart> groups = new LinkedHashMap<>();
	private final Map<String, float[]> pivots = new LinkedHashMap<>();

	public DragonAccessoryModel(PlayerModel parent, String material) {
		this(parent, build(material));
	}

	private DragonAccessoryModel(PlayerModel parent, Built built) {
		super(built.root, RenderTypes::entityCutout);
		this.parent = parent;
		this.head = built.head;
		this.body = built.body;
		this.groups.putAll(built.groups);
		this.pivots.putAll(built.pivots);
	}

	private record Built(ModelPart root, ModelPart head, ModelPart body,
	                    Map<String, ModelPart> groups, Map<String, float[]> pivots) {
	}

	private static Built build(String material) {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition headDef = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
		PartDefinition bodyDef = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
		Map<String, PartDefinition> defs = new LinkedHashMap<>();

		for (DragonPartsModel.Group g : DragonPartsModel.groups().values()) {
			CubeListBuilder builder = CubeListBuilder.create().texOffs(0, 0);
			for (DragonPartsModel.Cube c : g.cubes) {
				if (!material.equals(c.material())) {
					continue;
				}
				float[] from = c.from();
				float[] to = c.to();
				builder.addBox(from[0], from[1], from[2],
						to[0] - from[0], to[1] - from[1], to[2] - from[2]);
			}
			float px = axis(g.pivot, 0);
			float py = axis(g.pivot, 1);
			float pz = axis(g.pivot, 2);
			PartDefinition target;
			if ("head".equals(g.attach)) {
				target = headDef;
			} else if ("body".equals(g.attach)) {
				target = bodyDef;
			} else {
				target = defs.get(g.attach);
			}
			if (target == null) {
				target = bodyDef; // fallback, should not happen
			}
			defs.put(g.id, target.addOrReplaceChild(g.id, builder, PartPose.offset(px, py, pz)));
		}

		ModelPart rootPart = mesh.getRoot().bake(64, 64);
		ModelPart head = rootPart.getChild("head");
		ModelPart body = rootPart.getChild("body");
		Map<String, ModelPart> groups = new LinkedHashMap<>();
		Map<String, float[]> pivots = new LinkedHashMap<>();
		for (DragonPartsModel.Group g : DragonPartsModel.groups().values()) {
			ModelPart parent;
			if ("head".equals(g.attach)) {
				parent = head;
			} else if ("body".equals(g.attach)) {
				parent = body;
			} else {
				parent = groups.get(g.attach);
			}
			groups.put(g.id, parent != null ? parent.getChild(g.id) : body);
			pivots.put(g.id, new float[]{axis(g.pivot, 0), axis(g.pivot, 1), axis(g.pivot, 2)});
		}
		return new Built(rootPart, head, body, groups, pivots);
	}

	private static float axis(float[] pivot, int i) {
		return pivot != null && pivot.length == 3 ? pivot[i] : 0.0F;
	}

	private static Species.Part partOf(String groupId) {
		if (groupId.startsWith("tail")) {
			return Species.Part.TAIL;
		}
		return switch (groupId) {
			case "horns" -> Species.Part.HORNS;
			case "snout" -> Species.Part.SNOUT;
			default -> Species.Part.WINGS;
		};
	}

	private static int tailIndex(String groupId) {
		// tail_1 .. tail_4 -> 0 .. 3
		char c = groupId.charAt(groupId.length() - 1);
		return Mth.clamp(c - '1', 0, TailPhysics.SEGMENTS - 1);
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		copyPose(head, parent.head);
		copyPose(body, parent.body);

		ClientRenderData.FurExtras extras = ((FabricRenderState) state)
				.getDataOrDefault(ClientRenderData.KEY, ClientRenderData.FurExtras.EMPTY);
		PlayerFurData data = extras.data();
		float age = state.ageInTicks;
		boolean airborne = extras.airborne() || state.isFallFlying;
		float fold = airborne ? 6.0F + Mth.sin(age * 0.35F) * 6.0F : 64.0F;
		float sweep = airborne ? 6.0F : 24.0F;
		double[][] tail = TailPhysics.angles(state.id, state, extras);

		for (Map.Entry<String, ModelPart> e : groups.entrySet()) {
			String id = e.getKey();
			ModelPart part = e.getValue();
			Species.Part sp = partOf(id);
			boolean visible = Species.DRAGON.id().equals(data.species()) && data.hasPart(sp);
			part.visible = visible;
			if (!visible) {
				continue;
			}
			float[] piv = pivots.get(id);
			boolean chainChild = id.startsWith("tail_") && !id.equals("tail_1");
			if (chainChild) {
				// inherits offsets and scale from tail_1
				part.x = piv[0];
				part.y = piv[1];
				part.z = piv[2];
				part.xScale = 1.0F;
				part.yScale = 1.0F;
				part.zScale = 1.0F;
			} else {
				part.x = piv[0] + data.offsets().x(sp);
				part.y = piv[1] + data.offsets().y(sp);
				part.z = piv[2] + data.offsets().z(sp);
				part.xScale = data.scales().factor(sp, 0);
				part.yScale = data.scales().factor(sp, 1);
				part.zScale = data.scales().factor(sp, 2);
			}
			part.xRot = 0.0F;
			part.yRot = 0.0F;
			part.zRot = 0.0F;

			if (id.startsWith("tail_")) {
				int idx = tailIndex(id);
				part.yRot = (float) tail[0][idx];
				part.xRot = (float) tail[1][idx];
			} else if ("wing_left".equals(id)) {
				part.zRot = fold * Mth.DEG_TO_RAD;
				part.yRot = -sweep * Mth.DEG_TO_RAD;
			} else if ("wing_right".equals(id)) {
				part.zRot = -fold * Mth.DEG_TO_RAD;
				part.yRot = sweep * Mth.DEG_TO_RAD;
			}
		}
	}

	private static void copyPose(ModelPart to, ModelPart from) {
		to.visible = true;
		to.x = from.x;
		to.y = from.y;
		to.z = from.z;
		to.xRot = from.xRot;
		to.yRot = from.yRot;
		to.zRot = from.zRot;
		to.xScale = from.xScale;
		to.yScale = from.yScale;
		to.zScale = from.zScale;
	}
}
