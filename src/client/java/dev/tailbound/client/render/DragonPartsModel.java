package dev.tailbound.client.render;

import com.google.gson.Gson;
import dev.tailbound.Tailbound;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads assets/tailbound/geometry/dragon.json (converted from the Blockbench model). */
public final class DragonPartsModel {
	private static final Gson GSON = new Gson();
	private static Map<String, Group> groups;

	private DragonPartsModel() {
	}

	public record Cube(String name, String material, float[] from, float[] to) {
	}

	public static final class Group {
		public String id;
		public String attach;
		public float[] pivot;
		public List<Cube> cubes = new ArrayList<>();
		public final Map<String, ModelPart> parts = new LinkedHashMap<>();
	}

	/** Group id (horns, snout, tail, wing_left, wing_right) -> geometry. */
	public static Map<String, Group> groups() {
		if (groups == null) {
			groups = load();
		}
		return groups;
	}

	private static Map<String, Group> load() {
		Map<String, Group> result = new LinkedHashMap<>();
		try (InputStream in = DragonPartsModel.class.getResourceAsStream("/assets/tailbound/geometry/dragon.json")) {
			if (in == null) {
				Tailbound.LOGGER.error("Missing dragon geometry resource");
				return result;
			}
			Geometry geometry = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Geometry.class);
			for (Group g : geometry.groups) {
				Map<String, List<Cube>> byMaterial = new LinkedHashMap<>();
				for (Cube c : g.cubes) {
					byMaterial.computeIfAbsent(c.material, k -> new ArrayList<>()).add(c);
				}
				for (Map.Entry<String, List<Cube>> e : byMaterial.entrySet()) {
					g.parts.put(e.getKey(), bake(e.getValue()));
				}
				result.put(g.id, g);
			}
		} catch (Exception e) {
			Tailbound.LOGGER.error("Failed to load dragon geometry", e);
		}
		return result;
	}

	private static ModelPart bake(List<Cube> cubes) {
		CubeListBuilder builder = CubeListBuilder.create().texOffs(0, 0);
		for (Cube c : cubes) {
			float x = c.from[0];
			float y = c.from[1];
			float z = c.from[2];
			float w = c.to[0] - c.from[0];
			float h = c.to[1] - c.from[1];
			float d = c.to[2] - c.from[2];
			builder.addBox(x, y, z, w, h, d);
		}
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("main", builder, PartPose.ZERO);
		ModelPart root = mesh.getRoot().bake(64, 64);
		return root.getChild("main");
	}

	private static final class Geometry {
		List<Group> groups = new ArrayList<>();
	}
}
