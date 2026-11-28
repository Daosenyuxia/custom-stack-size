package com.daosenyuxia.customstacksize;

import java.util.Map;

import net.minecraft.world.item.Item;

/**
 * Runtime bridge queried by injected code. Keeps a resolved
 * {@code Item -> stack size} map published atomically so gameplay queries never
 * see a partially-built map
 *
 * <p>When a rule is removed or lowered, already-existing oversized stacks must
 * not be destroyed by vanilla validation (they would vanish on toss/save)
 * Such stacks are "frozen": {@link #effectiveMax} reports a limit large enough
 * to hold the current count so validation passes, while
 * {@link #isFrozenOversized} lets {@code isStackable()} refuse any merging,
 * so frozen stacks stay at their current size forever
 *
 * <p>供注入代码查询的运行时桥接层。它以原子方式发布一份已解析的
 * {@code Item -> 堆叠数量} 映射，使游戏过程中的查询永远不会
 * 看到构建到一半的映射</p>
 *
 * <p>当某条规则被删除或被调低时，已经存在的超量堆叠不能被原版校验销毁
 * （否则它们会在丢弃/存档时消失）。这类堆叠会被“冻结”：
 * {@link #effectiveMax} 会返回一个足以容纳当前数量的上限，使校验通过；
 * 同时 {@link #isFrozenOversized} 让 {@code isStackable()} 拒绝任何合并，
 * 于是被冻结的堆叠会一直保持当前数量</p>
 */
public final class StackSizeOverrides {
	private static volatile Map<Item, Integer> resolved = Map.of();
	private static volatile Map<String, Integer> raw = Map.of();
	private static volatile boolean stale = true;
	/**
	 * ItemIndex generation the resolved map was built from
	 * <p>构建该已解析映射时所依据的 ItemIndex generation（代号）</p>
	 */
	private static volatile int resolvedGeneration = -1;

	private StackSizeOverrides() {}

	public static void replaceAll(Map<String, Integer> rules) {
		raw = Map.copyOf(rules);
		stale = true;
		resolveNow();
	}

	/**
	 * Resolution needs the item registry. Mod init runs after vanilla bootstrap,
	 * but other mods may register items later; retry whenever ItemIndex reports
	 * a new generation so third-party items resolve correctly
	 *
	 * <p>解析需要物品注册表。模组初始化在原版引导之后运行，
	 * 但其他模组可能更晚才注册物品；每当 ItemIndex 报告新的 generation 时就重试，
	 * 这样第三方物品也能被正确解析</p>
	 */
	private static synchronized void resolveNow() {
		if (!ItemIndex.isRegistryAvailable()) {
			// keep the stale flag so we retry once registries fill
			// 保留 stale 标志，以便注册表填充后再次重试
			return;
		}
		// let ItemIndex absorb items registered after mod init
		// 让 ItemIndex 吸收在模组初始化之后注册的物品
		ItemIndex.byName();
		int generation = ItemIndex.generation();
		if (!stale && generation == resolvedGeneration) {
			return;
		}
		java.util.Map<Item, Integer> resolvedMap = new java.util.HashMap<>();
		raw.forEach((id, count) -> {
			Item item = ItemIndex.resolve(id);
			if (item != null) {
				resolvedMap.put(item, ConfigStore.clamp(count));
			}
		});
		resolved = Map.copyOf(resolvedMap);
		resolvedGeneration = generation;
		stale = false;
	}

	/**
	 * Called from injected code on the hot path - must never throw
	 * <p>由注入代码在热路径上调用 —— 绝不能抛出异常</p>
	 */
	public static Integer overrideOrNull(Object possibleItem) {
		// picks up items registered later by other mods
		// 获取其他模组之后注册的物品
		ItemIndex.byName();
		if (stale || ItemIndex.generation() != resolvedGeneration) {
			resolveNow();
		}
		Map<Item, Integer> map = resolved;
		if (map.isEmpty()) {
			return null;
		}
		try {
			return map.get(possibleItem);
		} catch (ClassCastException wrongType) {
			return null;
		}
	}

	/**
	 * The limit {@code getMaxStackSize()} should report for this stack
	 * Returns -1 when no override is active and the count is legal, so vanilla
	 * logic can run untouched; otherwise returns the configured limit, or a
	 * frozen limit large enough to keep an oversized stack valid
	 *
	 * <p>该堆叠的 {@code getMaxStackSize()} 应当返回的上限
	 * 当没有任何覆盖规则生效且数量合法时返回 -1，以便原版逻辑按原样执行；
	 * 否则返回配置的上限，或返回一个足以让超量堆叠保持合法的冻结上限</p>
	 */
	public static int effectiveMax(Item item, int count) {
		Integer override = overrideOrNull(item);
		int limit = override != null ? override : item.getDefaultMaxStackSize();
		if (count > limit) {
			return Math.min(count, ConfigStore.MAX_COUNT);
		}
		return override != null ? override : -1;
	}

	/**
	 * True when this stack exceeds its effective limit and must never merge
	 * <p>当该堆叠超出实际生效的上限、且绝不能参与合并时为 true</p>
	 */
	public static boolean isFrozenOversized(Item item, int count) {
		Integer override = overrideOrNull(item);
		int limit = override != null ? override : item.getDefaultMaxStackSize();
		return count > limit;
	}
}
