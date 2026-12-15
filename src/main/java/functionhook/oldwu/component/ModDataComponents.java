package functionhook.oldwu.component;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;

import functionhook.oldwu.Old_Wu_java;

/**
 * 老吴模组的物品数据组件。
 */
public final class ModDataComponents {
	/**
	 * 手机音频正在播放的客户端视觉标记。
	 *
	 * <p>只做网络同步、不带持久化 codec：退出存档或重载资源后不会残留附魔光效。
	 * 真正能播放多久由服务端的 {@code PhoneAudioPlayback} 状态机决定。
	 */
	public static final DataComponentType<Boolean> PHONE_PLAYING = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Old_Wu_java.id("phone_playing"),
		DataComponentType.<Boolean>builder()
			.networkSynchronized(ByteBufCodecs.BOOL)
			.build()
	);

	private ModDataComponents() {
	}

	public static void initialize() {
		// 触发静态字段注册。
	}
}
