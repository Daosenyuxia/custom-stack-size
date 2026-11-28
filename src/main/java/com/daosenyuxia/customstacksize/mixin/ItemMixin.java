package com.daosenyuxia.customstacksize.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.daosenyuxia.customstacksize.StackSizeOverrides;

import net.minecraft.world.item.Item;

/**
 * Secondary override point for queries aimed at an Item's default stack size
 * <p>辅助覆盖点，用于直接针对某个 Item 默认堆叠上限的查询</p>
 */
@Mixin(Item.class)
public abstract class ItemMixin {

	@Inject(method = "getDefaultMaxStackSize", at = @At("HEAD"), cancellable = true)
	private void customstacksize$overrideDefaultMaxStackSize(CallbackInfoReturnable<Integer> cir) {
		Integer override = StackSizeOverrides.overrideOrNull(this);
		if (override != null) {
			cir.setReturnValue(override);
		}
	}
}
