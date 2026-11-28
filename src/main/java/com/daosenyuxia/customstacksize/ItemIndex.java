package com.daosenyuxia.customstacksize;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * A lazily-built lookup of every registered item keyed by its id string
 * ({@code "minecraft:diamond"} style). Built once after the registry fills and
 * shared between runtime resolution and the config screen suggestions
 * <p>
 * Also provides a lazily-built {@code id -> localized display name} index used
 * by the config screen for name-based search and two-column suggestion rows
 * The cache rebuilds automatically when the game language changes
 *
 * <p>按 id 字符串（{@code "minecraft:diamond"} 形式）建立的全部已注册物品
 * 惰性查找表。在注册表填充完成后构建一次，供运行时解析
 * 与配置界面的候选建议共用</p>
 * <p>此外还提供一个惰性构建的 {@code id -> 本地化显示名} 索引，
 * 供配置界面做基于名称的搜索和双列候选行
 * 当游戏语言变化时，该缓存会自动重建</p>
 */
public final class ItemIndex {
	/**
	 * Translation key whose resolved text acts as a language-change probe
	 * <p>其解析结果被用作语言变更探测的翻译键</p>
	 */
	private static final String LANGUAGE_PROBE_KEY = "item.minecraft.diamond";
	private static final String NO_LOCALIZED_NAME = "NULL";

	private static volatile Map<String, Item> byId;
	private static volatile List<String> sortedIds;
	private static volatile Map<String, String> displayNames;
	private static volatile String displayNamesLanguageProbe;
	/**
	 * Registry size when the id index was built; a change means mods registered more items
	 * <p>构建 id 索引时的注册表大小；该值变化说明模组注册了更多物品</p>
	 */
	private static volatile int builtItemCount = -1;
	/**
	 * Bumped whenever the id index is rebuilt (mods finish registering, reloads, ...)
	 * <p>每当 id 索引重建时递增（模组注册完成、重载等）</p>
	 */
	private static volatile int generation;

	private ItemIndex() {}

	public static boolean isRegistryAvailable() {
		try {
			return BuiltInRegistries.ITEM.size() > 0;
		} catch (RuntimeException notReady) {
			return false;
		}
	}

	public static int generation() {
		return generation;
	}

	/**
	 * Builds/refreshes the id index. Fabric entrypoints run in an arbitrary
	 * order, so another mod may register items after our initializer already
	 * touched the registry. Comparing the registry size makes the index rebuild
	 * itself once those items appear, which is what makes third-party items
	 * configurable
	 *
	 * <p>构建/刷新 id 索引。Fabric 入口点的执行顺序是任意的，
	 * 因此其他模组可能在我的初始化器已经访问过注册表之后才注册物品
	 * 通过比较注册表大小，索引会在这些物品出现后自动重建，
	 * 这正是第三方物品也能被配置的原因</p>
	 */
	public static Map<String, Item> byName() {
		Map<String, Item> m = byId;
		int count = itemCount();
		if (m != null && count == builtItemCount) {
			return m;
		}
		synchronized (ItemIndex.class) {
			count = itemCount();
			if (byId == null || count != builtItemCount) {
				HashMap<String, Item> build = new HashMap<>();
				BuiltInRegistries.ITEM.forEach(item -> {
					Identifier id = BuiltInRegistries.ITEM.getKey(item);
					if (id != null) {
						build.put(id.toString(), item);
					}
				});
				byId = m = Collections.unmodifiableMap(build);
				builtItemCount = count;
				// Invalidate everything derived from the old id set
				// 让所有由旧 id 集合派生出的缓存失效
				sortedIds = null;
				displayNames = null;
				displayNamesLanguageProbe = null;
				generation++;
			} else {
				m = byId;
			}
		}
		return m;
	}

	private static int itemCount() {
		try {
			return BuiltInRegistries.ITEM.size();
		} catch (RuntimeException notReady) {
			return -1;
		}
	}

	/**
	 * Alphabetically sorted ids, cached, safe for suggestion matching
	 * <p>按字母顺序排序的 id 列表，已缓存，可安全用于候选匹配</p>
	 */
	public static List<String> sortedNames() {
		List<String> l = sortedIds;
		if (l == null) {
			// refresh if mods registered more items
			// 如果模组注册了更多物品，就先刷新缓存
			byName();
			l = sortedIds;
			if (l == null) {
				l = new ArrayList<>(byName().keySet());
				Collections.sort(l);
				sortedIds = l = Collections.unmodifiableList(l);
			}
		}
		return l;
	}

	/**
	 * Localized display name of an item id. Falls back to the raw id while the
	 * registry is unavailable; untranslated items resolve to {@code "NULL"}
	 *
	 * <p>某个物品 id 的本地化显示名。注册表不可用时会回退为原始 id；
	 * 未翻译的物品会解析为 {@code "NULL"}</p>
	 */
	public static String displayNameOf(String rawId) {
		Item item = resolve(rawId);
		if (item == null) {
			return rawId;
		}
		return localizedItemName(item);
	}

	private static String localizedItemName(Item item) {
		String key = item.getDescriptionId();
		String translated = Component.translatable(key).getString();
		if (translated == null || translated.isBlank() || translated.equals(key)) {
			return NO_LOCALIZED_NAME;
		}
		return translated;
	}

	/**
	 * Cached {@code id -> localized name} map for every registered item,
	 * rebuilt whenever the active language changes (cheap string probe)
	 *
	 * <p>每个已注册物品的 {@code id -> 本地化名称} 缓存映射，
	 * 当前语言发生变化时会重建（通过开销很低的字符串探测判断）</p>
	 */
	public static Map<String, String> displayNames() {
		String probe = Component.translatable(LANGUAGE_PROBE_KEY).getString();
		Map<String, String> m = displayNames;
		if (m == null || !probe.equals(displayNamesLanguageProbe)) {
			synchronized (ItemIndex.class) {
				HashMap<String, String> build = new HashMap<>();
				byName().forEach((id, item) -> build.put(id, localizedItemName(item)));
				displayNames = m = Collections.unmodifiableMap(build);
				displayNamesLanguageProbe = probe;
			}
		}
		return m;
	}

	/**
	 * True when the item has a localized name in the current language
	 * <p>当该物品在当前语言下有本地化名称时为 true</p>
	 */
	public static boolean hasLocalizedName(String id) {
		String name = displayNames().get(id);
		return name != null && !NO_LOCALIZED_NAME.equals(name);
	}

	/**
	 * Resolves user/file input like {@code "minecraft:totem_of_undying"}. Null when unknown or malformed
	 * <p>解析形如 {@code "minecraft:totem_of_undying"} 的用户输入或文件输入
	 * 未知或格式非法时返回 null</p>
	 */
	public static Item resolve(String rawId) {
		String normalized = ConfigStore.normalizeId(rawId);
		if (normalized == null) {
			return null;
		}
		return byName().get(normalized);
	}
}
