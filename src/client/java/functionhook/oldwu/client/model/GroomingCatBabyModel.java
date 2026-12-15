package functionhook.oldwu.client.model;

import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.animal.feline.BabyCatModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;

import functionhook.oldwu.cat.CatState;
import functionhook.oldwu.client.animation.CatAnimations;
import functionhook.oldwu.client.render.CatStateCarrier;

/**
 * 幼猫舔毛状态：使用原版幼猫体型（32×32 幼猫贴图），叠加 GROOMING_BABY 动画。
 */
public class GroomingCatBabyModel extends BabyCatModel {
	private final KeyframeAnimation grooming;

	public GroomingCatBabyModel(ModelPart root) {
		super(root);
		this.grooming = CatAnimations.GROOMING_BABY.bake(root);
	}

	@Override
	public void setupAnim(CatRenderState state) {
		super.setupAnim(state);
		if (state instanceof CatStateCarrier carrier
			&& carrier.oldwu_getStateId() == CatState.GROOMING.ordinal()) {
			long time = (long) (state.ageInTicks * 50.0F);
			this.grooming.apply(time, 1.0F);
		}
	}
}
