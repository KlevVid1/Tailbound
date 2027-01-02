package dev.tailbound.mixin;

import dev.tailbound.Species;
import dev.tailbound.Tailbound;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Protogen fuel: food restores 15% less nutrition and saturation (rounding nutrition up,
 * never below 1). Runs on the server-side consumption path only, where FoodData matters.
 */
@Mixin(FoodProperties.class)
public abstract class FoodPropertiesMixin {
	@Redirect(method = "onConsume", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
	private void tailbound$protogenFood(FoodData foodData, FoodProperties food, Level level,
	                                    LivingEntity entity, ItemStack stack, Consumable consumable) {
		if (entity instanceof Player player && Tailbound.config().perksEnabled
				&& Species.PROTOGEN.id().equals(Tailbound.dataOf(player).species())) {
			int nutrition = Math.max(1, Math.round(food.nutrition() * 0.85F));
			foodData.eat(new FoodProperties(nutrition, food.saturation() * 0.85F, food.canAlwaysEat()));
		} else {
			foodData.eat(food);
		}
	}
}
