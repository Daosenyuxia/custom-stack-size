package com.daosenyuxia.customstacksize;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CustomStackSizeMod implements ModInitializer {
	public static final String MOD_ID = "customstacksize";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ConfigStore.get().loadOrCreateAndApply();
		ConfigStore.get().startWatcher();

		LOGGER.info("[CustomStackSize] {} stack size override(s) loaded (hot-reload enabled)",
				ConfigStore.get().size());

		// The self-check builds ItemStacks, whose data components bind later
		// than mod init, so it must wait for the server to finish starting
		// 自检会构造 ItemStack，而 ItemStack 的数据组件比模组初始化
		// 更晚绑定，因此必须等到服务器启动完成后才能执行
		ServerLifecycleEvents.SERVER_STARTED.register(server -> logSelfCheck());
	}

	/**
	 * Startup self-check: logs the effective stack limit for any configured
	 * item so users can instantly confirm overrides are live
	 *
	 * <p>启动自检：为每个已配置的物品记录实际生效的堆叠上限，
	 * 以便用户立刻确认覆盖规则是否已经生效</p>
	 */
	private static void logSelfCheck() {
		try {
			var current = ConfigStore.get().snapshot();
			current.forEach((id, count) -> {
				Item item = ItemIndex.resolve(id);
				if (item != null) {
					int effective = new net.minecraft.world.item.ItemStack(item).getMaxStackSize();
					if (effective == count) {
						LOGGER.info("[CustomStackSize] Self-check: {} effectively stacks to {}", id, effective);
					} else {
						LOGGER.warn("[CustomStackSize] Self-check: {} expected {} but reads {} - "
								+ "override may be masked by another mod or a newer vanilla signature",
								id, count, effective);
					}
				}
			});
		} catch (Throwable t) {
			LOGGER.warn("[CustomStackSize] Self-check failed (non-fatal): {}", t.toString());
		}
	}
}
