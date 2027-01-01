package dev.tailbound.client.render;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * Smooth wing folding/unfolding. "Openness" (0 = folded, 1 = spread) follows a
 * damped spring with a small overshoot, so wings open smoothly when falling
 * starts and fold back smoothly on landing instead of snapping in one frame.
 */
public final class WingAnimator {
	private static final float OMEGA = 11.0F; // spring frequency (rad/s)
	private static final float ZETA = 0.72F;  // damping ratio (slight overshoot)
	private static final Map<Integer, State> STATES = new HashMap<>();

	private WingAnimator() {
	}

	private static final class State {
		float open;
		float vel;
		double lastAge = Double.NaN;
	}

	/** Returns {foldDegrees, sweepDegrees} for the wings at this frame. */
	public static float[] angles(int entityId, AvatarRenderState state, ClientRenderData.FurExtras extras) {
		if (STATES.size() > 512) {
			STATES.clear();
		}
		boolean airborne = extras.airborne() || state.isFallFlying;
		State st = STATES.computeIfAbsent(entityId, k -> {
			State s = new State();
			s.open = airborne ? 1.0F : 0.0F;
			return s;
		});
		double age = state.ageInTicks;
		double dt = Double.isNaN(st.lastAge) ? 0.0 : (age - st.lastAge) / 20.0;
		st.lastAge = age;
		if (dt > 0.0005) {
			dt = Math.min(dt, 0.1);
			float target = airborne ? 1.0F : 0.0F;
			int steps = Math.max(1, (int) Math.ceil(dt / (1.0 / 120.0)));
			float h = (float) (dt / steps);
			for (int s = 0; s < steps; s++) {
				float acc = (target - st.open) * OMEGA * OMEGA - st.vel * 2.0F * ZETA * OMEGA;
				st.vel += acc * h;
				st.open += st.vel * h;
			}
			st.open = Mth.clamp(st.open, -0.15F, 1.15F);
		}

		float o = st.open;
		// folded: fold 64 deg, sweep 24 deg; spread: fold 6 deg, sweep 6 deg
		float fold = 64.0F + (6.0F - 64.0F) * o;
		float sweep = 24.0F + (6.0F - 24.0F) * o;
		// flapping only while (mostly) open
		float flutter = 6.0F * Mth.clamp(o, 0.0F, 1.0F) * Mth.sin((float) age * 0.35F);
		return new float[]{fold + flutter, sweep};
	}
}
