package dev.tailbound;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;

/** Joke "bald ape surcharge": humans pay 10% more at villagers. */
public final class VillagerTax {
	private VillagerTax() {
	}

	public static void applyTax(Villager villager, Player player) {
		TailboundConfig cfg = Tailbound.config();
		if (!cfg.jokesEnabled || player == null) {
			return;
		}
		if (!Species.HUMAN.id().equals(Tailbound.dataOf(player).species())) {
			return;
		}
		for (MerchantOffer offer : villager.getOffers()) {
			int base = offer.getCostA().getCount();
			if (base <= 0) {
				continue;
			}
			int tax = Math.max(1, (int) Math.round(base * 0.10));
			offer.addToSpecialPriceDiff(tax);
		}
	}
}
