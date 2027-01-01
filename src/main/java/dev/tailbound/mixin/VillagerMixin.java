package dev.tailbound.mixin;

import dev.tailbound.VillagerTax;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Inject(method = "updateSpecialPrices", at = @At("TAIL"))
	private void tailbound$baldApeTax(Player player, CallbackInfo ci) {
		VillagerTax.applyTax((Villager) (Object) this, player);
	}
}
