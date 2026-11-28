package com.daosenyuxia.customstacksize.client;

import java.util.concurrent.atomic.AtomicBoolean;

import com.daosenyuxia.customstacksize.client.screen.StackSizeConfigScreen;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Client entrypoint. Currently only hosts the optional UI smoke-test:
 * set environment variable {@code CSS_UITEST=1} to auto-open the config
 * screen once the title screen appears (used to verify rendering without
 * clicking through Mod Menu)
 * <p>客户端入口点。目前只承载可选的 UI 冒烟测试：设置环境变量
 * {@code CSS_UITEST=1}，即可在标题界面出现后自动打开配置界面
 * （用于在不点击 Mod Menu 的情况下验证渲染）</p>
 */
public class CustomStackSizeModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		if (!"1".equals(System.getenv("CSS_UITEST"))) {
			return;
		}
		AtomicBoolean fired = new AtomicBoolean(false);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (fired.get() || !(minecraft.gui.screen() instanceof TitleScreen)) {
				return;
			}
			fired.set(true);
			minecraft.execute(() -> minecraft.setScreenAndShow(new StackSizeConfigScreen(null)));
		});
	}
}
