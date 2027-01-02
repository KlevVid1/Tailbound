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
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One species accessory model for a single material (e.g. scale / horn / membrane
 * for the dragon, fur / cream / tip for the fox). Rendered through the same
 * render-state pipeline as vanilla layers (CapeLayer / Deadmau5EarsLayer):
 * SubmitNodeCollector#submitModel calls setupAnim at draw time with this
 * entity's own render state. The head/body pose is derived from that state
 * exactly like HumanoidModel does (never from the shared PlayerModel, which
 * would hold another player's pose by then), and wings, ears and the 4-joint
 * physics-driven tail chain are animated on top.
 */
public class SpeciesAccessoryModel extends EntityModel<AvatarRenderState> {
	/** Optional FirstPerson-mod state flags (mixins add these methods at runtime). */
	private static final Method IS_CAMERA_ENTITY = findStateMethod("isCameraEntity");
	private static final Method HIDE_BODY = findStateMethod("hideBody");

	private final String speciesId;
	private final ModelPart head;
	private final ModelPart body;
	private final Map<String, ModelPart> groups = new LinkedHashMap<>();
	private final Map<String, float[]> pivots = new LinkedHashMap<>();
	private final Map<String, float[]> rotations = new LinkedHashMap<>();
	private final boolean hasWings;
	private final boolean hasEars;

	public SpeciesAccessoryModel(String speciesId, String material) {
		this(speciesId, build(speciesId, material));
	}

	private SpeciesAccessoryModel(String speciesId, Built built) {
		super(built.root, RenderTypes::entityCutout);
		this.speciesId = speciesId;
		this.head = built.head;
		this.body = built.body;
		this.groups.putAll(built.groups);
		this.pivots.putAll(built.pivots);
		this.rotations.putAll(built.rotations);
		this.hasWings = built.groups.keySet().stream().anyMatch(id -> id.startsWith("wing_"));
		this.hasEars = built.groups.keySet().stream().anyMatch(id -> id.equals("ears") || id.startsWith("ear_"));
	}

	private record Built(ModelPart root, ModelPart head, ModelPart body,
	                    Map<String, ModelPart> groups, Map<String, float[]> pivots,
	                    Map<String, float[]> rotations) {
	}

	private static final float[] NO_ROTATION = {0.0F, 0.0F, 0.0F};

	private static Built build(String speciesId, String material) {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition headDef = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
		PartDefinition bodyDef = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
		Map<String, PartDefinition> defs = new LinkedHashMap<>();
		Map<String, float[]> rotations = new LinkedHashMap<>();

		for (SpeciesPartsModel.Group g : SpeciesPartsModel.groups(speciesId).values()) {
			CubeListBuilder builder = CubeListBuilder.create().texOffs(0, 0);
			for (SpeciesPartsModel.Cube c : g.cubes) {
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
			float rx = axis(g.rotation, 0);
			float ry = axis(g.rotation, 1);
			float rz = axis(g.rotation, 2);
			rotations.put(g.id, new float[]{rx, ry, rz});
			defs.put(g.id, target.addOrReplaceChild(g.id, builder,
					PartPose.offsetAndRotation(px, py, pz, rx, ry, rz)));
		}

		ModelPart rootPart = mesh.getRoot().bake(64, 64);
		ModelPart head = rootPart.getChild("head");
		ModelPart body = rootPart.getChild("body");
		Map<String, ModelPart> groups = new LinkedHashMap<>();
		Map<String, float[]> pivots = new LinkedHashMap<>();
		for (SpeciesPartsModel.Group g : SpeciesPartsModel.groups(speciesId).values()) {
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
		return new Built(rootPart, head, body, groups, pivots, rotations);
	}

	private static float axis(float[] pivot, int i) {
		return pivot != null && pivot.length == 3 ? pivot[i] : 0.0F;
	}

	private static Species.Part partOf(String groupId) {
		if (groupId.startsWith("tail")) {
			return Species.Part.TAIL;
		}
		if (groupId.startsWith("visor")) {
			return Species.Part.VISOR;
		}
		return switch (groupId) {
			case "horns" -> Species.Part.HORNS;
			case "ears" -> Species.Part.EARS;
			case "snout" -> Species.Part.SNOUT;
			case "wing_left", "wing_right" -> Species.Part.WINGS;
			case "ear_left", "ear_right" -> Species.Part.VISOR;
			default -> null;
		};
	}

	private static int tailIndex(String groupId) {
		// tail_1 .. tail_4 -> 0 .. 3
		char c = groupId.charAt(groupId.length() - 1);
		return Mth.clamp(c - '1', 0, TailPhysics.SEGMENTS - 1);
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		// Reset all parts to their baked pose first (Model.setupAnim does this in vanilla).
		super.setupAnim(state);
		applyBodyPose(state);

		ClientRenderData.FurExtras extras = ((FabricRenderState) state)
				.getDataOrDefault(ClientRenderData.KEY, ClientRenderData.FurExtras.EMPTY);
		PlayerFurData data = extras.data();
		Species species = Species.byId(data.species());
		float age = state.ageInTicks;
		float fold = 0.0F;
		float sweep = 0.0F;
		if (hasWings) {
			float[] wing = WingAnimator.angles(state.id, state, extras);
			fold = wing[0];
			sweep = wing[1];
		}
		double[][] tail = TailPhysics.angles(state.id, speciesId, state, extras);

		for (Map.Entry<String, ModelPart> e : groups.entrySet()) {
			String id = e.getKey();
			ModelPart part = e.getValue();
			Species.Part sp = partOf(id);
			boolean visible = sp != null && speciesId.equals(data.species()) && species.hasPart(sp)
					&& data.hasPart(sp);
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
			float[] base = rotations.getOrDefault(id, NO_ROTATION);
			part.xRot = base[0];
			part.yRot = base[1];
			part.zRot = base[2];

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
			} else if (hasEars && "ears".equals(id)) {
				// subtle idle twitch + ears pinned back slightly while sneaking
				part.zRot = base[2] + (float) Math.sin(age * 0.16) * 0.035F + (state.isCrouching ? 0.06F : 0.0F);
			}
		}
	}

	/**
	 * Head and body transforms from this entity's own render state, mirroring
	 * HumanoidModel#setupAnim (head pitch/yaw, crouch offsets, swimming head tilt).
	 */
	private void applyBodyPose(AvatarRenderState state) {
		float headX = state.xRot * Mth.DEG_TO_RAD;
		float headY = state.yRot * Mth.DEG_TO_RAD;
		if (state.isFallFlying) {
			headX = -0.7853982F; // -PI/4 while elytra flying
		} else if (state.swimAmount > 0.0F) {
			headX = Mth.rotLerpRad(state.swimAmount, headX, -0.7853982F);
		}
		head.x = 0.0F;
		head.y = state.isCrouching ? 4.2F : 0.0F;
		head.z = 0.0F;
		head.xRot = headX;
		head.yRot = headY;
		head.zRot = 0.0F;
		head.xScale = 1.0F;
		head.yScale = 1.0F;
		head.zScale = 1.0F;

		body.x = 0.0F;
		body.y = state.isCrouching ? 3.2F : 0.0F;
		body.z = 0.0F;
		body.xRot = state.isCrouching ? 0.5F : 0.0F;
		body.yRot = 0.0F;
		body.zRot = 0.0F;
		body.xScale = 1.0F;
		body.yScale = 1.0F;
		body.zScale = 1.0F;

		// FirstPerson mod: while it renders the camera entity in first person the
		// vanilla head is hidden, so hide head accessories too (they would sit
		// right in front of the camera). Its "hide body" flag (swimming) hides
		// body-attached parts as well.
		boolean cameraEntity = invokeStateFlag(IS_CAMERA_ENTITY, state);
		boolean hideBody = invokeStateFlag(HIDE_BODY, state);
		head.visible = !cameraEntity;
		body.visible = !hideBody;
	}

	private static Method findStateMethod(String name) {
		try {
			return AvatarRenderState.class.getMethod(name);
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static boolean invokeStateFlag(Method method, AvatarRenderState state) {
		if (method == null) {
			return false;
		}
		try {
			return (Boolean) method.invoke(state);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
