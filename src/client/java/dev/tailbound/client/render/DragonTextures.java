package dev.tailbound.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tailbound.Tailbound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Generates tinted 64x64 blocky textures for dragon materials at runtime. */
public final class DragonTextures {
	private static final Map<String, RenderType> CACHE = new HashMap<>();

	private DragonTextures() {
	}

	public static RenderType renderType(String material, int rgb) {
		int color = rgb & 0xFFFFFF;
		String key = material + "_" + String.format("%06x", color);
		return CACHE.computeIfAbsent(key, k -> RenderTypes.entityCutout(createTexture(key, material, color)));
	}

	private static Identifier createTexture(String key, String material, int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		NativeImage image = new NativeImage(64, 64, true);
		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				int shade = shade(material, x, y); // 0..255
				int cr = r * shade / 255;
				int cg = g * shade / 255;
				int cb = b * shade / 255;
				image.setPixel(x, y, 0xFF000000 | (cr << 16) | (cg << 8) | cb);
			}
		}
		Identifier id = Tailbound.id("dynamic/" + key);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "tailbound:" + key, image));
		return id;
	}

	/** Grayscale detail pattern; the actual hue comes from the player's color. */
	private static int shade(String material, int x, int y) {
		return switch (material) {
			case "horn" -> 190 + ((y / 3 + x / 6) % 2) * 25 + detail(x, y, 7);
			case "membrane" -> {
				int vein = ((x + y) % 9 == 0 || (x - y + 64) % 11 == 0) ? -45 : 0;
				yield 205 + vein + detail(x, y, 5);
			}
			default -> { // scales
				int cell = ((x / 4) + (y / 4)) % 2 == 0 ? 200 : 175;
				boolean groove = x % 4 == 0 || y % 4 == 0;
				yield Math.max(90, cell + (groove ? -35 : 0) + detail(x, y, 9));
			}
		};
	}

	private static int detail(int x, int y, int seed) {
		return ((x * 13 + y * 7 + seed * 3) % 13) - 6;
	}
}
