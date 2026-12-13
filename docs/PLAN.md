# Sturdy Vault — implementation plan

A multiblock item storage for NeoForge 1.21.1, built to work as cheaply as possible with Create 6's packager logistics, smart observer, threshold switch and vanilla comparators.

This plan records the decisions made so far, why they were made, and what is still open. File references point at Create's source on branch `mc1.21.1/dev` (commit `1526635f`, mod version 6.0.11) unless stated otherwise.

---

## 1. Targets

| Item | Value |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | compile against 21.1.227, dev runs on 21.1.234 (Create 6.0.11 itself builds against 21.1.219) |
| Java | 21 |
| Mappings | Parchment 2024.11.17 (same as Create) |
| Create | build against 6.0.11; declare a range such as `[6.0.7,6.1)` only after testing the oldest version (the mixin target and `DefaultUnpackingHandler` were unchanged from 6.0.7 to dev when checked) |
| Mixin helpers | MixinExtras (ships with NeoForge 21.1) |
| Mod id | `createsturdystorage` (package `io.github.nbcss.sturdystorage`) |

---

## 2. Gameplay rules (decided)

- **Multiblock like Create's item vault.** Blocks combine into a horizontal cuboid: width 1–3, length up to 3 × width. So 1×1×3, 2×2×6 and 3×3×12 are the largest shapes. Copy Create's shape rules (`ItemVaultBlockEntity.getMaxLength(radius)` = radius × 3, max width 3).
- **Storage is a map from item type to count ("dynamic slots"),** not fixed slots. A type is an item plus its exact data components.
- **Two caps, both per block and added up across the structure:**
  - **Types:** 20 per block.
  - **Units:** 2,560 per block (64 × 20 × 2). Units work like bundle weight:
    `unitsPerItem = ceilDiv(64, maxStackSize)` → stack 64 (or 99) = 1 unit, stack 16 = 4 units, stack 1 = 64 units.
  - Example: a 3×3×12 vault (108 blocks) holds 2,160 types and 276,480 units.
- **No GUI,** like Create's vault. Contents are reached through item IO, the packager and stock ticker.
- **Breaking a block drops nothing unless the remaining structure can't hold everything** (see §8).

---

## 3. Decisions and the reasons for them

| Decision | Why |
|---|---|
| The map lives in the **controller** block entity only | One place to look up and update; O(1) cap checks; NBT stored once instead of per block. |
| Expose **only `IItemHandler`** (`Capabilities.ItemHandler.BLOCK`) on every block, all returning the controller's **one** handler instance | The packager, funnels, smart observer, threshold switch and comparator code all read `IItemHandler`. Skipping it gives no speed-up and breaks all of them. |
| The handler **extends Create's `VersionedInventoryWrapper`** (a public, non-final class) | Create's packager (`PackagerBlockEntity.getAvailableItems`), smart observer and threshold switch all skip work entirely while the wrapper's id and version are unchanged. Only Create's own vault gets this today. |
| **Register an `UnpackingHandler`** for the block | Create's `DefaultUnpackingHandler` caps an existing slot at one stack, so packages fail to unpack into slots holding ≥ 64. Our handler does an all-or-nothing O(≤9) check against the caps. |
| **Register an `InventoryIdentifier.Finder`** returning `Bounds` of the structure | Several packagers or stock links on different faces of one vault are then recognised as the same inventory. |
| **Comparator signal is computed from cached totals** and its block updates are coalesced (§7.3) | Create's vault re-reads every slot and pokes every surface neighbour on every change. |
| **Threshold switch gets a compat entry through one small mixin** (§7.2) | Without it the switch clamps each slot to one stack and reads far too low. |
| **NBT: one list in the controller, `{id, count:int, components}` per type, no `Slot` field** | About 41 bytes per type versus about 52 for a Create vault slot entry, and stored once instead of per block. Strictly no larger than Create's vault for the same contents. |
| **Encode NBT only when the chunk saves** | Unlike Sophisticated Storage, which re-saves on every change. Mark the chunk dirty with `level.blockEntityChanged(pos)`, not `setChanged()` (see §6). |
| **Contents are never synced to the client** | No GUI needs them. Update packets carry only structure data. |

### Rejected

| Idea | Why not |
|---|---|
| Mixin to build Create's `InventorySummary` in O(1) | `submitNewArrivals` mutates the previous summary (`before.add(stack, -count)`) and `InventorySummary.add()` doesn't clear its `stacksByCount` cache, so a shared, incrementally kept summary would be corrupted. With a versioned wrapper the rebuild only happens when contents change anyway. |
| No capabilities, packager-only IO | The packager itself reads `IItemHandler`; no gain. |
| `ThresholdSwitchObservable` for the switch | `getCurrentValue()` gets no filter, so the switch's item filter would be ignored. It also bypasses the version check. |
| Per-block maps (contents split across blocks like Create's vault) | Splitting gets simpler, but inserts must pick a block and every read walks all blocks. |

---

## 4. Architecture

```
SturdyVaultBlock               block; hasAnalogOutputSignal, onRemove → break handling
SturdyVaultBlockEntity         every part; controller holds the storage
  implements IMultiBlockEntityContainer.Inventory (Create)   → ConnectivityHandler.formMulti / splitMulti
SturdyStorage                  pure-Java core: map, slot table, totals, caps (no Level access)
SturdyVaultInventory           extends VersionedInventoryWrapper; IItemHandler view of SturdyStorage
SturdyStorageCodec             NBT codec with int counts
SturdyUnpackingHandler         Create UnpackingHandler
SturdyVaultThresholdCompat     Create ThresholdSwitchCompat
mixin/ThresholdSwitchBlockEntityMixin
```

Registration (common setup / capability event):
- `RegisterCapabilitiesEvent`: `Capabilities.ItemHandler.BLOCK` for the block entity type → `controller.inventory` (or `null` if the controller isn't loaded).
- `UnpackingHandler.REGISTRY.register(block, SturdyUnpackingHandler.INSTANCE)`.
- `InventoryIdentifier.REGISTRY.register(block, finder)`; the finder returns `new InventoryIdentifier.Bounds(structureBox)`.

---

## 5. Storage core (`SturdyStorage`)

### Data

```java
final class SturdyStorage {
    // item + components → entry. Hash strategy: ItemStack.hashItemAndComponents / ItemStack.isSameItemSameComponents
    final Object2ObjectOpenCustomHashMap<ItemStack, Entry> byKey;
    Entry[] slots;          // stable slot index → entry; null = hole
    int slotCount;          // highest used index + 1
    final IntSortedSet holes;   // reusable indices below slotCount

    long usedUnits;  int usedTypes;
    long capUnits;   int capTypes;   // blocks × 2560, blocks × 20
}

final class Entry {
    final ItemStack stack;  // the shared stack; its count is the stored amount (may exceed max stack size)
    final int unitsPerItem; // ceilDiv(64, stack.getMaxStackSize()), computed once
    final int slot;
}
```

- **Every change goes through one method**, e.g. `applyDelta(Entry/ItemStack, int delta)`. It updates `usedUnits`/`usedTypes`, the slot table and the map, then calls `onChanged()`, which:
  1. increments the wrapper version (`incrementVersion()`),
  2. marks the chunk dirty (`level.blockEntityChanged(controllerPos)`),
  3. sets `comparatorDirty = true`.
  
  No code path may change the map without going through it. That includes the unpacking handler, structure merges and splits, and any future GUI or contraption code. A missed version bump makes the packager, observer and switch show stale contents indefinitely.
- **Slots are stable while a type is present.** A removed type leaves a hole; new types reuse the lowest hole first. When the top slot empties, `slotCount` shrinks.
- **Overfull state:** if, after loading, `usedUnits > capUnits` or `usedTypes > capTypes` (config change, an item's max stack size changed by a datapack or mod update, or `setStackInSlot` misuse), refuse inserts and allow extraction. Never delete items.

### `IItemHandler` semantics (`SturdyVaultInventory`)

| Method | Behaviour |
|---|---|
| `getSlots()` | `slotCount + 1`: the used range plus one trailing empty slot for new types. |
| `getStackInSlot(i)` | The entry's shared stack (no copy, so no allocation), or `ItemStack.EMPTY`. Count may exceed 64. |
| `insertItem(i, stack, sim)` | If slot `i` holds the same type, or is empty **and** that type isn't stored elsewhere **and** `usedTypes < capTypes`: accept `min(count, (capUnits − usedUnits) / unitsPerItem)`. Otherwise return the stack unchanged. (Refusing a duplicate type in an empty slot is fine: `ItemHandlerHelper.insertItem` / `insertItemStacked` loop over all slots and reach the owning slot.) |
| `extractItem(i, amount, sim)` | At most `min(amount, count, maxStackSize)` per call, like Sophisticated Storage. Must respect `amount` exactly: the smart observer and the packager both rely on simulated extracts. |
| `getSlotLimit(i)` | Occupied: `count + freeUnits / unitsPerItem`. Empty: `freeUnits` (64-stack items), or `0` if the type cap is full. O(1). |
| `isItemValid` | `true` (optional blacklist later). |
| `setStackInSlot` | Replace the entry and recompute totals. May leave the storage overfull; never voids items. |

Changing `getSlots()` during a caller's loop is safe: the slot removed is always the last one, and a new trailing slot appears after the one just filled.

### Unpacking handler

```
unpack(level, pos, state, side, items, orderContext, simulate):
    storage = controller storage (fail if not loaded)
    group items by type (≤ 9 stacks)
    newTypes  = groups whose type isn't stored yet
    needUnits = Σ count × unitsPerItem
    if usedTypes + newTypes > capTypes or usedUnits + needUnits > capUnits: return false
    if !simulate: applyDelta for each group (one onChanged() at the end)
    return true
```

All-or-nothing, matching Create's default handler.

---

## 6. Persistence and sync

- **Controller NBT:** `Items: [{id, count, components?}]` via a codec built like Sophisticated Core's `OVERSIZED_ITEM_STACK_CODEC`: vanilla's `id` and `components` fields, with `count` as `Codec.INT` instead of the 1–99 range. No `Slot` field; slot indices are rebuilt on load (a reload gives the wrapper a new id anyway, which forces one rescan).
- **Other parts:** only the structure fields Create's `ConnectivityHandler` needs (controller position, width, length).
- **On load:** recompute `unitsPerItem`, `usedUnits` and `usedTypes` from the list; set the overfull flag if needed.
- **Marking dirty:** use `level.blockEntityChanged(pos)`. `BlockEntity.setChanged()` also calls `level.updateNeighbourForOutputSignal`, which would fire comparator updates on every change and defeat §7.3. Create's vault does the same.
- **Client:** `getUpdateTag` / update packets contain structure data only.

---

## 7. Redstone integration

### 7.1 Smart observer — works without extra code

What Create does (`SmartObserverBlockEntity.tick`, every tick):
- Re-fetches the item handler every 64 ticks or when the faced block updates.
- If the `VersionedInventoryWrapper` id and version are unchanged, it keeps its previous signal and does no work.
- Otherwise it simulates an extract through `ItemHelper.extract`: per slot, `min(remaining, maxStackSize)`, up to the filter amount (99 by default), stopping early once enough matching items are found.

Requirements on our side: the version bump discipline (§5) and an exact simulated `extractItem`. Counts above 64 don't matter.

### 7.2 Threshold switch — needs one mixin

What Create does (`ThresholdSwitchBlockEntity.updateCurrentLevel`, every 10 ticks):
- If the target block entity is a `ThresholdSwitchObservable`, it uses that and nothing else (rejected, §3).
- If the wrapper version is unchanged, it keeps the last value.
- Otherwise, for every slot: `space` from the first entry in the private static `COMPAT` list whose `isFromThisMod(be)` matches, else `min(maxStackSize, getSlotLimit(slot))`. Slots with `space == 0` are skipped. It sums `space` into the max, sums the counts of filter-matching stacks into the level, then `clamp(level, 0, max)`.

Without compat, one block holding 2,560 cobblestone in one slot plus 19 empty slots reads 1,280, and thresholds above that never trigger.

**Mixin:** prepend our compat to `COMPAT` (`List.of(a, b, c)` in `<clinit>`):

```java
@Mixin(ThresholdSwitchBlockEntity.class)
abstract class ThresholdSwitchBlockEntityMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
        target = "Ljava/util/List;of(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;"))
    private static List<ThresholdSwitchCompat> createsturdystorage$addCompat(List<ThresholdSwitchCompat> original) {
        List<ThresholdSwitchCompat> list = new ArrayList<>(original.size() + 1);
        list.add(SturdyVaultThresholdCompat.INSTANCE); // first, so findFirst() stops on it for our blocks
        list.addAll(original);
        return List.copyOf(list);
    }
}
```

Putting ours first also means only one `instanceof` check per slot for our blocks, instead of Create's three registry-id lookups.

**Compat:**
- `isFromThisMod(be)`: `be instanceof SturdyVaultBlockEntity`.
- `getSpaceInSlot(inv, slot)`:
  - occupied slot → its count;
  - hole → 0 (skipped by the switch);
  - trailing slot → `freeUnits` (as 64-stack items).

The max is then total stored + free units, which is never less than what any single item could reach, so nothing is clamped. The 0–5 fill display stays roughly right.

Cost per rescan is O(slots), and slots ≈ types in use, not 20 per block.

### 7.3 Vanilla comparator

- `SturdyVaultBlock.hasAnalogOutputSignal` → `true`; `getAnalogOutputSignal` (any part) → the controller's cached signal.
- **Signal:** vanilla's formula on the units fill fraction:
  `f = usedUnits / capUnits; signal = f == 0 ? 0 : floor(f × 14) + 1` (same as `Mth.lerpDiscrete(f, 0, 15)`).
- **Updates are coalesced:** changes only set `comparatorDirty`. In the controller's server tick, if dirty: recompute; **only if the 0–15 value changed**, walk the structure's surface and notify neighbours. Reuse the surface-only walk from Create's `ItemVaultBlockEntity.updateComparators` / `updateComaratorsInner`, including the read-through-solid-block case (write our own copy; theirs is not API).
- Trade-off: up to one tick of delay versus vanilla. In exchange, a busy vault does no comparator work at all unless the signal level changes.

---

## 8. Multiblock form, split and break

Use Create's `ConnectivityHandler.formMulti` / `splitMulti` with `IMultiBlockEntityContainer.Inventory`. `splitMulti` only redistributes fluids, so items need our own handling.

- **Merge** (blocks added, or two structures joined): move all entries from the absorbed controllers into the new controller. Caps add up and identical types merge, so it always fits. One `onChanged()` at the end; the new structure gets a new wrapper (new id → one rescan by observers).
- **Break or split** (`SturdyVaultBlock.onRemove`):
  1. take the whole map out of the old controller;
  2. let `splitMulti` re-form the remaining parts (they start empty);
  3. re-insert the entries into the resulting structures in a deterministic order, up to each structure's caps;
  4. drop what's left at the broken block as item entities of at most one max stack each.
  
  Overflow is at most the lost block's share: 2,560 units (~40 stacks), or whole types when the type cap shrinks.
- **Stale handler references:** Create's behaviours look the capability up directly instead of using NeoForge's capability cache, so `level.invalidateCapabilities` doesn't reach them. A smart observer may keep the old wrapper for up to 64 ticks unless the faced block gets a block update. Make sure re-forming updates the block state of every part (Create's vault does this through its shape properties). Also call `level.invalidateCapabilities(pos)` for every part, for mods that do cache.

---

## 9. Optional / later

- **Contraptions.** Create's vault registers a `MountedItemStorageType` (`ItemVaultMountedStorageType` / `ItemVaultMountedStorage extends WrapperMountedItemStorage<ItemStackHandler>`). We'd need our own `MountedItemStorage` (it `implements IItemHandlerModifiable`) with our codec, and a plan for a contraption that captures only part of a structure. Until then, consider making the block non-movable (check the exact name of Create's non-movable block tag before relying on it).
- **Goggle tooltip** (types used / units used): needs two throttled synced ints.
- **Packager extract mixin.** `PackagerBlockEntity.attemptToSend` simulates `extractItem(slot, …)` on every slot for each of the 9 package slots, then compares the item. Our simulated extract is already O(1) and slots ≈ types, so only add a `@WrapOperation` fast reject if profiling shows it matters.
- **Configurable caps** (server config): the overfull state (§5) already covers lowering them.

---

## 10. Open questions

1. **Comparator fill:** units only (current plan), or `max(units fraction, types fraction)` so a type-full vault reads 15?
2. **Items with components:** every distinct component set uses its own type slot (current plan). OK for enchanted tools, filled shulkers, etc.?
3. **Break overflow:** drop on the ground (current plan), or keep it in the broken block's item?
4. **Contraptions in v1:** support moving, or make the block non-movable?
5. **Vertical structures:** follow Create's vault rules (current plan), or allow vertical columns?
6. **Item blacklist:** allow everything (current plan, like Create's vault)?

---

## 11. Milestones

| # | Work | Done when |
|---|---|---|
| 0 | Project setup: NeoForge MDK, Create + Registrate + Flywheel/Ponder deps as Create needs, Parchment, mixin config | Dev client starts with Create loaded |
| 1 | `SturdyStorage` + codec, pure Java | JUnit: unit math (64/16/1/99 stacks), both caps, holes and slot reuse, overfull, codec round-trip, encoded size ≤ Create vault encoding for the same contents |
| 2 | Block, block entity, multiblock forming, capability registration, NBT, structure-only sync, original textures and models | Shapes up to 3×3×12 form; contents survive save/reload |
| 3 | `SturdyVaultInventory` (`VersionedInventoryWrapper` subclass), single mutation path | Funnels/hoppers in and out; version changes on every change and only then |
| 4 | Create logistics: `UnpackingHandler`, `InventoryIdentifier` | Packages unpack into types holding thousands; stock ticker orders work; two packagers on one vault aren't double-counted |
| 5 | Redstone: comparator (coalesced), threshold switch mixin + compat, smart observer check | Switch with a filter reads above 1,280 and triggers correctly; observer detects items; comparator matches the fill and updates only on level change |
| 6 | Break/split/merge handling, overfull on load | No item loss or duplication when breaking any block of a full 3×3×12; overflow drops correctly |
| 7 | Optional items from §9 as decided | — |
| 8 | Benchmark against Create's vault with the same contents | See §12 |

---

## 12. Testing and benchmarks

**Automated:** JUnit for the core (milestone 1); NeoForge GameTests for capability behaviour, unpacking, comparator values and break/merge cases.

**In game (with spark profiler):**
- A 3×3×12 vault with ~2,000 types under steady packager traffic (e.g. 20 packages/s in and out). Compare against a Create vault holding the same contents:
  - `PackagerBlockEntity.getAvailableItems` time;
  - threshold switch and smart observer time with 5 of each attached;
  - comparator update cost per second.
- Idle check: with no changes, the packager, observer and switch should do no slot scans at all (version unchanged).
- Save/reload a full vault; check the region file size against a Create vault with the same contents.

---

## 13. Create source references

All under `src/main/java/com/simibubi/create/`:

| File | Why it matters |
|---|---|
| `foundation/blockEntity/behaviour/inventory/VersionedInventoryWrapper.java` | Class to extend; `incrementVersion()`, id from a static counter |
| `foundation/blockEntity/behaviour/inventory/VersionedInventoryTrackerBehaviour.java` | How readers skip unchanged inventories |
| `foundation/blockEntity/behaviour/inventory/CapManipulationBehaviourBase.java` | When readers re-fetch the capability (every 64 ticks, on neighbour change) |
| `content/logistics/packager/PackagerBlockEntity.java` | `getAvailableItems` (cached only for versioned wrappers), `attemptToSend` extraction loop |
| `api/packager/unpacking/UnpackingHandler.java`, `impl/unpacking/DefaultUnpackingHandler.java` | Unpacking API; the one-stack-per-slot limit |
| `api/packager/InventoryIdentifier.java` | `Finder`, `Bounds` |
| `api/connectivity/ConnectivityHandler.java`, `foundation/blockEntity/IMultiBlockEntityContainer.java` | Multiblock forming/splitting |
| `content/logistics/vault/ItemVaultBlock.java`, `ItemVaultBlockEntity.java` | Shape rules, capability registration, surface-only comparator updates |
| `content/redstone/thresholdSwitch/ThresholdSwitchBlockEntity.java`, `compat/thresholdSwitch/ThresholdSwitchCompat.java` | Mixin target and compat interface |
| `content/redstone/smartObserver/SmartObserverBlockEntity.java`, `foundation/item/ItemHelper.java` | Observer logic, `extract`, `calcRedstoneFromInventory` |
| `api/contraption/storage/item/MountedItemStorageType.java`, `MountedItemStorage.java`, `content/logistics/vault/ItemVaultMountedStorage*.java` | Contraption support (later) |

Sophisticated Core (`1.21.x`): `util/CodecHelper.java` (`OVERSIZED_ITEM_STACK_CODEC`) and `inventory/InventoryHandler.java` as prior art for oversized stacks.
