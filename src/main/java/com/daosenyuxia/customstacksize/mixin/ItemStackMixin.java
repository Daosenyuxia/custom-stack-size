package com.daosenyuxia.customstacksize.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.daosenyuxia.customstacksize.StackSizeOverrides;

import net.minecraft.world.item.ItemStack;

/**
 * Frozen oversized stacks (a rule was removed or lowered below their count)
 * must never merge with anything, otherwise players could re-stack them back
 * to a size vanilla then destroys again
 *
 * <p>被冻结的超量堆叠（规则已被删除，或被调低到低于其当前数量）
 * 绝不能与任何物品合并，否则玩家就能把它们重新堆叠到原版随后又会销毁的数量</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

	@Inject(method = "isStackable", at = @At("HEAD"), cancellable = true)
	private void customstacksize$freezeOversizedStacks(CallbackInfoReturnable<Boolean> cir) {
		ItemStack self = (ItemStack) (Object) this;
		if (StackSizeOverrides.isFrozenOversized(self.getItem(), self.getCount())) {
			cir.setReturnValue(false);
		}
	}
}
