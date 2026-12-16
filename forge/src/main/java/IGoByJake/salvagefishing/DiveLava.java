package IGoByJake.salvagefishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where things go in a lava dive (see {@link DiveCourse#isLava}). The server asks for the places and puts a catch
 * in each; the places come back as the numbers the start message carries for an entry (see {@link DiveStart}).
 * <ul>
 *   <li><b>Swimmers</b> go round loops ({@link DivePath}): rounded triangles and zig-zags, of mixed sizes, both
 *   ways round. A loop is only put where it fits in open lava with room to spare, clear of the walls, the standing
 *   rocks and the other loops, so no fish swims through rock, though its current can carry the hook into some.</li>
 *   <li><b>Things that rest</b> sit on top of the standing rocks.</li>
 * </ul>
 * Plain Java: nothing here names a Minecraft class.
 */
public final class DiveLava {
    /** Open lava kept round a loop's line: room for the fish on it, and most of its current. */
    static final float MARGIN = 12F;

    private DiveLava() {
    }

    /** The resting places: one per standing rock, top to bottom (the entry's numbers, a thing sitting still). */
    public static List<float[]> resting(DiveCourse course) {
        List<float[]> out = new ArrayList<>();
        for (DiveCourse.Rock rk : course.rocks()) out.add(new float[]{rk.restX(), rk.restY(), 0, 0, 0, 0, 0});
        return out;
    }

    /**
     * The loops, top to bottom. Speed (field 3) is left as 1 or -1, the way round: the caller multiplies it by the
     * fish's speed.
     *
     * @param lure   the rod's Lure level: loops are a little smaller and packed closer, so there are more fish
     * @param taken  boxes {x0, y0, x1, y1} already in use (things resting on rocks); each loop's box is added
     * @param bottom no loop reaches below this depth
     */
    public static List<float[]> loops(DiveCourse course, Random r, int lure, List<float[]> taken, float bottom) {
        List<float[]> out = new ArrayList<>();
        int gapRoll = Math.max(6, 60 - 16 * lure);
        float tight = 1F - 0.08F * Math.min(lure, 3);
        float y = 112 + r.nextInt(40) - 10 * Math.min(lure, 3);
        while (y < bottom) {
            float used = 0;
            for (int attempt = 0; attempt < 12 && used == 0; attempt++) {
                boolean zig = r.nextFloat() < 0.4F;
                float shrink = (1F - attempt * 0.03F) * tight;
                float rx = (zig ? 28 + r.nextFloat() * 22 : 21 + r.nextFloat() * 14) * shrink;
                float ry = (zig ? 8 + r.nextFloat() * 6 : 18 + r.nextFloat() * 12) * shrink;
                float cy = y + ry;
                if (cy + ry + MARGIN >= bottom) break;
                float lo = course.leftMax(cy - ry - MARGIN, cy + ry + MARGIN) + rx + MARGIN;
                float hi = course.rightMin(cy - ry - MARGIN, cy + ry + MARGIN) - rx - MARGIN;
                if (hi < lo) continue;
                float cx = lo + r.nextFloat() * (hi - lo);
                float[] box = {cx - rx - MARGIN, cy - ry - MARGIN, cx + rx + MARGIN, cy + ry + MARGIN};
                if (!course.clear(box[0], box[1], box[2], box[3]) || overlaps(box, taken)) continue;
                // a triangle points up or down; either kind goes either way round
                float h = !zig && r.nextBoolean() ? -ry : ry;
                out.add(new float[]{cx, cy, rx, r.nextBoolean() ? 1 : -1, r.nextFloat(), zig ? DivePath.ZIGZAG : DivePath.TRIANGLE, h});
                taken.add(box);
                used = ry;
            }
            y += used == 0 ? 8 : 14 + used + r.nextInt(gapRoll);
        }
        return out;
    }

    static boolean overlaps(float[] box, List<float[]> taken) {
        for (float[] t : taken) if (box[0] < t[2] && box[2] > t[0] && box[1] < t[3] && box[3] > t[1]) return true;
        return false;
    }
}
