package com.daosenyuxia.customstacksize.client.screen;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.daosenyuxia.customstacksize.ConfigStore;
import com.daosenyuxia.customstacksize.CustomStackSizeMod;
import com.daosenyuxia.customstacksize.ItemIndex;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Config screen opened from Mod Menu. Edits live in a working copy which is
 * committed (and applied hot-reload style) by "Save & Apply". The item id field
 * has a filtered suggestion popup with Tab-completion and arrow-key selection
 * <p>
 * Uses the 26.x "extract" style UI API (GuiGraphicsExtractor / input records)
 * <p>客户端配置界面，从 Mod Menu 打开。改动先保存在工作副本中，由“保存并应用”
 * 提交，并以热重载的方式生效。物品 id 输入框带有经过筛选的联想弹窗，支持 Tab 补全
 * 与方向键选择</p>
 * <p>使用 26.x 的 extract 风格 UI API（GuiGraphicsExtractor 与输入记录类型）</p>
 */
public class StackSizeConfigScreen extends Screen {
	private static final int PANEL_W_MAX = 430;
	private static final int MARGIN = 10;
	private static final int ROW_H = 21;
	private static final int FIELD_H = 18;
	private static final int COUNT_W = 42;
	private static final int ADD_W = 54;
	private static final int GAP = 6;
	private static final int SAVE_W = 116;
	private static final int CANCEL_W = 70;
	private static final int MAX_SUGGESTIONS = 40;
	/**
	 * Item texture size (GUI pixels). Rendered in the rule list and popup
	 * <p>物品纹理尺寸（GUI 像素）。用于规则列表和联想弹窗中的渲染</p>
	 */
	private static final int ICON = 16;
	/**
	 * Horizontal gap between an item icon and the text following it
	 * <p>物品图标与其后文字之间的水平间距</p>
	 */
	private static final int ICON_GAP = 5;
	/**
	 * Suggestion popup shows a 5-row viewport; ↑/↓ scrolls through the rest
	 * <p>联想弹窗显示 5 行视口，其余条目用 ↑/↓ 滚动查看</p>
	 */
	private static final int VISIBLE_SUGG_ROWS = 5;
	/**
	 * Tall enough for a name line, an id line and a 16x16 icon
	 * <p>高度足以容纳一行名称、一行 id 和一个 16x16 图标</p>
	 */
	private static final int SUGG_ROW_H = 22;
	private static final int SUGG_HINT_H = 12;
	private static final int POPUP_PAD = 4;

	// Fuzzy-match relevance tiers. A candidate's score is the sum of the best
	// per-token score, so results are ordered exact -> prefix -> word start ->
	// substring -> scattered subsequence. See scoreToken()
	// 模糊匹配的相关性等级。候选的得分是其各 token 最佳得分之和，
	// 因此结果顺序为 精确 -> 前缀 -> 词首 -> 子串 -> 分散子序列。参见 scoreToken()
	private static final int SCORE_EXACT = 2000;
	private static final int SCORE_PREFIX = 1000;
	private static final int SCORE_WORD_START = 800;
	private static final int SCORE_SUBSTRING = 600;
	private static final int SCORE_SUBSEQUENCE = 200;

	private static final int COL_PANEL_BG = 0xF013171F;
	private static final int COL_PANEL_BORDER = 0xFF48596E;
	private static final int COL_TEXT_DIM = 0xFF8A94A6;
	private static final int COL_ID = 0xFFEAEEF4;
	private static final int COL_NAME = 0xFF78838F;
	private static final int COL_COUNT = 0xFFE5B84D;
	private static final int COL_UNKNOWN = 0xFFF5B04D;
	private static final int COL_DELETE_GLYPH = 0xFFFF6B66;
	private static final int COL_ACCENT = 0xFF4C8DDA;
	private static final int COL_ROW_HOVER = 0x33556E92;
	private static final int COL_POPUP_BG = 0xFF141B24;
	private static final int COL_POPUP_SELECTED = 0xFF31517E;
	private static final int COL_OK = 0xFF7DE08A;
	private static final int COL_ERR = 0xFFFF7769;
	private static final int COL_WARN = 0xFFF5CE58;

	private final Screen parent;
	/**
	 * Working copy; committed only via "Save & Apply"
	 * <p>工作副本；仅通过“保存并应用”提交</p>
	 */
	private final TreeMap<String, Integer> workingRules;

	private EditBox idField;
	private EditBox countField;
	private Button addButton;
	private Button saveButton;
	private Button cancelButton;

	private List<String> suggestions = List.of();
	/**
	 * Lowercased display names, rebuilt only when ItemIndex rebuilds for a language change
	 * <p>转为小写的显示名称，仅当 ItemIndex 因语言切换而重建时才重新构建</p>
	 */
	private Map<String, String> cachedLowerNames;
	private Map<String, String> cachedLowerNamesSource;
	/**
	 * One reusable GUI ItemStack per id (creating them every frame would churn garbage)
	 * <p>每个 id 复用一个 GUI ItemStack（若每帧创建会产生大量垃圾对象）</p>
	 */
	/**
	 * Cached GUI stacks; static so icons survive screen re-opens and world/title transitions
	 * <p>缓存的 GUI ItemStack；使用 static 使图标在界面重开以及世界/标题界面切换后依然可用</p>
	 */
	private static final Map<String, ItemStack> ICON_STACKS = new HashMap<>();
	/**
	 * Title-screen only: minimal ITEM_MODEL stacks (components are unbound there)
	 * <p>仅用于标题界面：只带 ITEM_MODEL 的最小 ItemStack（该环境下数据组件尚未绑定）</p>
	 */
	private static final Map<String, ItemStack> MINIMAL_ICON_STACKS = new HashMap<>();
	/**
	 * Ids whose GUI model could not be rendered (bad/missing model)
	 * <p>GUI 模型无法渲染（模型损坏或缺失）的物品 id</p>
	 */
	private final Set<String> failedIcons = new HashSet<>();
	/**
	 * Suggestions hidden because the item has no localized name or no GUI model
	 * <p>因物品缺少本地化名称或 GUI 模型而被隐藏的联想条目</p>
	 */
	private final Map<String, Boolean> displayableCache = new HashMap<>();
	private Map<String, String> displayableCacheNames;
	private int suggestionSel = -1;
	/**
	 * First visible row index of the 5-row suggestion viewport
	 * <p>5 行联想视口中第一个可见行的索引</p>
	 */
	private int suggScrollStart;
	private int popupX, popupY, popupW, popupH;

	private double scrollRows;
	private boolean scrollbarDragging;
	private double scrollbarGrabOffset;
	private Component statusMessage;
	private int statusColor = COL_OK;
	private int statusTicks;
	private boolean refocusPending;
	/**
	 * Until this time (ms epoch), double-clicks must not reach the rule list
	 * The FIRST click of a double-click on a suggestion accepts it and closes
	 * the popup; without this guard the SECOND click lands on the rule row
	 * underneath and its double-click handler would load that row into the
	 * editor, overwriting the just-completed id
	 * <p>在该时间（epoch 毫秒）之前，双击事件不得传递到规则列表。在联想条目上双击时，
	 * 第一次点击会接受该条目并关闭弹窗；若没有这道防护，第二次点击会落在下面的规则行上，
	 * 该行的双击处理会把那一行载入编辑器，从而覆盖刚刚填好的 id</p>
	 */
	private long suppressRowClickUntilMs;

	// layout cache (recomputed in init)
	// 布局缓存（在 init 中重新计算）
	private int panelW;
	private int px, py, ph;
	private int editorY;
	private int listTop, listBottom;
	private int visibleRows;
	private int btnY, statusY;
	private int innerLeft, innerRight;
	private int deleteBoxX;
	private int countX, addX, saveX, cancelX;

	public StackSizeConfigScreen(Screen parent) {
		super(Component.translatable("customstacksize.title"));
		this.parent = parent;
		this.workingRules = new TreeMap<>(ConfigStore.get().snapshot());
	}

	// ------------------------------------------------------------------ setup
	// 初始化设置

	@Override
	protected void init() {
		computeLayout();

		int innerW = panelW - MARGIN * 2;
		int idW = innerW - COUNT_W - ADD_W - GAP * 2;

		idField = new EditBox(this.font, innerLeft, editorY, idW, FIELD_H,
				Component.translatable("customstacksize.field.id_hint"));
		idField.setMaxLength(128);
		idField.setHint(Component.translatable("customstacksize.field.id_hint"));
		idField.setResponder(value -> refreshSuggestions());

		countField = new EditBox(this.font, countX, editorY, COUNT_W, FIELD_H,
				Component.translatable("customstacksize.field.count_tooltip"));
		countField.setMaxLength(2);
		countField.setValue("");
		countField.setHint(Component.translatable("customstacksize.field.count_hint"));
		countField.setTooltip(Tooltip.create(Component.translatable("customstacksize.field.count_tooltip")));
		countField.setResponder(this::sanitizeCountInput);

		addButton = Button.builder(Component.translatable("customstacksize.button.add"), b -> addCurrentRule())
				.bounds(addX, editorY, ADD_W, FIELD_H)
				.tooltip(Tooltip.create(Component.translatable("customstacksize.field.count_tooltip")))
				.build();

		saveButton = Button.builder(Component.translatable("customstacksize.button.save"), b -> saveAndApply())
				.bounds(saveX, btnY, SAVE_W, FIELD_H)
				.build();
		cancelButton = Button.builder(Component.translatable("customstacksize.button.cancel"), b -> onClose())
				.bounds(cancelX, btnY, CANCEL_W, FIELD_H)
				.build();

		addRenderableWidget(idField);
		addRenderableWidget(countField);
		addRenderableWidget(addButton);
		addRenderableWidget(cancelButton);
		addRenderableWidget(saveButton);

		setInitialFocus(idField);
		refreshSuggestions();
		scrollRows = clampScroll(scrollRows);
	}

	/**
	 * Recomputes every layout field from the current {@code width}/{@code height}
	 * and repositions the existing widgets
	 *
	 * <p>Called from {@link #init()} AND at the start of the render and click
	 * paths: 26.3's resize path no longer re-runs the full screen init, so
	 * init-time geometry can go stale and hit-testing would no longer match
	 * what is drawn. Recomputing on both sides keeps clicks glued to pixels</p>
	 * <p>根据当前的 {@code width}/{@code height} 重新计算所有布局字段，并重新定位已有控件</p>
	 * <p>{@link #init()} 以及渲染和点击路径的开头都会调用它：26.3 改变窗口大小的流程
	 * 不再重新执行完整的界面初始化，因此初始化时算出的几何信息可能过时，命中测试就会与
	 * 实际绘制结果不一致。两侧都重新计算可保证点击位置始终与像素对齐</p>
	 */
	private void computeLayout() {
		panelW = Math.min(PANEL_W_MAX, this.width - MARGIN * 2);
		ph = Mth.clamp(this.height - 24, 170, 350);
		py = Math.max(4, (this.height - ph) / 2);
		px = (this.width - panelW) / 2;
		innerLeft = px + MARGIN;
		innerRight = px + panelW - MARGIN;
		deleteBoxX = innerRight - 15;

		editorY = py + 32;
		listTop = editorY + FIELD_H + 24;
		btnY = py + ph - FIELD_H - 8;
		statusY = btnY - 14;
		listBottom = statusY - 4;
		visibleRows = Math.max(1, (listBottom - listTop) / ROW_H);

		int innerW = panelW - MARGIN * 2;
		int idW = innerW - COUNT_W - ADD_W - GAP * 2;
		countX = innerLeft + idW + GAP;
		addX = countX + COUNT_W + GAP;
		saveX = innerRight - SAVE_W;
		cancelX = saveX - GAP - CANCEL_W;

		if (idField != null) {
			idField.setX(innerLeft);
			idField.setY(editorY);
		}
		if (countField != null) {
			countField.setX(countX);
			countField.setY(editorY);
		}
		if (addButton != null) {
			addButton.setX(addX);
			addButton.setY(editorY);
		}
		if (saveButton != null) {
			saveButton.setX(saveX);
			saveButton.setY(btnY);
		}
		if (cancelButton != null) {
			cancelButton.setX(cancelX);
			cancelButton.setY(btnY);
		}

		if (!layoutLoggedOnce) {
			layoutLoggedOnce = true;
			CustomStackSizeMod.LOGGER.info(
					"[Layout] compute: screen={}x{} panelW={} px={} py={} listTop={} listBottom={} visibleRows={} "
							+ "innerLeft={} innerRight={} deleteBoxX={}",
					this.width, this.height, panelW, px, py, listTop, listBottom, visibleRows,
					innerLeft, innerRight, deleteBoxX);
		}
	}

	@Override
	public void resize(int width, int height) {
		super.resize(width, height);
		scrollRows = clampScroll(scrollRows);
		layoutPopup();
	}

	// ---------------------------------------------------------------- actions
	// 操作

	private void sanitizeCountInput(String raw) {
		String digits = raw.replaceAll("[^0-9]", "");
		if (!digits.equals(raw)) {
			countField.setValue(digits.substring(0, Math.min(digits.length(), 2)));
		}
	}

	private void addCurrentRule() {
		commitEditorRule();
	}

	/**
	 * Validates and commits the editor staging fields (id + count) into the
	 * working copy. Also invoked by "Save & Apply" so staged edits count even
	 * when the user skips the Add button - otherwise editing a rule (e.g
	 * totem 64 -> 99) and saving directly would silently keep the old value
	 *
	 * @return true when the staging content was committed / 暂存内容成功提交时返回 true
	 */
	private boolean commitEditorRule() {
		String normalized = ConfigStore.normalizeId(idField.getValue());
		if (normalized == null || ItemIndex.resolve(normalized) == null) {
			setStatus(Component.translatable("customstacksize.msg.invalid_id"), COL_ERR);
			return false;
		}
		int count;
		try {
			count = Integer.parseInt(countField.getValue().trim());
		} catch (NumberFormatException emptyOrGarbage) {
			count = ConfigStore.MIN_COUNT - 1;
		}
		if (count < ConfigStore.MIN_COUNT || count > ConfigStore.MAX_COUNT) {
			setStatus(Component.translatable("customstacksize.msg.invalid_count"), COL_ERR);
			return false;
		}

		boolean replaced = workingRules.containsKey(normalized);
		workingRules.put(normalized, count);
		setStatus(Component.translatable("customstacksize.msg.row_added",
				ItemIndex.displayNameOf(normalized), count), replaced ? COL_WARN : COL_OK);

		idField.setValue("");
		countField.setValue("");
		scrollRows = clampScroll(Integer.MAX_VALUE); // jump to the end to show what was added / 跳到末尾，以显示刚添加的内容
		this.setFocused(idField);
		refreshSuggestions();
		return true;
	}

	private void removeRule(String id) {
		if (workingRules.remove(id) != null) {
			setStatus(Component.translatable("customstacksize.msg.row_removed", id), COL_TEXT_DIM);
			scrollRows = clampScroll(scrollRows);
		}
	}

	private void loadIntoEditor(Map.Entry<String, Integer> rule) {
		idField.setValue(rule.getKey());
		countField.setValue(String.valueOf(rule.getValue()));
		// EditBox#setValue re-runs the id responder, which may open the
		// suggestion popup (e.g. an id whose mod is gone no longer resolves to
		// an exact entry). That popup would sit over the rule list and swallow
		// the user's next click, so editing always starts with it dismissed
		// EditBox#setValue 会重新触发 id 输入响应器，可能打开联想弹窗
		// （例如某个 id 所属的模组已不存在，无法再解析到精确条目）。该弹窗会盖在
		// 规则列表上并吞掉用户的下一次点击，因此进入编辑时总是先把它关掉
		suggestions = List.of();
		suggestionSel = -1;
		suggScrollStart = 0;
		layoutPopup();
		this.setFocused(countField);
	}

	private void saveAndApply() {
		// Commit staged editor content first: users often edit an existing
		// rule (e.g. totem 64 -> 99) and click Save directly, expecting the
		// change to land. An invalid staging blocks the save with an error
		// 先提交编辑区暂存的内容：用户常常修改已有规则（例如把图腾从 64 改成 99）
		// 后直接点击保存，并期望改动生效。暂存内容不合法时会报错并阻止保存
		if (!idField.getValue().isBlank()) {
			if (!commitEditorRule()) {
				return;
			}
		}
		Map<String, Integer> currentOnDisk = ConfigStore.get().snapshot();
		if (currentOnDisk.equals(workingRules)) {
			onClose();
			return;
		}
		boolean persisted = ConfigStore.get().replaceAll(new TreeMap<>(workingRules));
		if (!persisted) {
			setStatus(Component.translatable("customstacksize.msg.save_failed"), COL_ERR);
			return;
		}
		onClose();
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(parent);
		} else {
			super.onClose();
		}
	}

	/**
	 * Re-assert focus on the id field one tick after the screen opens. Screen
	 * to screen focus transitions can leave the Windows IME unattached to the
	 * edit box; a fresh focus event makes the system IME re-evaluate the
	 * target so typing Chinese works without clicking the field first
	 * <p>界面打开后延迟一个 tick 重新聚焦 id 输入框。界面之间的焦点切换可能使
	 * Windows 输入法未附着到该输入框；再触发一次新的焦点事件会让系统输入法重新识别
	 * 目标，从而无需先点击输入框就能输入中文</p>
	 */
	@Override
	public void added() {
		super.added();
		refocusPending = true;
		clickSelfTestPending = Boolean.getBoolean("customstacksize.clickSelfTest");
	}

	/**
	 * Programmatic click self-test (enabled with
	 * {@code -Dcustomstacksize.clickSelfTest=true}): calls our own
	 * mouseClicked with real layout coordinates to verify the rule-row
	 * delete/edit logic independent of the system mouse dispatch
	 * <p>程序化点击自检（通过 {@code -Dcustomstacksize.clickSelfTest=true} 启用）：
	 * 用真实布局坐标调用本类的 mouseClicked，从而在与系统鼠标事件分发无关的情况下
	 * 验证规则行的删除/编辑逻辑</p>
	 */
	private void runClickSelfTest() {
		CustomStackSizeMod.LOGGER.info(
				"[UITEST] layout: px={} py={} panelW={} listTop={} listBottom={} visibleRows={} innerLeft={} "
						+ "innerRight={} deleteBoxX={} rules={}",
				px, py, panelW, listTop, listBottom, visibleRows, innerLeft, innerRight, deleteBoxX,
				workingRules.size());
		List<Map.Entry<String, Integer>> rows = orderedRules();
		if (rows.isEmpty()) {
			CustomStackSizeMod.LOGGER.info("[UITEST] SKIP: no rules to exercise");
			return;
		}
		runFuzzySearchSelfTest();
		String firstId = rows.get(0).getKey();
		String firstCount = String.valueOf(rows.get(0).getValue());
		MouseButtonInfo left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
		MouseButtonEvent editClick = new MouseButtonEvent(innerLeft + 50, listTop + ROW_H / 2.0, left);
		boolean first = this.mouseClicked(editClick, false);
		boolean second = this.mouseClicked(editClick, true);
		boolean editOk = firstId.equals(idField.getValue()) && firstCount.equals(countField.getValue());
		CustomStackSizeMod.LOGGER.info(
				"[UITEST] edit double-click on row0: first={} second={} idField='{}' countField='{}' -> {}",
				first, second, idField.getValue(), countField.getValue(), editOk ? "PASS" : "FAIL");
		int before = workingRules.size();
		MouseButtonEvent deleteClick = new MouseButtonEvent(deleteBoxX + 7, listTop + ROW_H / 2.0, left);
		this.mouseClicked(deleteClick, false);
		boolean deleteOk = workingRules.size() == before - 1 && !workingRules.containsKey(firstId);
		CustomStackSizeMod.LOGGER.info("[UITEST] delete click on row0: rules {} -> {} -> {}",
				before, workingRules.size(), deleteOk ? "PASS" : "FAIL");
	}

	/**
	 * Fuzzy-search self-test: drives the real id field responder (and therefore
	 * the real refreshSuggestions()/scoring code) with English, Chinese,
	 * subsequence and multi-keyword queries
	 * <p>模糊搜索自检：用英文、中文、子序列和多关键字查询驱动真实的 id 输入框
	 * 响应器（因而也是真实的 refreshSuggestions() 与评分代码）</p>
	 */
	private void runFuzzySearchSelfTest() {
		checkSearchTop("totemundying", "minecraft:totem_of_undying");
		checkSearchTop("tnt", "minecraft:tnt");
		checkSearchTop("tntminecart", "minecraft:tnt_minecart");
		checkSearchTop("totem undying", "minecraft:totem_of_undying");
		checkSearchContains("minecraft:undying", "minecraft:totem_of_undying");
		String name = ItemIndex.displayNameOf("minecraft:totem_of_undying");
		if (name != null && containsCjk(name)) {
			checkSearchContains("\u56fe\u817e", "minecraft:totem_of_undying"); // 图腾 / Totem
			checkSearchContains("\u4e0d\u6b7b\u56fe\u817e", "minecraft:totem_of_undying"); // 不死图腾 / Undying Totem
		}
		checkSearchEmpty("minecraft:tnt");
		idField.setValue("");
	}

	private void checkSearchTop(String query, String expectedId) {
		idField.setValue(query);
		String top = suggestions.isEmpty() ? "" : suggestions.get(0);
		CustomStackSizeMod.LOGGER.info("[UITEST] search '{}' top='{}' hits={} -> {}",
				query, top, suggestions.size(), expectedId.equals(top) ? "PASS" : "FAIL");
	}

	private void checkSearchContains(String query, String expectedId) {
		idField.setValue(query);
		String top = suggestions.isEmpty() ? "" : suggestions.get(0);
		CustomStackSizeMod.LOGGER.info("[UITEST] search '{}' contains '{}' top='{}' hits={} -> {}",
				query, expectedId, top, suggestions.size(),
				suggestions.contains(expectedId) ? "PASS" : "FAIL");
	}

	private void checkSearchEmpty(String query) {
		idField.setValue(query);
		CustomStackSizeMod.LOGGER.info("[UITEST] search '{}' hits={} -> {}",
				query, suggestions.size(), suggestions.isEmpty() ? "PASS" : "FAIL");
	}

	private boolean clickSelfTestPending;
	/**
	 * Previous rule-row click for our own double-click detection
	 * <p>上一次规则行点击，用于本类自行实现的双击检测</p>
	 */
	private String lastRowClickId;
	private long lastRowClickMs;
	/**
	 * Logs the click-path layout once per screen instance
	 * <p>每个界面实例只在点击路径中记录一次布局日志</p>
	 */
	private boolean clickLayoutLogged;
	/**
	 * Logs the computed layout once per screen instance (computeLayout runs per frame/click)
	 * <p>每个界面实例只记录一次计算出的布局（computeLayout 每帧、每次点击都会执行）</p>
	 */
	private boolean layoutLoggedOnce;

	private void setStatus(Component message, int color) {
		statusMessage = message;
		statusColor = color;
		statusTicks = 160;
	}

	// ------------------------------------------------------------- suggestions
	// 联想建议

	private void refreshSuggestions() {
		suggestionSel = -1;
		suggScrollStart = 0;
		// Fold full-width punctuation so CJK IMEs produce matchable ids
		// 折叠全角标点，使 CJK 输入法也能产生可匹配的 id
		String input = idField == null ? "" : idField.getValue().trim()
				.toLowerCase(Locale.ROOT)
				.replace('：', ':')
				.replace('\u3000', ' ')
				.trim();
		if (input.isEmpty()) {
			suggestions = List.of();
			layoutPopup();
			return;
		}

		boolean fullIdMode = input.contains(":");
		// Bare-name mode needs a CJK character or at least two characters: a
		// single ASCII letter would fuzzy-match nearly the whole registry
		// 仅名称模式需要至少一个 CJK 字符或至少两个字符：单个 ASCII 字母
		// 会模糊匹配到几乎整个注册表
		if (!fullIdMode && !containsCjk(input) && input.length() < 2) {
			suggestions = List.of();
			layoutPopup();
			return;
		}
		// When the input is ALREADY an exact, registered id (typed directly or
		// loaded from a rule via double-click), show no popup at all: it would
		// only match itself, open over the rule list and hijack the very clicks
		// meant for editing/deleting those rows
		// 当输入已经是一个精确且已注册的 id（直接键入，或双击从规则中载入）时，
		// 完全不显示弹窗：它只会匹配到自身，却会盖在规则列表上，劫持原本用于
		// 编辑/删除这些行的点击
		if (fullIdMode && ItemIndex.resolve(input) != null) {
			suggestions = List.of();
			layoutPopup();
			return;
		}

		List<String> tokens = splitSearchTokens(input);
		if (tokens.isEmpty()) {
			suggestions = List.of();
			layoutPopup();
			return;
		}
		Map<String, String> lowerNames = fullIdMode ? Map.of() : lowerDisplayNames();
		Map<String, String> displayNames = ItemIndex.displayNames();

		List<ScoredSuggestion> hits = new ArrayList<>();
		for (String id : ItemIndex.sortedNames()) {
			int score;
			if (fullIdMode) {
				// Explicit namespace: fuzzy-match the complete id as typed
				// 显式命名空间：按输入的完整 id 做模糊匹配
				score = scoreAcrossFields(tokens, id);
			} else {
				// Bare name: match the id PATH plus the localized (English or
				// Chinese) name. The namespace is deliberately excluded so
				// "mi" does not match every minecraft:* item
				// 仅名称：匹配 id 的 PATH 部分以及本地化（英文或中文）名称
				// 有意排除命名空间，这样 “mi” 不会匹配到所有 minecraft:* 物品
				int colon = id.indexOf(':');
				String path = colon < 0 ? id : id.substring(colon + 1);
				score = scoreAcrossFields(tokens, path, lowerNames.getOrDefault(id, ""));
			}
			if (score > 0) {
				Item item = ItemIndex.resolve(id);
				// Ordinary players should not see technical/legacy entries that
				// have neither a translated name nor a GUI texture
				// 普通玩家不应看到既没有翻译名称、也没有 GUI 纹理的技术性/遗留条目
				if (item != null && isDisplayable(id, item, displayNames)) {
					hits.add(new ScoredSuggestion(id, score));
				}
			}
		}

		hits.sort(Comparator.comparingInt(ScoredSuggestion::score).reversed()
				.thenComparing(ScoredSuggestion::id));
		List<String> out = new ArrayList<>(Math.min(hits.size(), MAX_SUGGESTIONS));
		for (int i = 0; i < hits.size() && i < MAX_SUGGESTIONS; i++) {
			out.add(hits.get(i).id());
		}
		suggestions = out;
		layoutPopup();
	}

	/**
	 * Splits normalized search text into whitespace-separated tokens (AND semantics)
	 * <p>把规范化后的搜索文本按空白切分为多个 token（AND 语义）</p>
	 */
	private static List<String> splitSearchTokens(String input) {
		List<String> tokens = new ArrayList<>();
		for (String part : input.split("\\s+")) {
			if (!part.isEmpty()) {
				tokens.add(part);
			}
		}
		return tokens;
	}

	/**
	 * Lazily built lowercase view of the localized names. The underlying
	 * display-name map is replaced whenever the game language changes, which
	 * is exactly when this cache needs rebuilding
	 * <p>惰性构建的本地化名称小写视图。底层显示名称映射会在游戏语言变化时被替换，
	 * 而这正是需要重建此缓存的时候</p>
	 */
	private Map<String, String> lowerDisplayNames() {
		Map<String, String> source = ItemIndex.displayNames();
		if (source != cachedLowerNamesSource) {
			Map<String, String> lower = new HashMap<>(source.size() * 2);
			source.forEach((id, name) -> lower.put(id, name.toLowerCase(Locale.ROOT)));
			cachedLowerNames = lower;
			cachedLowerNamesSource = source;
		}
		return cachedLowerNames;
	}

	/**
	 * Fuzzy relevance of a candidate. Every token must match at least one of
	 * the given (already lowercase) fields; the score is the sum of each
	 * token's best field score. Fields may differ per token, so mixed queries
	 * such as "tnt 炸药" still work
	 *
	 * <p>候选的模糊相关性。每个 token 必须至少命中给定的某一个（已转小写的）字段；
	 * 总分为各 token 最佳字段得分之和。不同 token 可以命中不同字段，因此像
	 * “tnt 炸药”这样的混合查询仍然有效</p>
	 * @return a positive score, or -1 when any token matches nothing / 返回正分；只要有任一 token 完全未匹配则返回 -1
	 */
	private static int scoreAcrossFields(List<String> tokens, String... fields) {
		int total = 0;
		for (String token : tokens) {
			int best = -1;
			for (String field : fields) {
				best = Math.max(best, scoreToken(field, token));
			}
			if (best < 0) {
				return -1;
			}
			total += best;
		}
		return total;
	}

	/**
	 * Scores one lowercase token inside one lowercase haystack:
	 * exact &gt; prefix &gt; word-start &gt; substring &gt; subsequence
	 * Subsequence matching is what makes "totemundying" find
	 * "totem_of_undying" and "不死图腾" find names split by punctuation
	 *
	 * <p>为一个（已转小写的）token 在一个（已转小写的）被搜索字符串中打分：
	 * 精确 &gt; 前缀 &gt; 词首 &gt; 子串 &gt; 子序列
	 * 子序列匹配正是“totemundying”能找到“totem_of_undying”、“不死图腾”能找到被标点
	 * 分隔的名称的原因</p>
	 * @return a positive score, or -1 when the token does not match / 返回正分；token 不匹配时返回 -1
	 */
	private static int scoreToken(String haystack, String token) {
		if (haystack.isEmpty() || token.isEmpty()) {
			return -1;
		}
		if (haystack.equals(token)) {
			return SCORE_EXACT + token.length();
		}
		int at = haystack.indexOf(token);
		if (at == 0) {
			return SCORE_PREFIX + token.length();
		}
		if (at > 0) {
			int base = isWordBoundary(haystack.charAt(at - 1)) ? SCORE_WORD_START : SCORE_SUBSTRING;
			return base - Math.min(at, 50) + token.length();
		}
		return scoreSubsequence(haystack, token);
	}

	private static boolean isWordBoundary(char c) {
		return !Character.isLetterOrDigit(c);
	}

	/**
	 * Greedy subsequence match with a compactness bonus: contiguous matches
	 * score higher than scattered ones, and early matches beat late ones
	 *
	 * <p>带紧凑度加分的贪心子序列匹配：连续命中的得分高于分散命中，
	 * 位置靠前的命中优于靠后的命中</p>
	 * @return a score in [SCORE_SUBSEQUENCE, SCORE_SUBSEQUENCE + 100), or -1 / 返回 [SCORE_SUBSEQUENCE, SCORE_SUBSEQUENCE + 100) 内的分数，或返回 -1
	 */
	private static int scoreSubsequence(String haystack, String token) {
		int hi = 0;
		int ti = 0;
		int first = -1;
		int prev = -1;
		int gaps = 0;
		while (hi < haystack.length() && ti < token.length()) {
			if (haystack.charAt(hi) == token.charAt(ti)) {
				if (first < 0) {
					first = hi;
				}
				if (prev >= 0) {
					gaps += hi - prev - 1;
				}
				prev = hi;
				ti++;
			}
			hi++;
		}
		if (ti < token.length()) {
			return -1;
		}
		// Reject wildly scattered hits (e.g. "ab" across a long id) so fuzzy
		// matching stays useful instead of matching almost anything
		// 拒绝过度分散的命中（例如 “ab” 横跨一个很长的 id），让模糊匹配
		// 保持实用，而不是几乎匹配任何内容
		int span = prev - first + 1;
		if (span > token.length() * 4 + 8) {
			return -1;
		}
		int compactness = Math.max(0, 60 - gaps);
		int earliness = Math.max(0, 40 - first);
		return SCORE_SUBSEQUENCE + compactness + earliness;
	}

	private record ScoredSuggestion(String id, int score) {
	}

	/**
	 * True when the text contains CJK ideographs, kana or hangul
	 * <p>当文本包含 CJK 汉字、假名或谚文时返回 true</p>
	 */
	private static boolean containsCjk(String text) {
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			if ((cp >= 0x3400 && cp <= 0x9FFF)   // CJK ideographs + ext A / CJK 汉字与扩展 A 区
					|| (cp >= 0x3040 && cp <= 0x30FF) // kana / 假名
					|| (cp >= 0xAC00 && cp <= 0xD7AF)) { // hangul / 谚文
				return true;
			}
			i += Character.charCount(cp);
		}
		return false;
	}

	private void layoutPopup() {
		if (idField == null || suggestions.isEmpty()) {
			popupW = popupH = 0;
			return;
		}
		// Never exceed what fits on screen below the id field
		// 绝不超过 id 输入框下方屏幕内可容纳的范围
		int maxRows = Math.max(1, (this.height - popupY - SUGG_HINT_H - 4) / SUGG_ROW_H);
		int visibleRows = Math.min(VISIBLE_SUGG_ROWS, maxRows);
		int shown = Math.min(suggestions.size(), visibleRows);
		suggScrollStart = Mth.clamp(suggScrollStart, 0, Math.max(0, suggestions.size() - shown));
		String noName = Component.translatable("customstacksize.list.no_name").getString();
		int widest = 0;
		for (String s : suggestions) {
			String name = ItemIndex.displayNameOf(s);
			if ("NULL".equals(name)) {
				name = noName;
			}
			widest = Math.max(widest, this.font.width(fit(name, panelW)));
			widest = Math.max(widest, this.font.width(fit(s, panelW)));
		}
		popupX = idField.getX();
		popupY = idField.getY() + idField.getHeight() + 2;
		popupW = Math.max(idField.getWidth(), widest + POPUP_PAD * 2 + ICON + ICON_GAP);
		popupW = Math.min(popupW, panelW - MARGIN * 2);
		if (popupX + popupW > innerRight) {
			popupX = innerRight - popupW;
		}
		popupH = shown * SUGG_ROW_H + SUGG_HINT_H;
	}

	private void acceptSuggestion(int index) {
		if (index < 0 || index >= suggestions.size()) {
			return;
		}
		idField.setValue(suggestions.get(index));
		suggestions = List.of();
		suggestionSel = -1;
		suggScrollStart = 0;
		this.setFocused(countField);
	}

	private void moveSuggestionSelection(int delta) {
		int n = suggestions.size();
		if (n == 0) {
			return;
		}
		int base = suggestionSel == -1 ? (delta > 0 ? -1 : 0) : suggestionSel;
		suggestionSel = Math.floorMod(base + delta, n);
		ensureSelectionVisible();
	}

	/**
	 * Scrolls the 5-row viewport so the highlighted row stays in view
	 * <p>滚动 5 行视口，使高亮行保持在可见范围内</p>
	 */
	private void ensureSelectionVisible() {
		int visibleRows = Math.max(1, Math.min(VISIBLE_SUGG_ROWS, (popupH - SUGG_HINT_H) / SUGG_ROW_H));
		if (suggestionSel < suggScrollStart) {
			suggScrollStart = suggestionSel;
		} else if (suggestionSel >= suggScrollStart + visibleRows) {
			suggScrollStart = suggestionSel - visibleRows + 1;
		}
		suggScrollStart = Math.max(0, Math.min(suggScrollStart, suggestions.size() - visibleRows));
	}

	// ---------------------------------------------------------------- keyboard
	// 键盘输入

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();
		if (!suggestions.isEmpty()) {
			switch (keyCode) {
				case InputConstants.KEY_ESCAPE -> {
					suggestions = List.of();
					suggestionSel = -1;
					return true;
				}
				case InputConstants.KEY_TAB, InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
					acceptSuggestion(suggestionSel == -1 ? 0 : suggestionSel);
					return true;
				}
				case InputConstants.KEY_UP -> {
					moveSuggestionSelection(-1);
					return true;
				}
				case InputConstants.KEY_DOWN -> {
					moveSuggestionSelection(1);
					return true;
				}
				default -> {}
			}
		} else if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
				&& (this.getFocused() == idField || this.getFocused() == countField)) {
			addCurrentRule();
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------- mouse
	// 鼠标输入

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		// Recompute layout so hit-testing uses exactly the geometry on screen
		// (mirrors extractRenderState; see computeLayout() for rationale)
		// 重新计算布局，使命中测试使用的几何信息与屏幕上的完全一致
		// （与 extractRenderState 保持一致；原因见 computeLayout()）
		computeLayout();
		layoutPopup();
		// Field diagnostics: every click in this screen is logged (coordinates,
		// doubled flag, popup/list state) so reported input issues can be
		// pinpointed from latest.log alone
		// 现场诊断信息：本界面内的每次点击都会记录（坐标、doubled 标志、
		// 弹窗/列表状态），这样仅凭 latest.log 就能定位用户反馈的输入问题
		if (!clickLayoutLogged) {
			clickLayoutLogged = true;
			CustomStackSizeMod.LOGGER.info(
					"[Click] click-path layout: screen={}x{} panelW={} px={} py={} listTop={} visibleRows={} "
							+ "innerLeft={} innerRight={} deleteBoxX={} scrollRows={}",
					this.width, this.height, panelW, px, py, listTop, visibleRows,
					innerLeft, innerRight, deleteBoxX, scrollRows);
		}
		CustomStackSizeMod.LOGGER.info(
				"[Click] x={} y={} button={} doubled={} suggestions={} rules={}",
				String.format(java.util.Locale.ROOT, "%.1f", event.x()),
				String.format(java.util.Locale.ROOT, "%.1f", event.y()),
				event.button(), doubled, suggestions.size(), workingRules.size());
		double mouseX = event.x();
		double mouseY = event.y();
		// 26.3 runs on SDL, whose mouse buttons are 1-based: left = 1
		// (InputConstants.MOUSE_BUTTON_LEFT), middle = 2, right = 3. This used
		// to be compared against 0, so a left click never entered the branch
		// below and the rule row/delete handlers were effectively dead
		// ("double-click to edit and the delete button do nothing")
		// 26.3 运行在 SDL 上，其鼠标按键从 1 开始计数：左键 = 1
		// （InputConstants.MOUSE_BUTTON_LEFT），中键 = 2，右键 = 3。此前这里
		// 与 0 比较，所以左键点击永远进不了下面的分支，规则行与删除的处理逻辑
		// 实际上完全失效（表现为“双击无法编辑、删除按钮也没反应”）
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (isOverPopup(mouseX, mouseY)) {
				int row = (int) ((mouseY - popupY) / SUGG_ROW_H);
				int shown = Math.max(1, Math.min(VISIBLE_SUGG_ROWS, (popupH - SUGG_HINT_H) / SUGG_ROW_H));
				int index = suggScrollStart + row;
				if (row >= 0 && row < shown && index < suggestions.size()) {
					CustomStackSizeMod.LOGGER.info("[Click] -> suggestion accepted: {}", suggestions.get(index));
					acceptSuggestion(index);
				} else {
					CustomStackSizeMod.LOGGER.info("[Click] -> popup hint/hole clicked, closing popup");
					suggestions = List.of();
				}
				// The popup is gone; swallow any follow-up double-click so
				// it cannot hit the rule row underneath (see field doc)
				// 弹窗已关闭；吞掉随后的双击事件，使其无法命中下面的规则行（见字段注释）
				suppressRowClickUntilMs = System.currentTimeMillis() + 500;
				return true;
			}
			if (!suggestions.isEmpty()) {
				suggestions = List.of();
				suggScrollStart = 0;
			}
			if (isOverScrollbar(mouseX, mouseY)) {
				CustomStackSizeMod.LOGGER.info("[Click] -> scrollbar drag start");
				beginScrollbarDrag(mouseY);
				return true;
			}

			Map.Entry<String, Integer> hit = rowAt(mouseX, mouseY);
			if (hit != null) {
				if (mouseX >= deleteBoxX) {
					CustomStackSizeMod.LOGGER.info("[Click] -> delete row: {}", hit.getKey());
					removeRule(hit.getKey());
					lastRowClickId = null;
				} else {
					// Own double-click timing instead of vanilla's `doubled`
					// flag: two clicks on the SAME row within 600ms load it
					// into the editor. The first of the pair does nothing, so
					// typed text is never clobbered, and this keeps working
					// even if the platform double-click detection misbehaves
					// 自行实现双击计时，而不用原版的 doubled 标志：在 600ms 内对同一行的
					// 两次点击会把它载入编辑器。这一对点击中的第一次不做事，因此已键入的
					// 文本不会被覆盖；即使平台的“双击”检测行为异常，这段逻辑仍然有效
					long now = Util.getMillis();
					if (hit.getKey().equals(lastRowClickId) && now - lastRowClickMs < 600
							&& System.currentTimeMillis() >= suppressRowClickUntilMs) {
						CustomStackSizeMod.LOGGER.info("[Click] -> edit row: {}", hit.getKey());
						loadIntoEditor(hit);
						lastRowClickId = null;
					} else {
						CustomStackSizeMod.LOGGER.info("[Click] -> row armed for edit: {}", hit.getKey());
						lastRowClickId = hit.getKey();
						lastRowClickMs = now;
					}
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubled);
	}

	// --------------------------------------------------------------- scrollbar
	// 滚动条

	private boolean hasScrollbar() {
		return visibleRows > 0 && workingRules.size() > visibleRows;
	}

	private int scrollbarTrackX() {
		return px + panelW - MARGIN + 2;
	}

	private int maxScrollRows() {
		return Math.max(0, workingRules.size() - visibleRows);
	}

	private int scrollbarThumbHeight() {
		int trackH = Math.max(1, listBottom - listTop);
		int total = workingRules.size();
		if (total <= visibleRows) {
			return trackH;
		}
		int thumb = (int) Math.round(trackH * (visibleRows / (double) total));
		return Mth.clamp(thumb, 8, trackH);
	}

	private int scrollbarThumbY() {
		int trackH = Math.max(1, listBottom - listTop);
		int thumbH = scrollbarThumbHeight();
		int travel = Math.max(0, trackH - thumbH);
		int maxScroll = maxScrollRows();
		if (travel == 0 || maxScroll <= 0) {
			return listTop;
		}
		double pos = Mth.clamp(scrollRows / maxScroll, 0.0, 1.0);
		return listTop + (int) Math.round(travel * pos);
	}

	private boolean isOverScrollbar(double mouseX, double mouseY) {
		if (!hasScrollbar() || mouseY < listTop || mouseY > listBottom) {
			return false;
		}
		int trackX = scrollbarTrackX();
		// The visible bar is 4px wide; use a wider hit area for easy dragging
		// 可见滚动条宽 4px；使用更宽的命中区域以便拖动
		return mouseX >= trackX - 3 && mouseX <= trackX + 7;
	}

	private void beginScrollbarDrag(double mouseY) {
		scrollbarDragging = true;
		int thumbY = scrollbarThumbY();
		int thumbH = scrollbarThumbHeight();
		if (mouseY >= thumbY && mouseY <= thumbY + thumbH) {
			scrollbarGrabOffset = mouseY - thumbY;
		} else {
			// Click on the track: jump the thumb center to the cursor, then drag
			// 点击轨道：把滑块中心跳到光标处，然后开始拖动
			scrollbarGrabOffset = thumbH / 2.0;
			dragScrollbarTo(mouseY);
		}
	}

	private void dragScrollbarTo(double mouseY) {
		int trackH = Math.max(1, listBottom - listTop);
		int thumbH = scrollbarThumbHeight();
		int travel = Math.max(0, trackH - thumbH);
		if (travel == 0) {
			scrollRows = 0;
			return;
		}
		double thumbTop = Mth.clamp(mouseY - scrollbarGrabOffset, listTop, listBottom - thumbH);
		double pos = (thumbTop - listTop) / travel;
		scrollRows = clampScroll(Math.round(pos * maxScrollRows()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (scrollbarDragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			computeLayout();
			dragScrollbarTo(event.y());
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (scrollbarDragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			scrollbarDragging = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		computeLayout();
		// Wheel over the popup moves the keyboard selection one row per notch
		// 在弹窗上滚动滚轮时，每格把键盘选中项移动一行
		boolean overPopup = !suggestions.isEmpty()
				&& mouseX >= popupX && mouseX <= popupX + popupW
				&& mouseY >= popupY && mouseY <= popupY + popupH;
		if (overPopup) {
			moveSuggestionSelection(deltaY > 0 ? -1 : 1);
			return true;
		}
		if (mouseX >= px && mouseX <= px + panelW && mouseY >= listTop && mouseY <= listBottom) {
			scrollRows = clampScroll(scrollRows - deltaY);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
	}

	private Map.Entry<String, Integer> rowAt(double mouseX, double mouseY) {
		if (workingRules.isEmpty() || mouseX < innerLeft || mouseX > innerRight) {
			return null;
		}
		// Guard the vertical range explicitly: (int) truncates toward zero, so
		// a click up to one row ABOVE the list would otherwise round to row 0
		// 显式检查垂直范围：(int) 会向零截断，否则在列表上方最多一行处的点击
		// 会被取整成第 0 行
		if (mouseY < listTop || mouseY >= listBottom) {
			return null;
		}
		int row = Mth.floor((mouseY - listTop) / ROW_H);
		if (row < 0 || row >= visibleRows) {
			return null;
		}
		int index = row + (int) scrollRows;
		if (index < 0 || index >= workingRules.size()) {
			return null;
		}
		return orderedRules().get(index);
	}

	private double clampScroll(double raw) {
		double maxScroll = Math.max(0, workingRules.size() - visibleRows);
		return Mth.clamp(raw, 0, maxScroll);
	}

	private List<Map.Entry<String, Integer>> orderedRules() {
		return new ArrayList<>(workingRules.entrySet());
	}

	// -------------------------------------------------------------------- tick
	// 每帧逻辑（tick）

	@Override
	public void tick() {
		if (statusTicks > 0 && --statusTicks == 0) {
			statusMessage = null;
		}
		if (refocusPending && idField != null) {
			refocusPending = false;
			if (this.getFocused() == idField) {
				this.setFocused(null);
				this.setFocused(idField);
				idField.setFocused(true);
			}
		}
		if (clickSelfTestPending) {
			clickSelfTestPending = false;
			runClickSelfTest();
		}
	}

	// ------------------------------------------------------------------ render
	// 渲染

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Recompute layout so drawing always matches the current screen size
		// (see computeLayout(): 26.3 no longer re-runs full init on resize)
		// 重新计算布局，使绘制始终与当前屏幕尺寸一致
		// （见 computeLayout()：26.3 在改变大小时不再重新执行完整的 init）
		computeLayout();

		// The full-screen background (dim/blur) is already drawn by the wrapper
		// Screen#extractRenderStateWithTooltipAndSubtitles before this method runs
		// Doing it here too would blur twice per frame and crash
		// ("Can only blur once per frame"), so only draw custom content below
		// 全屏背景（变暗/模糊）已由外层包装的
		// Screen#extractRenderStateWithTooltipAndSubtitles 在本方法执行前绘制
		// 若在这里再绘制一次，每帧会模糊两次并崩溃（“Can only blur once per frame”），
		// 因此下面只绘制自定义内容

		// 1) panel chrome beneath the widgets
		// 1) 控件下方的面板外观（底色与边框）
		graphics.fill(px, py, px + panelW, py + ph, COL_PANEL_BG);
		graphics.outline(px, py, panelW, ph, COL_PANEL_BORDER);
		graphics.centeredText(this.font, this.title.getString(), px + panelW / 2, py + 8, COL_ID);
		graphics.text(this.font, Component.translatable("customstacksize.section.add").getString(),
				innerLeft, py + 20, COL_TEXT_DIM, false);

		// 2) vanilla widgets on top of the chrome
		// 2) 叠加在面板外观之上的原版控件
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		// 3) custom layers beneath the suggestion popup
		// 3) 位于联想弹窗之下的自定义图层
		renderRulesList(graphics, mouseX, mouseY);

		graphics.text(this.font, Component.translatable("customstacksize.section.list").getString(),
				innerLeft, editorY + FIELD_H + 10, COL_TEXT_DIM, false);

		if (statusMessage != null) {
			graphics.centeredText(this.font, statusMessage.getString(), px + panelW / 2, statusY, statusColor);
		}

		// 4) the suggestion popup last: it enters its own stratum so the GUI
		// compositor draws it above every rectangle and text submitted earlier
		// 4) 最后绘制联想弹窗：它会进入独立图层（stratum），使 GUI 合成器
		// 把它画在此前提交的所有矩形与文本之上
		renderSuggestions(graphics, mouseX, mouseY);
	}

	/**
	 * True when the suggestion popup is open and the point lies inside it
	 * <p>当联想弹窗处于打开状态且该点位于其内部时返回 true</p>
	 */
	private boolean isOverPopup(double mouseX, double mouseY) {
		return !suggestions.isEmpty()
				&& mouseX >= popupX && mouseX <= popupX + popupW
				&& mouseY >= popupY && mouseY <= popupY + popupH;
	}

	private void renderRulesList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (workingRules.isEmpty()) {
			graphics.text(this.font, Component.translatable("customstacksize.list.empty").getString(),
					innerLeft, listTop + 6, COL_NAME, false);
			return;
		}

		graphics.enableScissor(px + MARGIN - 2, listTop - 2, px + panelW - MARGIN + 2, listBottom + 2);
		int firstVisible = (int) scrollRows;
		int limit = Math.min(workingRules.size(), firstVisible + visibleRows);
		List<Map.Entry<String, Integer>> entries = orderedRules();

		int textX = innerLeft + ICON + ICON_GAP;
		for (int drawn = 0; firstVisible + drawn < limit && drawn < visibleRows; drawn++) {
			Map.Entry<String, Integer> rule = entries.get(firstVisible + drawn);
			int rowY = listTop + drawn * ROW_H;

			boolean hovered = mouseX >= innerLeft && mouseX <= innerRight
					&& mouseY >= rowY && mouseY < rowY + ROW_H;
			if (hovered) {
				graphics.fill(innerLeft, rowY, innerRight, rowY + ROW_H, COL_ROW_HOVER);
			}

			Item item = ItemIndex.resolve(rule.getKey());
			String rawName = item == null ? null : ItemIndex.displayNameOf(rule.getKey());
			boolean hasName = rawName != null && !"NULL".equals(rawName);
			String name = item == null
					? Component.translatable("customstacksize.list.unknown").getString()
					: (hasName ? rawName : Component.translatable("customstacksize.list.no_name").getString());
			int nameColor = item == null ? COL_WARN : (hasName ? COL_ID : COL_TEXT_DIM);

			String countText = "×" + rule.getValue();
			int countX = deleteBoxX - 8 - this.font.width(countText);
			int textMaxWidth = Math.max(24, countX - textX - GAP);

			renderItemIcon(graphics, rule.getKey(), item, innerLeft, rowY + 3);
			// Name on top, complete id underneath (rendered at 1:1 so the bitmap
			// font stays crisp instead of being blurred by fractional scaling)
			// 上方是名称，下方是完整 id（按 1:1 渲染，使点阵字体保持清晰，
			// 而不至于被非整数缩放弄模糊）
			graphics.text(this.font, fit(name, textMaxWidth), textX, rowY + 2, nameColor, false);
			graphics.text(this.font, fit(rule.getKey(), textMaxWidth), textX, rowY + 12,
					item == null ? COL_UNKNOWN : COL_TEXT_DIM, false);

			graphics.text(this.font, countText, countX, rowY + 6, COL_COUNT, false);

			boolean deleteHover = hovered && mouseX >= deleteBoxX;
			if (deleteHover) {
				graphics.fill(deleteBoxX, rowY + 3, deleteBoxX + 14, rowY + 17, 0x60D9534F);
			}
			graphics.outline(deleteBoxX, rowY + 3, 14, 14, deleteHover ? COL_DELETE_GLYPH : 0xFF55606D);
			graphics.centeredText(this.font, "x", deleteBoxX + 7, rowY + 6,
					deleteHover ? COL_DELETE_GLYPH : COL_NAME);

			// The popup is drawn above the list, so row tooltips must not leak
			// through it (they render on top of the popup and obscure results)
			// 弹窗绘制在列表之上，因此行的提示框不能透过它显示
			// （否则会渲染在弹窗上方并遮挡联想结果）
			if (!isOverPopup(mouseX, mouseY)) {
				if (hovered && item == null) {
					graphics.setTooltipForNextFrame(Component.translatable("customstacksize.list.unknown"),
							mouseX, mouseY);
				} else if (deleteHover) {
					graphics.setTooltipForNextFrame(Component.translatable("customstacksize.tooltip.delete"),
							mouseX, mouseY);
				} else if (hovered) {
					graphics.setTooltipForNextFrame(Component.translatable("customstacksize.tooltip.edit_row"),
							mouseX, mouseY);
				}
			}
		}
		graphics.disableScissor();

		if (hasScrollbar()) {
			int trackX = scrollbarTrackX();
			int thumbY = scrollbarThumbY();
			int thumbH = scrollbarThumbHeight();
			boolean hover = isOverScrollbar(mouseX, mouseY);
			graphics.fill(trackX, listTop, trackX + 4, listBottom, 0x30FFFFFF);
			int thumbColor = scrollbarDragging ? 0xFFC7D6E8 : (hover ? 0xFFC0CBD8 : 0xFF98A2B3);
			graphics.fill(trackX, thumbY, trackX + 4, thumbY + thumbH, thumbColor);
		}
	}

	private void renderSuggestions(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (suggestions.isEmpty()) {
			return;
		}
		// Own stratum: within one stratum the compositor may draw later text
		// batches under earlier rectangle batches, which made the rules list
		// bleed through the popup. A fresh stratum guarantees popup-on-top
		// 使用独立图层：在同一图层内，合成器可能把后提交的文本批绘制在
		// 先前提交的矩形批之下，导致规则列表透过弹窗显示。新建一个图层
		// 可确保弹窗始终位于最上层
		graphics.nextStratum();

		graphics.fill(popupX, popupY, popupX + popupW, popupY + popupH, COL_POPUP_BG);
		graphics.outline(popupX, popupY, popupW, popupH, COL_ACCENT);

		String noName = Component.translatable("customstacksize.list.no_name").getString();
		int visibleRows = Math.max(1, Math.min(VISIBLE_SUGG_ROWS, (popupH - SUGG_HINT_H) / SUGG_ROW_H));
		int shown = Math.min(suggestions.size(), visibleRows);
		int iconX = popupX + POPUP_PAD;
		int textX = iconX + ICON + ICON_GAP;
		int textMaxWidth = Math.max(24, popupX + popupW - POPUP_PAD - textX);
		for (int row = 0; row < shown; row++) {
			int index = suggScrollStart + row;
			String id = suggestions.get(index);
			int rowY = popupY + row * SUGG_ROW_H;
			boolean selected = index == suggestionSel;
			boolean pointerHover = mouseX >= popupX && mouseX <= popupX + popupW
					&& mouseY >= rowY && mouseY < rowY + SUGG_ROW_H;
			if (selected || pointerHover) {
				graphics.fill(popupX + 1, rowY, popupX + popupW - 1, rowY + SUGG_ROW_H,
						selected ? COL_POPUP_SELECTED : COL_ROW_HOVER);
			}

			// Item icon + localized name on top, complete id underneath (1:1)
			// 上方是物品图标 + 本地化名称，下方是完整 id（1:1 渲染）
			renderItemIcon(graphics, id, ItemIndex.resolve(id), iconX, rowY + 3);
			String name = ItemIndex.displayNameOf(id);
			boolean missing = "NULL".equals(name);
			if (missing) {
				name = noName;
			}
			graphics.text(this.font, fit(name, textMaxWidth), textX, rowY + 3,
					missing ? COL_TEXT_DIM : (selected ? COL_OK : COL_ID), false);
			graphics.text(this.font, fit(id, textMaxWidth), textX, rowY + 13,
					selected ? 0xFFB9C2CE : COL_TEXT_DIM, false);
		}
		int hintY = popupY + shown * SUGG_ROW_H;
		graphics.fill(popupX + 1, hintY, popupX + popupW - 1, popupY + popupH - 1, 0x40000000);
		String hint = Component.translatable("customstacksize.suggestions.tab_hint").getString();
		if (suggestions.size() > shown) {
			hint = (suggScrollStart + 1) + "-" + Math.min(suggestions.size(), suggScrollStart + shown)
					+ "/" + suggestions.size() + "  " + hint;
		}
		graphics.text(this.font, fit(hint, popupW - 8), popupX + 5, hintY + 2, COL_TEXT_DIM, false);
	}

	// ------------------------------------------------------------------ helpers
	// 辅助方法

	/**
	 * Draws a 16x16 item texture using the GUI item renderer. No backing plate
	 * is drawn so transparent pixels of the texture show the panel, not a dark
	 * rectangle. Unknown ids get an outlined "?" placeholder, and a neutral
	 * outline is drawn while item components are unavailable (see
	 * {@link #iconStackFor})
	 * <p>使用 GUI 物品渲染器绘制 16x16 的物品纹理。不绘制底板，这样纹理的透明
	 * 像素显示的是面板本身，而不是一个深色矩形。未知 id 会得到带边框的“?”占位符；
	 * 当物品数据组件不可用时会绘制中性边框（见 {@link #iconStackFor}）</p>
	 */
	/**
	 * Whether a suggestion is useful to an ordinary player: it must have a
	 * localized name and, in a world where models are fully resolved, a real GUI
	 * model (not {@link MissingItemModel}). Technical/legacy modded entries are
	 * therefore skipped; they can still be added by typing their exact id
	 * <p>判断某个联想条目对普通玩家是否有用：它必须有本地化名称，并且在模型已
	 * 完全解析的世界中还必须有真实的 GUI 模型（不能是 {@link MissingItemModel}）
	 * 因此技术性/遗留的模组条目会被跳过；它们仍可直接输入精确 id 来添加</p>
	 */
	private boolean isDisplayable(String id, Item item, Map<String, String> names) {
		if (names != displayableCacheNames) {
			displayableCache.clear();
			displayableCacheNames = names;
		}
		Boolean cached = displayableCache.get(id);
		if (cached != null) {
			return cached;
		}
		String name = names.get(id);
		boolean displayable = name != null && !"NULL".equals(name);
		if (displayable && this.minecraft != null) {
			Identifier modelId;
			if (this.minecraft.level == null) {
				// Components are unbound on the title screen; the default model id
				// is the item's registry key, which is enough to detect missing models
				// 标题界面上数据组件尚未绑定；默认模型 id 就是该物品的注册键，
				// 这足以检测模型是否缺失
				modelId = BuiltInRegistries.ITEM.getKey(item);
			} else {
				ItemStack stack = iconStackFor(id, item);
				modelId = stack.isEmpty() ? null : stack.get(DataComponents.ITEM_MODEL);
			}
			if (modelId == null) {
				displayable = false;
			} else {
				ItemModel model = this.minecraft.getModelManager().getItemModel(modelId);
				displayable = !(model instanceof MissingItemModel);
			}
		}
		displayableCache.put(id, displayable);
		return displayable;
	}

	private void renderItemIcon(GuiGraphicsExtractor graphics, String id, Item item, int x, int y) {
		if (item == null) {
			renderPlaceholderIcon(graphics, x, y, "?");
			return;
		}
		if (failedIcons.contains(id)) {
			renderPlaceholderIcon(graphics, x, y, "\u00b7");
			return;
		}
		ItemStack stack = iconStackFor(id, item);
		if (stack.isEmpty()) {
			renderPlaceholderIcon(graphics, x, y, "\u00b7");
			return;
		}
		try {
			graphics.fakeItem(stack, x, y);
		} catch (RuntimeException failure) {
			failedIcons.add(id);
			ICON_STACKS.remove(id);
			CustomStackSizeMod.LOGGER.warn("[Icons] Could not render icon for {}: {}", id, failure.toString());
			renderPlaceholderIcon(graphics, x, y, "\u00b7");
		}
	}

	private void renderPlaceholderIcon(GuiGraphicsExtractor graphics, int x, int y, String glyph) {
		graphics.outline(x, y, ICON, ICON, 0xFF3A4554);
		graphics.centeredText(this.font, glyph, x + ICON / 2, y + 4, COL_TEXT_DIM);
	}

	/**
	 * Builds (and caches) the GUI ItemStack for an item. In a world the normal
	 * constructor is used. On the title screen 26.3 leaves item components
	 * unbound, so a minimal GUI-only stack carrying just {@code ITEM_MODEL} is
	 * built instead: the icon no longer disappears when configuring from the
	 * title screen
	 * <p>构建（并缓存）某个物品的 GUI ItemStack。在世界中会使用常规构造函数
	 * 在标题界面，26.3 会让物品数据组件保持未绑定状态，因此改为构建一个只带
	 * {@code ITEM_MODEL} 的最小 GUI 专用 ItemStack：这样从标题界面配置时图标不再消失</p>
	 */
	private ItemStack iconStackFor(String id, Item item) {
		if (this.minecraft == null) {
			return ItemStack.EMPTY;
		}
		ItemStack cached = ICON_STACKS.get(id);
		if (cached != null) {
			return cached;
		}
		try {
			if (this.minecraft.level == null) {
				return MINIMAL_ICON_STACKS.computeIfAbsent(id, key -> minimalIconStack(item));
			}
			ItemStack stack = new ItemStack(item);
			if (!stack.isEmpty()) {
				ICON_STACKS.put(id, stack);
			}
			return stack;
		} catch (RuntimeException notAvailable) {
			failedIcons.add(id);
			CustomStackSizeMod.LOGGER.warn(
					"[Icons] Could not build icon for {}: {}", id, notAvailable.toString());
			return ItemStack.EMPTY;
		}
	}

	/**
	 * Title-screen fallback: builds an ItemStack through the private
	 * component-map constructor with only {@code ITEM_MODEL} set. The GUI item
	 * renderer needs nothing else, and this avoids the unbound-component crash
	 * <p>标题界面的兜底方案：通过私有的数据组件映射构造函数构建 ItemStack，
	 * 只设置 {@code ITEM_MODEL}。GUI 物品渲染器不需要其他内容，这样可避免
	 * 未绑定组件导致的崩溃</p>
	 */
	private static ItemStack minimalIconStack(Item item) {
		try {
			Identifier model = BuiltInRegistries.ITEM.getKey(item);
			if (model == null) {
				return ItemStack.EMPTY;
			}
			PatchedDataComponentMap components = new PatchedDataComponentMap(DataComponentMap.EMPTY);
			components.set(DataComponents.ITEM_MODEL, model);
			Constructor<ItemStack> ctor = ItemStack.class.getDeclaredConstructor(
					Holder.class, int.class, PatchedDataComponentMap.class);
			ctor.setAccessible(true);
			return ctor.newInstance(BuiltInRegistries.ITEM.wrapAsHolder(item), 1, components);
		} catch (ReflectiveOperationException | RuntimeException failure) {
			CustomStackSizeMod.LOGGER.warn("[Icons] Minimal icon stack failed: {}", failure.toString());
			return ItemStack.EMPTY;
		}
	}

	private String fit(String text, int maxWidthPx) {
		if (maxWidthPx <= 0 || this.font.width(text) <= maxWidthPx) {
			return text;
		}
		String cut = text;
		while (cut.length() > 1 && this.font.width(cut + "…") > maxWidthPx) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "…";
	}
}
