package functionhook.oldwu.audio;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import functionhook.oldwu.component.ModDataComponents;
import functionhook.oldwu.item.ModItems;
import functionhook.oldwu.network.PhoneNetworking;
import functionhook.oldwu.sound.ModSounds;

/**
 * 老吴牌手机音频播放状态。
 *
 * <p>服务端按音频实际时长维护每个玩家的播放会话：开始时以较低音量播放电话音版本，
 * 给背包里的手机打上仅网络同步的附魔光效标记，并告知客户端进入“正在播放音频”状态；
 * 倒计时结束时移除光效并通知客户端恢复空闲。
 */
public final class PhoneAudioPlayback {
	/** 手机音频音量：明显小于常规 1.0 音效，但保证电话音仍可听清。 */
	public static final float PHONE_VOLUME = 0.6F;

	private static final Map<UUID, Session> ACTIVE = new HashMap<>();

	private PhoneAudioPlayback() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(PhoneAudioPlayback::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (ACTIVE.remove(handler.player.getUUID()) != null) {
				setPhoneGlint(handler.player, false);
			}
		});
	}

	/**
	 * 尝试开始播放。正在播放时不会叠放第二段音频，而是把当前状态重发给请求者。
	 *
	 * @return 是否真正开始了一段新播放
	 */
	public static boolean start(ServerPlayer player, ServerLevel level, int soundIndex) {
		if (soundIndex < 0
			|| soundIndex >= ModSounds.LAOWU_PHONE_SERIES.length
			|| soundIndex >= ModSounds.LAOWU_PHONE_DURATION_TICKS.length) {
			return false;
		}
		UUID playerId = player.getUUID();
		Session existing = ACTIVE.get(playerId);
		if (existing != null) {
			PhoneNetworking.sendPlaybackState(player, true, existing.soundIndex);
			return false;
		}

		level.playSound(null, player, ModSounds.LAOWU_PHONE_SERIES[soundIndex],
			SoundSource.PLAYERS, PHONE_VOLUME, 1.0F);
		int durationTicks = ModSounds.LAOWU_PHONE_DURATION_TICKS[soundIndex];
		ACTIVE.put(playerId, new Session(soundIndex, durationTicks));
		setPhoneGlint(player, true);
		PhoneNetworking.sendPlaybackState(player, true, soundIndex);
		return true;
	}

	/** 重新同步当前状态（打开界面/请求快照时调用）。 */
	public static void sendCurrentState(ServerPlayer player) {
		Session session = ACTIVE.get(player.getUUID());
		PhoneNetworking.sendPlaybackState(player, session != null, session == null ? -1 : session.soundIndex);
	}

	private static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		var iterator = ACTIVE.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Session> entry = iterator.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				iterator.remove();
				continue;
			}
			Session session = entry.getValue();
			if (--session.remainingTicks <= 0) {
				iterator.remove();
				setPhoneGlint(player, false);
				PhoneNetworking.sendPlaybackState(player, false, -1);
			}
		}
	}

	private static void setPhoneGlint(ServerPlayer player, boolean playing) {
		boolean changed = false;
		var inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.is(ModItems.LAOWU_PHONE)) {
				continue;
			}
			if (playing) {
				if (!Boolean.TRUE.equals(stack.get(ModDataComponents.PHONE_PLAYING))) {
					stack.set(ModDataComponents.PHONE_PLAYING, Boolean.TRUE);
					changed = true;
				}
			} else if (stack.has(ModDataComponents.PHONE_PLAYING)) {
				stack.remove(ModDataComponents.PHONE_PLAYING);
				changed = true;
			}
		}
		if (changed) {
			player.containerMenu.broadcastChanges();
			if (player.containerMenu != player.inventoryMenu) {
				player.inventoryMenu.broadcastChanges();
			}
		}
	}

	private static final class Session {
		private final int soundIndex;
		private int remainingTicks;

		private Session(int soundIndex, int remainingTicks) {
			this.soundIndex = soundIndex;
			this.remainingTicks = remainingTicks;
		}
	}
}
