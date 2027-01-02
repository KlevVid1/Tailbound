package dev.tailbound.mixin;

import dev.tailbound.Species;
import dev.tailbound.Tailbound;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Dragon fire resistance: halves incoming fire damage regardless of armor.
 * Targets Player.actuallyHurt because Player overrides LivingEntity.actuallyHurt,
 * so a mixin on LivingEntity would never run for players.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@ModifyVariable(method = "actuallyHurt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)V",
			at = @At("HEAD"), argsOnly = true)
	private float tailbound$dragonFireResistance(float amount, ServerLevel level, DamageSource source) {
		if (amount > 0.0F && source.is(DamageTypeTags.IS_FIRE)
				&& (Object) this instanceof ServerPlayer player
				&& Tailbound.config().perksEnabled
				&& Species.DRAGON.id().equals(Tailbound.dataOf(player).species())) {
			return amount * 0.5F;
		}
		return amount;
	}


}
