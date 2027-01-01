package dev.tailbound;

import dev.tailbound.net.BitePayload;
import dev.tailbound.net.FurUpdatePayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Tailbound implements ModInitializer {
	public static final String MOD_ID = "tailbound";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final AttachmentType<PlayerFurData> FUR_DATA = AttachmentRegistry.<PlayerFurData>builder()
			.persistent(PlayerFurData.CODEC)
			.initializer(() -> PlayerFurData.DEFAULT)
			.copyOnDeath()
			.syncWith(PlayerFurData.STREAM_CODEC, AttachmentSyncPredicate.all())
			.buildAndRegister(id("fur_data"));

	private static TailboundConfig config = new TailboundConfig();

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	public static TailboundConfig config() {
		return config;
	}

	public static void reloadConfig() {
		config = TailboundConfig.load();
	}

	public static PlayerFurData dataOf(Player player) {
		return player.getAttachedOrElse(FUR_DATA, PlayerFurData.DEFAULT);
	}

	public static void setData(Player player, PlayerFurData data) {
		player.setAttached(FUR_DATA, data.sanitized());
	}

	/**
	 * Applies an update coming from the client. The species can only be set while
	 * the player has not chosen one yet; once chosen it is locked forever.
	 * Parts and colors can always be changed for the chosen species.
	 */
	private static void applyClientUpdate(ServerPlayer player, PlayerFurData incoming) {
		PlayerFurData current = dataOf(player);
		PlayerFurData next = incoming.sanitized();
		if (!Species.isChosen(current.species())) {
			if (Species.isChosen(next.species())) {
				player.setAttached(FUR_DATA, next);
			}
			return;
		}
		if (current.species().equals(next.species())) {
			player.setAttached(FUR_DATA, next);
		}
		// a different species once chosen is silently rejected
	}

	@Override
	public void onInitialize() {
		config = TailboundConfig.load();

		PayloadTypeRegistry.serverboundPlay().register(FurUpdatePayload.TYPE, FurUpdatePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BitePayload.TYPE, BitePayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(FurUpdatePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> applyClientUpdate(player, payload.data()));
		});
		ServerPlayNetworking.registerGlobalReceiver(BitePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> BiteHandler.tryBite(player));
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				TailboundCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(PerkHandler::onEndServerTick);

		LOGGER.info("Tailbound loaded: dragon first, humans beware of the bite.");
	}
}
