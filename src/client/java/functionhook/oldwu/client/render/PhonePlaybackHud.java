package functionhook.oldwu.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import functionhook.oldwu.client.PhoneClientNetworking;
import functionhook.oldwu.sound.ModSounds;

/**
 * 手机音频播放中的 HUD 提示。服务端播放状态同步到客户端后显示，
 * 音频结束（或断开连接）后自动消失。
 */
public final class PhonePlaybackHud {
	private static final int BACKGROUND_COLOR = 0xB00A1620;
	private static final int ACCENT_COLOR = 0xFFFFD166;
	private static final int TEXT_COLOR = 0xFFE6EAD9;

	private PhonePlaybackHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		int songIndex = PhoneClientNetworking.getPlayingSongIndex();
		if (songIndex < 0 || mc.player == null || mc.gui.screen() != null) {
			return;
		}

		String text = "正在播放音频：老吴音频 " + (songIndex + 1) + " / " + ModSounds.LAOWU_PHONE_SERIES.length;
		int x = 8;
		int y = 8;
		int width = mc.font.width(text) + 14;
		int height = 15;
		graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, BACKGROUND_COLOR);
		graphics.fill(x, y, x + 2, y + height, ACCENT_COLOR);
		graphics.text(mc.font, text, x + 7, y + 4, TEXT_COLOR);
	}
}
