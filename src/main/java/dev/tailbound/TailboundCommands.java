package dev.tailbound;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TailboundCommands {
	private TailboundCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("tailbound")
				.then(Commands.literal("set")
						.then(Commands.argument("species", StringArgumentType.word())
								.suggests((ctx, b) -> {
									for (Species s : Species.values()) {
										b.suggest(s.id());
									}
									return b.buildFuture();
								})
								.executes(ctx -> {
									ServerPlayer player = ctx.getSource().getPlayerOrException();
									String id = StringArgumentType.getString(ctx, "species");
									Species species = Species.byIdOrNull(id);
									if (species == null) {
										ctx.getSource().sendFailure(Component.translatable("command.tailbound.unknown_species", id));
										return 0;
									}
									PlayerFurData current = Tailbound.dataOf(player);
									if (Species.isChosen(current.species())) {
										ctx.getSource().sendFailure(Component.translatable("command.tailbound.species_locked"));
										return 0;
									}
									if (!Species.isChosen(species.id())) {
										ctx.getSource().sendFailure(Component.translatable("command.tailbound.unknown_species", id));
										return 0;
									}
									Tailbound.setData(player, current.withSpecies(species));
									ctx.getSource().sendSuccess(() -> Component.translatable("command.tailbound.set",
											Component.translatable("tailbound.species." + species.id())), true);
									return 1;
								})))
				.then(Commands.literal("part")
						.then(Commands.argument("part", StringArgumentType.word())
								.suggests((ctx, b) -> {
									for (Species.Part p : Species.Part.values()) {
										b.suggest(p.id());
									}
									return b.buildFuture();
								})
								.then(Commands.argument("on", BoolArgumentType.bool())
										.executes(ctx -> {
											ServerPlayer player = ctx.getSource().getPlayerOrException();
											String partId = StringArgumentType.getString(ctx, "part");
											Species.Part part = Species.Part.byId(partId);
											if (part == null) {
												ctx.getSource().sendFailure(Component.translatable("command.tailbound.unknown_part", partId));
												return 0;
											}
											boolean on = BoolArgumentType.getBool(ctx, "on");
											PlayerFurData data = Tailbound.dataOf(player);
											Species species = Species.byId(data.species());
											if (on && !species.hasPart(part)) {
												ctx.getSource().sendFailure(Component.translatable("command.tailbound.part_not_for_species"));
												return 0;
											}
											Tailbound.setData(player, data.withPart(part, on));
											ctx.getSource().sendSuccess(() -> Component.translatable("command.tailbound.part",
													Component.translatable("tailbound.part." + part.id()),
													Component.translatable(on ? "command.tailbound.on" : "command.tailbound.off")), false);
											return 1;
										}))))
				.then(Commands.literal("color")
						.then(Commands.argument("slot", StringArgumentType.word())
								.suggests((ctx, b) -> {
									for (Species.ColorSlot s : Species.ColorSlot.values()) {
										b.suggest(s.id());
									}
									return b.buildFuture();
								})
								.then(Commands.argument("hex", StringArgumentType.word())
										.executes(ctx -> {
											ServerPlayer player = ctx.getSource().getPlayerOrException();
											Species.ColorSlot slot = Species.ColorSlot.byId(StringArgumentType.getString(ctx, "slot"));
											if (slot == null) {
												ctx.getSource().sendFailure(Component.translatable("command.tailbound.unknown_slot"));
												return 0;
											}
											String hex = StringArgumentType.getString(ctx, "hex");
											if (hex.startsWith("#")) {
												hex = hex.substring(1);
											}
											int rgb;
											try {
												rgb = Integer.parseInt(hex, 16) & PlayerFurData.COLOR_MASK;
											} catch (NumberFormatException e) {
												ctx.getSource().sendFailure(Component.translatable("command.tailbound.bad_hex"));
												return 0;
											}
											PlayerFurData oldData = Tailbound.dataOf(player);
											Species oldSpecies = Species.byId(oldData.species());
											Tailbound.setData(player, oldData.withColor(slot, rgb));
											String color = String.format("#%06X", rgb);
											ctx.getSource().sendSuccess(() -> Component.translatable("command.tailbound.color",
													Component.translatable("tailbound.color." + oldSpecies.id() + "." + slot.id()), color), false);
											return 1;
										}))))
				.then(Commands.literal("info")
						.executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							PlayerFurData data = Tailbound.dataOf(player);
							Species species = Species.byId(data.species());
							String extra = species == Species.PROTOGEN
									? ", " + String.format("#%06X", data.glow()) : "";
							ctx.getSource().sendSuccess(() -> Component.translatable("command.tailbound.info",
									Component.translatable("tailbound.species." + species.id()),
									partsString(data),
									String.format("#%06X", data.primary()),
									String.format("#%06X", data.secondary()),
									String.format("#%06X", data.accent()) + extra), false);
							return 1;
						}))
				.then(Commands.literal("reload")
						.executes(ctx -> {
							Tailbound.reloadConfig();
							ctx.getSource().sendSuccess(() -> Component.translatable("command.tailbound.reload"), false);
							return 1;
						}))
		);
	}

	private static String partsString(PlayerFurData data) {
		StringBuilder sb = new StringBuilder();
		for (Species.Part p : Species.Part.values()) {
			if (data.hasPart(p)) {
				if (!sb.isEmpty()) {
					sb.append(", ");
				}
				sb.append(p.id());
			}
		}
		return sb.isEmpty() ? "-" : sb.toString();
	}
}
