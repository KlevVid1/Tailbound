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

/** Generates tinted 64x64 blocky textures for species materials at runtime. */
public final class SpeciesTextures {
	private static final Map<String, RenderType> CACHE = new HashMap<>();

	private SpeciesTextures() {
	}

	public static RenderType renderType(String material, int rgb) {
		int color = rgb & 0xFFFFFF;
		String key = material + "_" + String.format("%06x", color);
		return CACHE.computeIfAbsent(key, k -> {
			Identifier texture = createTexture(key, material, color);
			// The visor glow is rendered full-bright so the LEDs stay readable in the dark.
			return "glow".equals(material) ? RenderTypes.entityTranslucentEmissive(texture) : RenderTypes.entityCutout(texture);
		});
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
			case "horn" -> {
				int band = (y % 4 == 0) ? 6 : (y % 4 == 3 ? -8 : 0);
				int ridge = (x % 8 == 0) ? -4 : 0;
				yield 236 + band + ridge;
			}
			case "membrane" -> {
				int vein = ((x + y) % 8 == 0) ? -16 : (((x - y + 64) % 8 == 0) ? -12 : 0);
				int highlight = ((x % 8 == 4) && (y % 8 == 4)) ? 5 : 0;
				yield 228 + vein + highlight;
			}
			case "fur" -> {
				// clean 4x4 fur tuft grid with a soft highlight and a slightly darker bottom edge
				int cell = (((x / 4) + (y / 4)) & 1) == 0 ? 234 : 226;
				int cx = x % 4;
				int cy = y % 4;
				int value = cell;
				if (cy == 3) {
					value -= 7;
				}
				if (cx == 0 && cy == 0) {
					value += 5;
				} else if (cx == 1 && cy == 1) {
					value += 2;
				}
				yield value;
			}
			case "cream" -> {
				// lighter markings: softer tufts, subtle horizontal strokes
				int cell = (((x / 4) + (y / 4)) & 1) == 0 ? 236 : 231;
				int stroke = (y % 6 == 0) ? -6 : ((y % 6 == 3) ? 3 : 0);
				int value = cell + stroke;
				if (x % 4 == 3) {
					value -= 4;
				}
				yield value;
			}
			case "tip" -> {
				// dark markings: compact fur pattern for ear tips and socks
				int cell = (((x / 3) + (y / 3)) & 1) == 0 ? 226 : 218;
				int stroke = ((x + y) % 6 == 0) ? -6 : 0;
				yield cell + stroke;
			}
			case "light" -> {
				// light fur: soft tufts with horizontal strokes
				int cell = (((x / 4) + (y / 4)) & 1) == 0 ? 236 : 231;
				int stroke = (y % 6 == 0) ? -6 : ((y % 6 == 3) ? 3 : 0);
				int value = cell + stroke;
				if (x % 4 == 3) {
					value -= 4;
				}
				yield value;
			}
			case "plate" -> {
				// brushed metal panels: seams every 8 px and fine vertical brushing
				int seam = (y % 8 == 0) ? -16 : ((x % 16 == 0) ? -10 : 0);
				int brushed = ((x + y * 3) % 5 == 0) ? 5 : 0;
				yield 228 + seam + brushed;
			}
			case "screen" -> {
				// dark glossy visor glass with faint scanlines and a pixel grid
				int scan = (y % 2 == 0) ? -10 : 0;
				int grid = (x % 8 == 0) ? -6 : 0;
				yield 248 + scan + grid;
			}
			case "glow" -> {
				// LED matrix: bright cells separated by a slightly darker grid
				int grid = (x % 4 == 0 || y % 4 == 0) ? -22 : 0;
				int core = (x % 4 == 2 && y % 4 == 2) ? 6 : 0;
				yield Math.min(255, 250 + grid + core);
			}
			case "dark" -> 196 + (((x + y) % 5 == 0) ? 8 : 0) - ((y % 16 == 0) ? 10 : 0);
			default -> {
				// dragon scales: clean 4x4 scale grid with a soft highlight and shaded bottom/right edges
				int cell = (((x / 4) + (y / 4)) & 1) == 0 ? 232 : 222;
				int cx = x % 4;
				int cy = y % 4;
				int value = cell;
				if (cx == 3 || cy == 3) {
					value -= 10;
				}
				if (cx == 0 && cy == 0) {
					value += 8;
				} else if (cx == 1 && cy == 1) {
					value += 4;
				}
				yield value;
			}
		};
	}
}
