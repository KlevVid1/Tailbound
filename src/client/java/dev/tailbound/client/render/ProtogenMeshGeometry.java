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
 * Loads the protogen triangle mesh (head + tail) extracted from the source
 * glTF model. Groups mirror the box-geometry layout (visor_head / ear_left /
 * ear_right on the head, tail_1..tail_4 chain on the body); each triangle
 * carries material zone + atlas UVs.
 */
public final class ProtogenMeshGeometry {
	private static final Gson GSON = new Gson();
	private static List<Group> CACHE;

	private ProtogenMeshGeometry() {
	}

	public static final class Tri {
		public float[][] v;
		public float[] n;
		public float[][] uv;
		public String zone;
	}

	public static final class Group {
		public String id;
		public String attach;
		public float[] pivot;
		public List<Tri> triangles = new ArrayList<>();
		private Map<String, List<Tri>> byZone;

		public Map<String, List<Tri>> byZone() {
			if (byZone == null) {
				byZone = new LinkedHashMap<>();
				for (Tri t : triangles) {
					byZone.computeIfAbsent(t.zone, z -> new ArrayList<>()).add(t);
				}
			}
			return byZone;
		}
	}

	private static final class MeshFile {
		List<Group> groups = new ArrayList<>();
	}

	public static List<Group> groups() {
		if (CACHE != null) {
			return CACHE;
		}
		List<Group> result = new ArrayList<>();
		String resource = "/assets/tailbound/geometry/protogen_mesh.json";
		try (InputStream in = ProtogenMeshGeometry.class.getResourceAsStream(resource)) {
			if (in == null) {
				Tailbound.LOGGER.error("Missing mesh resource {}", resource);
			} else {
				MeshFile mesh = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), MeshFile.class);
				if (mesh != null && mesh.groups != null) {
					result = mesh.groups;
				}
			}
		} catch (Exception e) {
			Tailbound.LOGGER.error("Failed to load mesh {}", resource, e);
		}
		CACHE = result;
		return result;
	}
}
