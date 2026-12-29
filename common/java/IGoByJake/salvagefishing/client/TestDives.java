package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveSpace;
import IGoByJake.salvagefishing.DiveStart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Dives made up on the client for trying a game out without fishing (the test command opens them). Nothing is sent
 * to the server and nothing is caught for real. Mode: {@code void} (the void game).
 */
public final class TestDives {
    private TestDives() {
    }

    public static boolean known(String mode) {
        return "void".equals(mode);
    }

    /** A void field laid out as the server lays one out, with vanilla fish and End things in it. */
    public static DiveStart start(String mode, long seed) {
        Random r = new Random(seed);
        Item[] swimming = {Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH};
        Item[] drifting = {Items.ENDER_PEARL, Items.CHORUS_FRUIT, Items.POPPED_CHORUS_FRUIT, Items.SHULKER_SHELL, Items.END_STONE, Items.OBSIDIAN};
        List<ItemStack> stacks = new ArrayList<>();
        List<float[]> pos = new ArrayList<>();
        for (DiveSpace.Spot s : DiveSpace.layout(r, 0, true, true)) {
            Item[] from = s.swims() ? swimming : drifting;
            stacks.add(new ItemStack(from[r.nextInt(from.length)]));
            pos.add(s.p());
        }
        // no snail in vanilla: a nautilus shell stands in for one, riding end stone or obsidian by turns
        for (DiveSpace.Spot s : DiveSpace.riders(seed, r, r.nextInt(2))) {
            stacks.add(new ItemStack(Items.NAUTILUS_SHELL));
            pos.add(s.p());
        }
        return new DiveStart(-1, seed, mode, new int[8], stacks, pos);
    }
}
