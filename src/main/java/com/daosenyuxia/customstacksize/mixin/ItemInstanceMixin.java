package com.daosenyuxia.customstacksize.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.daosenyuxia.customstacksize.StackSizeOverrides;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemInstance;

/**
 * Primary override point. Since 26.x {@link ItemStack#getMaxStackSize()} lives
 * as a default method on the {@link ItemInstance} interface, so targeting the
 * interface catches every stackability query that goes through an ItemStack
 * <p>
 * Mixins targeting an interface must themselves be interfaces; the injected
 * handler therefore has to be a default method
 *
 * <p>主要的覆盖点。从 26.x 起 {@link ItemStack#getMaxStackSize()} 以
 * {@link ItemInstance} 接口上默认方法的形式存在，因此直接以该接口为目标，
 * 就能捕获所有经由 ItemStack 进行的堆叠性查询</p>
 *
 * <p>以接口为目标的 Mixin 自身也必须是接口，因此注入的处理方法
 * 必须写成 default 方法</p>
 */
@Mixin(ItemInstance.class)
public interface ItemInstanceMixin {

	@Inject(method = "getMaxStackSize", at = @At("HEAD"), cancellable = true)
	default void customstacksize$overrideMaxStackSize(CallbackInfoReturnable<Integer> cir) {
		if (((Object) this) instanceof ItemStack self) {
			int effective = StackSizeOverrides.effectiveMax(self.getItem(), self.getCount());
			if (effective != -1) {
				cir.setReturnValue(effective);
			}
		}
	}
}
