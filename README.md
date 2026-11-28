# Custom Stack Size

**English** | [简体中文](README.zh-CN.md)

Author: **Daosenyuxia** · [GitHub](https://github.com/Daosenyuxia)

A **Minecraft 26.3** Fabric mod that changes the maximum stack size of any item—vanilla or modded—directly in game.
For example, make the **Totem of Undying** stack to 64, or set **Shulker Boxes** to 64.
Changes apply **immediately after saving; no restart or world reload is required**.

---

## Features

### In-game config screen

- Open the config screen through **Mod Menu** and search, add, edit, and delete rules live.
- The rule list supports **double-click to edit**, **× at the end of a row to delete**, mouse-wheel scrolling,
  and a **draggable scrollbar** on the right.
- **Save & Apply** takes effect immediately; **Cancel** discards unsaved changes.

### Item search

- A live suggestion popup appears while typing an item ID or name, with **Tab completion**, **↑ / ↓ selection**,
  and **Enter to confirm**.
- **Fuzzy search in English and Chinese**: IDs, English names, and Chinese names all support
  subsequence/skipped-character matching. For example, `totemundying`, `undying`, `图腾`, and `不死图腾`
  all find the Totem of Undying.
- Space-separated keywords work in any order, e.g. `totem undying` or `tnt 矿车`.
- Results are ranked by relevance: **exact > prefix > word start > substring > subsequence**.
  Exact IDs come first, with up to 40 results.
- Technical/legacy items without a localized name or a GUI model are hidden from suggestions so regular players
  do not see broken names or missing textures. They can still be added by typing their **full ID**.

### Item icons and layout

- Every row in the rule list and the suggestion popup shows a **16×16 item icon**.
- The **item name** is on top (normal weight, bright), and the **full ID** is underneath (native size, dimmed).
- The full ID is rendered at **1:1 native size**, never fractionally scaled, so text stays crisp and undistorted.
- Icons have no dark backing plate; transparent pixels show the panel background. Unknown items use a `?` placeholder.
- Icons also appear on the title screen (using a minimal GUI stack carrying only `ITEM_MODEL`);
  if a model is unavailable, the row falls back to `·`.

### Built-in default rules

- Around **100 default rules** are generated on first launch.
- Default stack sizes match **Stackable Items MOD**:
  - **64**: Totem of Undying, Ender Pearl, Egg, Snowball, all buckets, beds, banners, potions.
  - **16**: Elytra, Cake, minecarts, saddles/horse armor, boats and chest boats.
- Additionally, **all shulker boxes** (plain + 16 colors) default to **64**.

### Third-party mod compatibility

- Any ID registered in the item registry can be configured, including items registered later by other mods.
- The item index rebuilds when the registry size changes, so it does not depend on Fabric entrypoint order.
- Live search, icons, and localized names work for modded items too.

### Hot reload and client/server support

- Clicking **Save & Apply** in the config screen applies changes immediately.
- You can also edit `config/custom-stack-size.json` with a text editor; the file watcher reloads it automatically.
- Works on both client and server; dedicated servers are supported as well.

---

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | `~26.3` |
| Fabric Loader | `>=0.20.1` |
| Java | `>=25` |
| Fabric API | `0.167.0+26.3` (required) |
| Mod Menu | `21.0.1` (optional, recommended; provides the config screen) |

Mod Menu is optional: you can also edit the JSON config file directly.

## Installation

1. Install Fabric Loader 0.20.1+ and Minecraft 26.3.
2. Put the mod jar into `.minecraft/mods`.
3. (Recommended) Install [Mod Menu](https://modrinth.com/mod/mod-menu) 21.0.1.

## Building

```bash
./gradlew build          # Windows: gradlew.bat build or sh gradlew build
```

The output is `build/libs/custom-stack-size-<version>.jar` (use the one without the `-sources` suffix).

---

## Usage

### Option 1: In-game config screen

1. In a world, press `Esc` → **Mods** (Mod Menu) → find **Custom Stack Size**.
2. Click the gear icon in the top-right corner to open the config screen.
3. In the **Add / edit override** row, enter an item ID and a stack size (1–99):
   - The suggestion list supports fuzzy search, Tab completion, ↑/↓ selection, and Enter to confirm.
   - The namespace can be omitted: `totem` completes to `minecraft:totem_of_undying`.
   - Each row shows an icon, the name above, and the full ID below.
4. Click **Add** to create a rule (adding the same ID again overwrites its value).
5. Click **Save & Apply** to apply immediately; **Cancel** discards the changes.

Existing rules can be **double-clicked** to load into the editor, or deleted with the red **×** at the end of a row.

### Option 2: Edit the config file directly

The config file lives at `.minecraft/config/custom-stack-size.json`:

```json
{
  "_about": "Custom maximum stack sizes keyed by item id. ...",
  "_defaultsVersion": 1,
  "overrides": {
    "minecraft:totem_of_undying": 64,
    "minecraft:shulker_box": 64,
    "mymod:some_ingot": 32
  }
}
```

- Keys can be full IDs or omit `minecraft:`.
- Invalid keys and out-of-range values are cleaned up and logged on load.
- The file is hot-reloaded about half a second after saving (with debounce and self-write filtering).
- `_defaultsVersion` is the default-rule merge marker:
  - A legacy config without the marker receives missing defaults on first launch; **existing user values win**.
  - After merging, the marker is written as `1`, so defaults deleted later are not re-added automatically.

## Default rules at a glance

| Items | Default stack |
| --- | --- |
| Totem of Undying, Ender Pearl, Egg, Snowball | 64 |
| Empty bucket and all fish/milk/lava/water/powder-snow buckets | 64 |
| 16 colored beds, 16 colored banners | 64 |
| Regular / lingering / splash potions | 64 |
| **Plain + 16 colored shulker boxes** | **64** |
| Elytra, Cake | 16 |
| Minecart, chest/furnace/hopper/TNT/command-block minecart | 16 |
| Saddle, leather/iron/golden/diamond horse armor | 16 |
| Nine wooden boats plus bamboo raft, and their chest variants | 16 |

## How it works

- Mixin injections into the 26.3 stack-size query points:
  - `ItemInstance#getMaxStackSize()` (the default entry used when an `ItemStack` calculates its limit).
  - `Item#getDefaultMaxStackSize()`.
- When a rule matches, the configured value is returned directly; everything else stays vanilla.
- The mod reads a **live in-memory map** instead of re-registering items, so stacks already in inventories
  receive the new limit immediately.
- On startup and after hot reloads, the effective value of each rule is written to the log:
  `Self-check: ... effectively stacks to N`.
  If another stack-size mod overrides the same item, a WARN is logged instead of failing silently.

## Notes

- **Maximum is 99**: the 26.x `MAX_STACK_SIZE` data component caps stacks at 1–99; both the UI and config clamp to it.
- **Shulker boxes default to 64**: multi-slot containers stacked above 1 can cause overlapping, item loss, or
  duplication in vanilla container interactions. Evaluate the risk on multiplayer/servers; delete or lower the
  rules if you do not want this behavior.
- **Other container items**: shulker boxes, bundles, and similar multi-slot containers stacked above 1 are
  outside normal vanilla behavior.
- **Multiplayer**: install the same mod and keep matching configs on client and server so crafting/pickup
  limits agree.
- **Third-party items**: if another stack-size mod also overrides an item, trust the `Self-check` warning in the log.
- **Suggestion filtering**: items without a localized name or GUI model are hidden from suggestions,
  but full IDs can still be added manually; existing rules are not hidden.

## Changelog

### 1.0.0

First public release, containing all previous development iterations:

- **Minecraft 26.3 / Fabric** support: Fabric Loader 0.20.1+, Fabric API 0.167.0+26.3, Java 25.
- **In-game config screen**: Mod Menu entrypoint, add/edit/delete rules, Save & Apply, Cancel, status messages.
- **Item search**: suggestion popup, Tab/↑↓/Enter controls, English/Chinese fuzzy matching, space-separated
  keywords, relevance ranking.
- **Item icons and two-line layout**: 16×16 icons, name above, full ID at native size below, transparent
  background, title-screen fallback.
- **Rule list scrollbar**: click the track or drag the thumb; the thumb now reaches the very top and bottom.
- **Third-party mod compatibility**: the item index rebuilds from registry size, so late-registered modded items
  are searchable and configurable.
- **English-locale name fix**: corrected the language probe and switched the popup to live translation.
- **Technical item filtering**: items without a localized name or GUI model no longer appear in suggestions.
- **Legacy config migration**: `_defaultsVersion` marker merges missing defaults once; user values win.

## License

MIT — see `LICENSE`.
