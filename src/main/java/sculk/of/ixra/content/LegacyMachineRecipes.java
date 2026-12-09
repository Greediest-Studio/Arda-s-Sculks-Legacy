package sculk.of.ixra.content;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import sculk.of.ixra.compat.FfdCompatibility;

/** The machine simulation and recipe viewers share these immutable recipe snapshots. */
public final class LegacyMachineRecipes {
    public static final int UPDATE_INTERVAL_TICKS = 20;
    public enum Kind { ALLOY, RESIN }
    public enum Role { LIQUID, CATALYST, FUEL, GRID, TOOL, RESIN }

    private LegacyMachineRecipes() { }

    /** Resolve current FFD providers lazily, after item registration and provider selection. */
    public static List<Recipe> alloy() {
        List<Recipe> recipes = new ArrayList<>();
        Input fuel = fuel();
        add(recipes, alloyRecipe("alloy_sculkerite", "minecraft:netherite_ingot", "sculk_ingot", fuel));
        add(recipes, alloyRecipe("alloy_sculked_emerald", "minecraft:emerald", "sculked_emerald", fuel));
        return Collections.unmodifiableList(recipes);
    }

    public static List<Recipe> resin() {
        List<Recipe> recipes = new ArrayList<>();
        add(recipes, resinRecipe("resin_deep_granulite", repeated("minecraft:deepslate"), "deep_granulite_stone", 1));
        add(recipes, resinRecipe("resin_polished_deep_granulite", repeated("deep_granulite_stone"), "polished_deep_granulite", 3));
        add(recipes, resinRecipe("resin_compressed_deep_granulite", repeated("polished_deep_granulite"), "compressed_deep_granulite", 2));
        add(recipes, resinRecipe("resin_obsidian", repeated("compressed_deep_granulite"), "minecraft:obsidian", 1));
        String[] bow = repeated("sculkerite_nugget");
        bow[4] = "minecraft:bow";
        add(recipes, resinRecipe("resin_sculk_bow", bow, "sculk_bow", 1));
        return Collections.unmodifiableList(recipes);
    }

    private static void add(List<Recipe> recipes, Recipe recipe) {
        if (recipe != null) recipes.add(recipe);
    }

    private static Recipe alloyRecipe(String id, String reagent, String result, Input fuel) {
        List<Input> inputs = Arrays.asList(input(0, Role.LIQUID, "molten_sculk_bucket"),
                input(1, Role.LIQUID, "molten_iron_bucket"), fuel, input(3, Role.CATALYST, reagent));
        List<ItemStack> outputs = Arrays.asList(stack(result, 1), stack("minecraft:bucket", 2));
        return available(inputs, outputs) ? new Recipe(id, Kind.ALLOY, inputs, outputs, 400) : null;
    }

    private static Recipe resinRecipe(String id, String[] grid, String result, int count) {
        List<Input> inputs = new ArrayList<>();
        for (int slot = 0; slot < grid.length; slot++) inputs.add(input(slot, Role.GRID, grid[slot]));
        inputs.add(input(9, Role.TOOL, "sculkerite_paxel"));
        inputs.add(input(10, Role.RESIN, "sculkresinbrick"));
        List<ItemStack> outputs = Collections.singletonList(stack(result, count));
        return available(inputs, outputs) ? new Recipe(id, Kind.RESIN, inputs, outputs, UPDATE_INTERVAL_TICKS) : null;
    }

    private static boolean available(List<Input> inputs, List<ItemStack> outputs) {
        for (Input input : inputs) if (input.alternatives.isEmpty()) return false;
        for (ItemStack output : outputs) if (output.isEmpty()) return false;
        return true;
    }

    private static String[] repeated(String id) {
        String[] grid = new String[9]; Arrays.fill(grid, id); return grid;
    }

    private static ItemStack stack(String id, int count) {
        // DISABLED removes recipes even if another mod happens to expose a
        // similarly named item. AUTO keeps the effective provider's metadata.
        if (("minecraft:netherite_ingot".equals(id) && FfdCompatibility.isDisabled("netheriteMode"))
                || ("minecraft:deepslate".equals(id) && FfdCompatibility.isDisabled("deepslateMode"))) return ItemStack.EMPTY;
        ItemStack result = FfdCompatibility.resolveItem(LegacyContent.id(id).toString()).copy();
        if (!result.isEmpty()) result.setCount(count);
        return result;
    }

    private static Input input(int slot, Role role, String id) {
        ItemStack expected = stack(id, 1);
        // A tool's item identity is the ingredient; its durability is not a
        // different recipe. JEI and runtime both accept the same worn items.
        if (role != Role.FUEL && !expected.isEmpty() && expected.isItemStackDamageable())
            expected.setItemDamage(OreDictionary.WILDCARD_VALUE);
        return new Input(slot, role, Collections.singletonList(expected), new int[]{0});
    }

    private static Input fuel() {
        return new Input(2, Role.FUEL, Arrays.asList(stack("minecraft:coal", 1),
                new ItemStack(Items.COAL, 1, 1), stack("minecraft:coal_block", 1)), new int[]{500, 500, 1300});
    }

    private static List<ItemStack> copyStacks(List<ItemStack> stacks) {
        List<ItemStack> result = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) result.add(stack.copy());
        return Collections.unmodifiableList(result);
    }

    public static final class Input {
        private final int slot;
        private final Role role;
        private final List<ItemStack> alternatives;
        private final List<Integer> fuelTicks;

        private Input(int slot, Role role, List<ItemStack> candidates, int[] burnTicks) {
            this.slot = slot; this.role = role;
            List<ItemStack> accepted = new ArrayList<>();
            List<Integer> times = new ArrayList<>();
            for (int index = 0; index < candidates.size(); index++) if (!candidates.get(index).isEmpty()) {
                accepted.add(candidates.get(index).copy()); times.add(burnTicks[index]);
            }
            alternatives = Collections.unmodifiableList(accepted);
            fuelTicks = Collections.unmodifiableList(times);
        }

        public int getSlot() { return slot; }
        public Role getRole() { return role; }
        public boolean isConsumed() { return role != Role.TOOL; }
        public int getCount() { return 1; }
        public List<ItemStack> getStacks() { return copyStacks(alternatives); }
        public boolean matches(ItemStack actual) { return matchingAlternative(actual) >= 0; }
        public int getFuelTicks(ItemStack actual) {
            int index = matchingAlternative(actual);
            return index < 0 || role != Role.FUEL ? 0 : fuelTicks.get(index);
        }

        private int matchingAlternative(ItemStack actual) {
            if (actual.isEmpty() || actual.getCount() < getCount()) return -1;
            for (int index = 0; index < alternatives.size(); index++) {
                ItemStack expected = alternatives.get(index);
                if (actual.getItem() == expected.getItem()
                        && (expected.getMetadata() == OreDictionary.WILDCARD_VALUE || actual.getMetadata() == expected.getMetadata())) {
                    if (role == Role.LIQUID && expected.getItem() instanceof net.minecraftforge.fluids.UniversalBucket) {
                        net.minecraftforge.fluids.FluidStack fluid = net.minecraftforge.fluids.FluidUtil.getFluidContained(expected);
                        if (fluid == null || !fluid.isFluidStackIdentical(net.minecraftforge.fluids.FluidUtil.getFluidContained(actual))) continue;
                    }
                    return index;
                }
            }
            return -1;
        }
    }

    public static final class Recipe {
        private final String id;
        private final Kind kind;
        private final List<Input> inputs;
        private final List<ItemStack> outputs;
        private final int duration;

        private Recipe(String id, Kind kind, List<Input> inputs, List<ItemStack> outputs, int duration) {
            this.id = LegacyContent.id(id).toString(); this.kind = kind;
            this.inputs = Collections.unmodifiableList(new ArrayList<>(inputs));
            this.outputs = copyStacks(outputs); this.duration = duration;
        }

        public String getId() { return id; }
        public Kind getKind() { return kind; }
        public List<Input> getInputs() { return inputs; }
        public List<Input> getGrid() {
            List<Input> grid = new ArrayList<>();
            for (Input input : inputs) if (input.role == Role.GRID) grid.add(input);
            return Collections.unmodifiableList(grid);
        }
        public List<ItemStack> getOutputs() { return copyStacks(outputs); }
        public int getDurationTicks() { return duration; }
        public boolean isLiquidOrderIndependent() { return kind == Kind.ALLOY; }

        /** Fuel is checked only on ignition; an already burning furnace needs no fresh fuel. */
        public boolean matchesInventory(IInventory inventory) {
            if (kind == Kind.ALLOY && !(inputs.get(0).matches(inventory.getStackInSlot(0)) && inputs.get(1).matches(inventory.getStackInSlot(1))
                    || inputs.get(0).matches(inventory.getStackInSlot(1)) && inputs.get(1).matches(inventory.getStackInSlot(0)))) return false;
            for (Input input : inputs) {
                if (input.role == Role.FUEL || kind == Kind.ALLOY && input.role == Role.LIQUID) continue;
                if (!input.matches(inventory.getStackInSlot(input.slot))) return false;
            }
            return true;
        }

        public int getFuelTicks(ItemStack actual) {
            for (Input input : inputs) if (input.role == Role.FUEL) return input.getFuelTicks(actual);
            return 0;
        }

        /** Preserve reusable tools and fuel; ignition owns the latter's consumption. */
        public void consumeInputs(IInventory inventory) {
            for (Input input : inputs) if (input.isConsumed() && input.role != Role.FUEL)
                inventory.getStackInSlot(input.slot).shrink(input.getCount());
        }
    }
}
