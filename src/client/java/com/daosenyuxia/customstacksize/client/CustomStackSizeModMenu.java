package com.daosenyuxia.customstacksize.client;

import com.daosenyuxia.customstacksize.client.screen.StackSizeConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import org.jspecify.annotations.NonNull;

/**
 * Opens the config screen from the Mods list in-game
 * <p>从游戏内的模组列表打开配置界面</p>
 */
public class CustomStackSizeModMenu implements ModMenuApi {
	@Override
	public @NonNull ConfigScreenFactory<?> getModConfigScreenFactory() {
		return StackSizeConfigScreen::new;
	}
}
