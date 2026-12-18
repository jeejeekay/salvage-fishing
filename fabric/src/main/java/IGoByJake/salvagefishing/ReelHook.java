package IGoByJake.salvagefishing;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A stand-in bobber handed to the rod for one reel-in after a dive catch: the rod's own "reel in" code runs, calls
 * {@link #retrieve}, gets the wear the catch asked for, and wears itself however that rod does it. Vanilla's rod
 * just takes the damage and can break; Aquaculture's rods never break (a worn-out rod keeps its hook, bait, line
 * and bobber) and their iron / diamond hooks can skip the wear. Never added to the world.
 *
 * <p>Making it sets the angler's bobber to this one (that is how a rod knows it is reeling in); the caller puts the
 * real bobber back afterwards.
 */
final class ReelHook extends FishingHook {
    private final int damage;
    private boolean reeled;

    ReelHook(Level level, ServerPlayer angler, int damage) {
        super(net.minecraft.world.entity.EntityTypes.FISHING_BOBBER, level);
        this.damage = damage;
        this.setPos(angler.getX(), angler.getY(), angler.getZ());
        this.setOwner(angler);
    }

    @Override
    public int retrieve(ItemStack rod) {
        this.reeled = true;
        this.discard();
        return this.damage;
    }

    /** Did the rod reel in (and so wear itself)? */
    boolean reeled() {
        return this.reeled;
    }
}
