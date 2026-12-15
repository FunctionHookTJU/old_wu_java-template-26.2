package functionhook.oldwu.client;

import java.util.UUID;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import functionhook.oldwu.client.screen.LaowuPhoneScreen;
import functionhook.oldwu.network.PhoneNetworking;

/**
 * 客户端侧的“老吴牌手机”网络胶水：接收猫列表快照，发送请求。
 */
public final class PhoneClientNetworking {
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
