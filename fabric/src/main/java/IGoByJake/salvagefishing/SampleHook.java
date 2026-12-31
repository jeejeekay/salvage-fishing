package IGoByJake.salvagefishing;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A stand-in bobber used only to fill the shaft: never added to the world, has no owner (so nothing that acts on
 * the angler, like taking a bucket, runs while sampling), and reports the real bobber's open-water state so
 * treasure works as it does for normal fishing.
 */
final class SampleHook extends FishingHook {
    private final boolean openWater;

    SampleHook(FishingHook real) {
        this(real.level(), real.position(), real.isOpenWaterFishing());
    }

    SampleHook(Level level, Vec3 pos, boolean openWater) {
        super(net.minecraft.world.entity.EntityTypes.FISHING_BOBBER, level);
        this.openWater = openWater;
        this.setPos(pos.x, pos.y, pos.z);
    }

    @Override
    public boolean isOpenWaterFishing() {
        return this.openWater;
    }
}
