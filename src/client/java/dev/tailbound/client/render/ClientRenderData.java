package dev.tailbound.client.render;

import dev.tailbound.PlayerFurData;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

public final class ClientRenderData {
	public static final RenderStateDataKey<FurExtras> KEY = RenderStateDataKey.create(() -> "tailbound:fur");

	private ClientRenderData() {
	}

	private record HurtTrack(int prevHurtTime, int lastHurtTick) {
	}

	private static final Map<Integer, HurtTrack> HURT = new HashMap<>();

	public record FurExtras(PlayerFurData data, boolean airborne, boolean wet, boolean angry,
	                        double vx, double vy, double vz) {
		public static final FurExtras EMPTY = new FurExtras(PlayerFurData.DEFAULT, false, false, false,
				0.0, 0.0, 0.0);
	}

	/**
	 * True for ~1 second after the player takes damage (20 ticks from the hit).
	 * Client-side only state, rebuilt from the vanilla hurtTime counter on the entity.
	 */
	public static boolean isAngry(Player player) {
		if (HURT.size() > 512) {
			HURT.clear();
		}
		int id = player.getId();
		HurtTrack track = HURT.get(id);
		int prev = track == null ? 0 : track.prevHurtTime();
		int last = track == null ? -1000 : track.lastHurtTick();
		if (player.hurtTime > prev) {
			last = player.tickCount;
		}
		HURT.put(id, new HurtTrack(player.hurtTime, last));
		return player.hurtTime > 0 || player.tickCount - last <= 20;
	}
}
