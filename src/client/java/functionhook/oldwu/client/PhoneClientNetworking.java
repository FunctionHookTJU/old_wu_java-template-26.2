package functionhook.oldwu.client;

import java.util.UUID;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import functionhook.oldwu.client.screen.LaowuPhoneScreen;
import functionhook.oldwu.network.PhoneNetworking;
import functionhook.oldwu.sound.ModSounds;

/**
 * 客户端侧的“老吴牌手机”网络胶水：接收猫列表快照，发送请求。
 */
public final class PhoneClientNetworking {
	private static int playingSongIndex = -1;

	private PhoneClientNetworking() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(PhoneNetworking.SnapshotPayload.TYPE, (payload, context) ->
			context.client().execute(() -> {
				if (Minecraft.getInstance().gui.screen() instanceof LaowuPhoneScreen screen) {
					screen.onSnapshot(payload);
				}
			})
		);
		ClientPlayNetworking.registerGlobalReceiver(PhoneNetworking.PlaybackPayload.TYPE, (payload, context) ->
			context.client().execute(() -> {
				int index = payload.soundIndex();
				playingSongIndex = payload.playing() && index >= 0 && index < ModSounds.LAOWU_PHONE_SERIES.length
					? index
					: -1;
				if (Minecraft.getInstance().gui.screen() instanceof LaowuPhoneScreen screen) {
					screen.onPlaybackState(payload);
				}
			})
		);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> playingSongIndex = -1);
	}

	/** 当前客户端是否正在播放手机音频（服务端播放状态同步而来）。 */
	public static boolean isPhoneAudioPlaying() {
		return playingSongIndex >= 0;
	}

	/** 当前正在播放的曲目索引；未播放时为 -1。 */
	public static int getPlayingSongIndex() {
		return playingSongIndex;
	}

	public static void requestSnapshot() {
		ClientPlayNetworking.send(new PhoneNetworking.RequestPayload());
	}

	public static void playSong(int soundIndex) {
		ClientPlayNetworking.send(new PhoneNetworking.SongPayload(soundIndex));
	}

	public static void saveCat(UUID catId, String name, int level, int goodValue, boolean tamed, String ownerId) {
		ClientPlayNetworking.send(new PhoneNetworking.EditCatPayload(catId, name, level, goodValue, tamed, ownerId));
	}
}
