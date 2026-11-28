package com.daosenyuxia.customstacksize;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Built-in defaults matching the "Stackable Items MOD" defaults, plus all
 * shulker boxes at 64
 *
 * <p>These are merged into a config file that predates {@link #VERSION} (only
 * missing keys are added, user values win) and written as the starter config
 * for fresh installs. The version marker in the JSON keeps later user deletions
 * from being re-added on every launch</p>
 *
 * <p>与 “Stackable Items MOD” 的默认值一致的内置默认规则，另外所有
 * 潜影盒都设为 64</p>
 *
 * <p>这些规则会合并进早于 {@link #VERSION} 的配置文件（只补充缺失的键，
 * 用户值优先），并作为全新安装的初始配置写入
 * JSON 中的版本标记可以避免用户后来删除的条目在每次启动时被重新加回来</p>
 */
public final class DefaultRules {
	/**
	 * Bump when the built-in default set changes so old configs get one merge
	 * <p>内置默认规则集发生变化时递增，使旧配置恰好执行一次合并</p>
	 */
	public static final int VERSION = 1;

	private static final Map<String, Integer> RULES;

	static {
		LinkedHashMap<String, Integer> r = new LinkedHashMap<>();

		// Random / single-stack items (Stackable Items MOD defaults)
		// 杂项 / 原本只堆叠 1 个的物品（Stackable Items MOD 默认值）
		r.put("minecraft:totem_of_undying", 64);
		r.put("minecraft:ender_pearl", 64);
		r.put("minecraft:egg", 64);
		r.put("minecraft:snowball", 64);
		r.put("minecraft:elytra", 16);
		r.put("minecraft:cake", 16);

		// Minecarts
		// 矿车
		r.put("minecraft:minecart", 16);
		r.put("minecraft:chest_minecart", 16);
		r.put("minecraft:furnace_minecart", 16);
		r.put("minecraft:hopper_minecart", 16);
		r.put("minecraft:tnt_minecart", 16);
		r.put("minecraft:command_block_minecart", 16);

		// Buckets
		// 桶
		r.put("minecraft:bucket", 64);
		r.put("minecraft:pufferfish_bucket", 64);
		r.put("minecraft:axolotl_bucket", 64);
		r.put("minecraft:cod_bucket", 64);
		r.put("minecraft:salmon_bucket", 64);
		r.put("minecraft:tadpole_bucket", 64);
		r.put("minecraft:tropical_fish_bucket", 64);
		r.put("minecraft:milk_bucket", 64);
		r.put("minecraft:lava_bucket", 64);
		r.put("minecraft:water_bucket", 64);
		r.put("minecraft:powder_snow_bucket", 64);

		// Horse equipment
		// 马匹装备
		r.put("minecraft:saddle", 16);
		r.put("minecraft:leather_horse_armor", 16);
		r.put("minecraft:iron_horse_armor", 16);
		r.put("minecraft:golden_horse_armor", 16);
		r.put("minecraft:diamond_horse_armor", 16);

		// Beds
		// 床
		for (String color : new String[] {
				"white", "gray", "light_gray", "black", "brown", "red", "orange", "yellow",
				"green", "lime", "cyan", "blue", "light_blue", "magenta", "pink", "purple" }) {
			r.put("minecraft:" + color + "_bed", 64);
		}

		// Banners
		// 旗帜
		for (String color : new String[] {
				"white", "gray", "light_gray", "black", "brown", "red", "orange", "yellow",
				"green", "lime", "cyan", "blue", "light_blue", "magenta", "pink", "purple" }) {
			r.put("minecraft:" + color + "_banner", 64);
		}

		// Boats and chest boats
		// 船与运输船（带箱子的船）
		for (String wood : new String[] {
				"oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
				"mangrove", "cherry", "pale_oak" }) {
			r.put("minecraft:" + wood + "_boat", 16);
			r.put("minecraft:" + wood + "_chest_boat", 16);
		}
		r.put("minecraft:bamboo_raft", 16);
		r.put("minecraft:bamboo_chest_raft", 16);

		// Potions
		// 药水
		r.put("minecraft:potion", 64);
		r.put("minecraft:lingering_potion", 64);
		r.put("minecraft:splash_potion", 64);

		// Requested: shulker boxes (plain + all 16 colors) stack to 64
		// 按需求设置：潜影盒（普通款 + 全部 16 种颜色）堆叠到 64
		r.put("minecraft:shulker_box", 64);
		for (String color : new String[] {
				"white", "gray", "light_gray", "black", "brown", "red", "orange", "yellow",
				"green", "lime", "cyan", "blue", "light_blue", "magenta", "pink", "purple" }) {
			r.put("minecraft:" + color + "_shulker_box", 64);
		}

		RULES = Collections.unmodifiableMap(r);
	}

	private DefaultRules() {}

	public static Map<String, Integer> snapshot() {
		return new LinkedHashMap<>(RULES);
	}
}
