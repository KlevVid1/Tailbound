package dev.tailbound.client.render;

import com.google.gson.Gson;
import dev.tailbound.Tailbound;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads species accessory geometry from assets/tailbound/geometry/&lt;species&gt;.json
 * (converted from the Blockbench models in model/).
 */
public final class SpeciesPartsModel {
	private static final Gson GSON = new Gson();
	private static final Map<String, Map<String, Group>> CACHE = new LinkedHashMap<>();

	private SpeciesPartsModel() {
	}

	public record Cube(String name, String material, float[] from, float[] to) {
	}

	public static final class Group {
		public String id;
		public String attach;
		public float[] pivot;
		/** Optional base rotation (vanilla Euler ZYX, radians); null means unrotated. */
		public float[] rotation;
		public List<Cube> cubes = new ArrayList<>();
	}

	/** Group id (horns, ears, snout, tail_*, wing_*) -> geometry. */
	public static Map<String, Group> groups(String speciesId) {
		return CACHE.computeIfAbsent(speciesId, SpeciesPartsModel::load);
	}

	private static Map<String, Group> load(String speciesId) {
		Map<String, Group> result = new LinkedHashMap<>();
		String resource = "/assets/tailbound/geometry/" + speciesId + ".json";
		try (InputStream in = SpeciesPartsModel.class.getResourceAsStream(resource)) {
			if (in == null) {
				Tailbound.LOGGER.error("Missing geometry resource {}", resource);
				return result;
			}
			Geometry geometry = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Geometry.class);
			if (geometry != null && geometry.groups != null) {
				for (Group g : geometry.groups) {
					result.put(g.id, g);
				}
			}
		} catch (Exception e) {
			Tailbound.LOGGER.error("Failed to load geometry {}", resource, e);
		}
		return result;
	}

	private static final class Geometry {
		List<Group> groups = new ArrayList<>();
	}
}
