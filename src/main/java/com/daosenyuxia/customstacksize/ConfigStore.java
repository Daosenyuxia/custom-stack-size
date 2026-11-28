package com.daosenyuxia.customstacksize;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Owns the JSON config file and the raw {@code item id -> stack size} mapping
 * Every mutation is written to disk and republished to
 * {@link StackSizeOverrides}, so changes are applied live. A background
 * WatchService hot-reloads edits made directly to the file while the game runs
 *
 * <p>负责 JSON 配置文件以及原始的 {@code item id -> 堆叠数量} 映射
 * 每次改动都会写入磁盘并重新发布到 {@link StackSizeOverrides}，
 * 因此修改会即时生效。后台的 WatchService 会在游戏运行时
 * 热重载直接对文件所做的编辑</p>
 */
public final class ConfigStore {
	public static final int MIN_COUNT = 1;
	/**
	 * Vanilla data-component validation rejects anything above 99
	 * <p>原版数据组件校验会拒绝任何大于 99 的数值</p>
	 */
	public static final int MAX_COUNT = 99;

	private static final Gson GSON = new GsonBuilder()
			.setPrettyPrinting()
			.disableHtmlEscaping()
			.create();
	private static final String FILE_NAME = "custom-stack-size.json";
	private static final Pattern TOKEN = Pattern.compile("[a-z0-9_.\\-]+");
	private static final long WATCH_DEBOUNCE_MS = 400;
	private static final long WATCH_IGNORE_OWN_WRITE_MS = TimeUnit.SECONDS.toMillis(2);

	private static volatile ConfigStore instance;

	private final Path file;
	private final TreeMap<String, Integer> overrides = new TreeMap<>();

	private WatchService watcher;
	private Thread watchThread;
	private volatile long ownWriteTimestampMs;

	public static ConfigStore get() {
		ConfigStore c = instance;
		if (c == null) {
			synchronized (ConfigStore.class) {
				c = instance;
				if (c == null) {
					instance = c = new ConfigStore(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
							.resolve(FILE_NAME));
				}
			}
		}
		return c;
	}

	ConfigStore(Path file) {
		this.file = file;
	}

	Path file() {
		return file;
	}

	// ------------------------------------------------------------------ disk
	// 磁盘读写

	/**
	 * Loads the config (writing the built-in defaults when absent) and applies it
	 * <p>加载配置（文件不存在时写入内置默认值）并应用</p>
	 */
	public void loadOrCreateAndApply() {
		if (!Files.exists(file)) {
			writeStarterExample();
		}
		reloadFromDisk("startup");
	}

	private void writeStarterExample() {
		try {
			writeFile(serialize(DefaultRules.snapshot()));
			CustomStackSizeMod.LOGGER.info("Wrote default config {} ({} rules)", file, DefaultRules.snapshot().size());
		} catch (IOException e) {
			CustomStackSizeMod.LOGGER.error("Could not write {}", file, e);
		}
	}

	/**
	 * Re-reads the file. Applied to the runtime map only when its content actually
	 * differs from what is currently loaded, which makes self-writes no-ops
	 *
	 * <p>Configs written before {@link DefaultRules#VERSION} get the built-in
	 * defaults merged in (user values win) and are rewritten once with the new
	 * version marker, so later deletions are not resurrected</p>
	 *
	 * <p>重新读取该文件。只有当内容与当前已加载的内容确实不同时，
	 * 才会写入运行时映射，因此自身写入不会造成实际变更</p>
	 *
	 * <p>早于 {@link DefaultRules#VERSION} 写入的配置会合并内置默认值
	 * （用户值优先），并带上新的版本标记重写一次，
	 * 这样之后用户删除的条目不会被重新加回来</p>
	 */
	synchronized void reloadFromDisk(String reason) {
		try {
			String json = Files.readString(file, StandardCharsets.UTF_8);
			ParsedConfig parsed = parseConfig(json);
			Map<String, Integer> rules = new TreeMap<>(parsed.rules());
			boolean migrated = false;
			if (parsed.defaultsVersion() < DefaultRules.VERSION) {
				for (Map.Entry<String, Integer> entry : DefaultRules.snapshot().entrySet()) {
					if (!rules.containsKey(entry.getKey())) {
						rules.put(entry.getKey(), ConfigStore.clamp(entry.getValue()));
						migrated = true;
					}
				}
				if (migrated) {
					writeFile(serialize(rules));
					CustomStackSizeMod.LOGGER.info(
							"[{}] Merged {} built-in default rule(s)", reason, DefaultRules.snapshot().size());
				}
			}
			if (rules.equals(overrides) && !migrated) {
				return;
			}
			overrides.clear();
			overrides.putAll(rules);
			StackSizeOverrides.replaceAll(rules);
			CustomStackSizeMod.LOGGER.info("[{}] Loaded {} stack-size rule(s)", reason, rules.size());
		} catch (IOException | RuntimeException e) {
			CustomStackSizeMod.LOGGER.error("Failed to read {} - keeping current rules", file, e);
		}
	}

	synchronized String serialize(Map<String, Integer> rules) {
		JsonObject root = new JsonObject();
		root.addProperty("_about",
				"Custom maximum stack sizes keyed by item id. Edits hot-reload while the game runs. Counts must be "
						+ MIN_COUNT + "-" + MAX_COUNT + ".");
		root.addProperty("_defaultsVersion", DefaultRules.VERSION);
		JsonObject obj = new JsonObject();
		new TreeMap<>(rules).forEach(obj::addProperty);
		root.add("overrides", obj);
		return GSON.toJson(root);
	}

	private synchronized void writeFile(String content) throws IOException {
		Path parent = file.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, content, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
		ownWriteTimestampMs = System.currentTimeMillis();
	}

	record ParsedConfig(Map<String, Integer> rules, int defaultsVersion) {}

	static ParsedConfig parseConfig(String json) {
		TreeMap<String, Integer> out = new TreeMap<>();
		JsonObject root = GSON.fromJson(json, JsonObject.class);
		if (root == null) {
			return new ParsedConfig(out, 0);
		}
		int defaultsVersion = 0;
		if (root.has("_defaultsVersion")) {
			try {
				defaultsVersion = root.get("_defaultsVersion").getAsInt();
			} catch (RuntimeException ignored) {
				// Treat a malformed marker as "old config" and migrate once
				// 把格式错误的版本标记视为“旧配置”，并执行一次迁移
			}
		}
		if (!(root.get("overrides") instanceof JsonObject overridesJson)) {
			return new ParsedConfig(out, defaultsVersion);
		}
		for (Map.Entry<String, JsonElement> entry : overridesJson.entrySet()) {
			JsonElement value = entry.getValue();
			int count;
			try {
				count = value.getAsInt();
			} catch (RuntimeException e) {
				CustomStackSizeMod.LOGGER.warn("Ignoring non-numeric count for '{}'", entry.getKey());
				continue;
			}
			String id = normalizeId(entry.getKey());
			if (id == null) {
				CustomStackSizeMod.LOGGER.warn("Ignoring malformed item id '{}'", entry.getKey());
				continue;
			}
			out.put(id, clamp(count));
		}
		return new ParsedConfig(out, defaultsVersion);
	}

	static Map<String, Integer> parse(String json) {
		return parseConfig(json).rules();
	}

	// --------------------------------------------------------------- mutations
	// 修改操作

	/**
	 * Replaces the whole rule set: validates, persists, applies live
	 *
	 * <p>替换整套规则：先校验，再持久化，最后即时生效</p>
	 *
	 * @return true when the file was successfully persisted / 文件成功持久化时返回 true
	 */
	public boolean replaceAll(Map<String, Integer> newRules) {
		TreeMap<String, Integer> cleaned = new TreeMap<>();
		newRules.forEach((rawId, count) -> {
			String id = normalizeId(rawId);
			if (id != null) {
				cleaned.put(id, clamp(count));
			}
		});

		boolean saved = true;
		synchronized (this) {
			overrides.clear();
			overrides.putAll(cleaned);
			StackSizeOverrides.replaceAll(cleaned);
			try {
				writeFile(serialize(cleaned));
			} catch (IOException e) {
				saved = false;
				CustomStackSizeMod.LOGGER.error("Could not save {}", file, e);
			}
		}
		return saved;
	}

	public synchronized Map<String, Integer> snapshot() {
		return new TreeMap<>(overrides);
	}

	public synchronized int size() {
		return overrides.size();
	}

	// ---------------------------------------------------------------- helpers
	// 辅助方法

	public static int clamp(int value) {
		return Math.max(MIN_COUNT, Math.min(MAX_COUNT, value));
	}

	/** Normalizes to {@code namespace:path}; accepts an omitted namespace (defaults to minecraft)
	 *  Also folds full-width punctuation (：\u3000) so CJK input methods work. Null when malformed
	 *  <p>归一化为 {@code namespace:path}；允许省略命名空间（默认为 minecraft）
	 *  同时会把全角标点（：\u3000）折叠为半角，以便 CJK 输入法正常输入。格式非法时返回 null。</p> */
	public static String normalizeId(String raw) {
		if (raw == null) {
			return null;
		}
		String s = raw.trim().toLowerCase(Locale.ROOT)
				.replace('：', ':')
				.replace('\u3000', ' ')
				.trim();
		int colon = s.indexOf(':');
		String ns = colon < 0 ? "minecraft" : s.substring(0, colon).trim();
		String path = colon < 0 ? s : s.substring(colon + 1).trim();
		if (ns.isEmpty()) {
			ns = "minecraft";
		}
		if (!TOKEN.matcher(ns).matches() || !TOKEN.matcher(path).matches()) {
			return null;
		}
		return ns + ":" + path;
	}

	// ------------------------------------------------------------ hot reload
	// 热重载

	public synchronized void startWatcher() {
		if (watchThread != null) {
			return;
		}
		Path dir = file.getParent();
		try {
			watcher = dir.getFileSystem().newWatchService();
			dir.register(watcher, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_CREATE);
		} catch (IOException e) {
			CustomStackSizeMod.LOGGER.warn("Hot-reload file watcher unavailable: {}", e.toString());
			return;
		}

		watchThread = Thread.ofPlatform()
				.name("custom-stack-size-watcher")
				.daemon(true)
				.unstarted(this::watchLoop);
		watchThread.start();
		CustomStackSizeMod.LOGGER.info("Watching {} for edits", file);
	}

	private void watchLoop() {
		while (!Thread.currentThread().isInterrupted()) {
			try {
				boolean relevant = consumeKey(watcher.take());
				long deadline = System.currentTimeMillis() + WATCH_DEBOUNCE_MS;
				WatchKey extra;
				while ((extra = watcher.poll()) != null || System.currentTimeMillis() < deadline) {
					if (extra != null) {
						relevant |= consumeKey(extra);
					}
					Thread.sleep(60);
				}
				if (relevant && System.currentTimeMillis() - ownWriteTimestampMs > WATCH_IGNORE_OWN_WRITE_MS) {
					reloadFromDisk("HotReload");
				}
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				return;
			} catch (Exception e) {
				CustomStackSizeMod.LOGGER.warn("Config watcher iteration failed: {}", e.toString());
				sleepQuietly(1000);
			}
		}
	}

	/**
	 * @return whether any event concerned this config file / 是否有任何事件涉及这个配置文件
	 */
	private boolean consumeKey(WatchKey key) {
		boolean relevant = false;
		for (WatchEvent<?> event : key.pollEvents()) {
			Object context = event.context();
			if (context != null && FILE_NAME.equals(context.toString())) {
				relevant = true;
			}
		}
		key.reset();
		return relevant;
	}

	private static void sleepQuietly(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
