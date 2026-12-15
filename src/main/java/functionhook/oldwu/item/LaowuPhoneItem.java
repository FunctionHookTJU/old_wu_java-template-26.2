package functionhook.oldwu.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import functionhook.oldwu.component.ModDataComponents;

/**
 * 老吴牌手机。右键打开手机界面（由客户端入口的 UseItemCallback 完成），
 * 音频播放/拱火与自定义猫属性均通过界面里的按钮触发。
 */
public class LaowuPhoneItem extends Item {
	public LaowuPhoneItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		// 界面由客户端打开；这里返回 SUCCESS 避免右击继续穿透到方块或副手逻辑。
		return InteractionResult.SUCCESS;
	}

	/**
	 * 手机音频播放期间显示原版附魔光效；网络同步的临时组件会随播放结束移除。
	 */
	@Override
	public boolean isFoil(ItemStack stack) {
		return Boolean.TRUE.equals(stack.get(ModDataComponents.PHONE_PLAYING)) || super.isFoil(stack);
	}
}
