package IGoByJake.salvagefishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where things go in a lava dive (see {@link DiveCourse#isLava}). The server asks for the places and puts a catch
 * in each; the places come back as the numbers the start message carries for an entry (see {@link DiveStart}).
 * <ul>
 *   <li><b>Round a rock</b>: some standing rocks have a fish circling them ({@link DivePath#ORBIT}), just clear of
 *   the rock and the walls.</li>
 *   <li><b>Things that rest</b> sit on top of the other rocks.</li>
 *   <li><b>Swimmers</b> in the open lava go round big loops ({@link DivePath}): rounded triangles, zig-zags and
 *   meandering loops, both ways round, as wide as the channel allows. A loop is only put where every point of it
 *   keeps a fish's half size ({@link #FISH_R}) off the walls and the rocks, and clear of the other loops, so no
 *   fish swims through rock (its current can still carry the hook into some).</li>
 * </ul>
 * Plain Java: nothing here names a Minecraft class.
 */
public final class DiveLava {
    /** A fish's half size: every point of its path stays this far off rock and walls. */
    public static final float FISH_R = 7F;
    /** Kept between two loops (their boxes). */
    static final float SPACING = 10F;
    /** How often a standing rock gets a fish circling it (when there are fish). */
    static final float ORBIT_CHANCE = 0.4F;
    /** How often a rock without a fish has something resting on it (when there is something). */
    static final float REST_CHANCE = 0.65F;

    private DiveLava() {
    }

    /** One place: the entry's numbers, and whether a swimmer (true) or a thing that rests (false) goes there. */
    public record Spot(float[] p, boolean swims) {
    }

    /**
     * Everything in a lava dive. Speed (field 3) of a swimmer is left as 1 or -1, the way round: the caller
     * multiplies it by the fish's speed.
     *
     * @param lure    the rod's Lure level: loops are a little smaller and packed closer, so there are more fish
     * @param fish    whether there are swimmers to place
     * @param resting whether there are things that rest to place
     * @param bottom  no loop reaches below this depth
     */
    public static List<Spot> layout(DiveCourse course, Random r, int lure, boolean fish, boolean resting, float bottom) {
        List<Spot> out = new ArrayList<>();
        List<float[]> taken = new ArrayList<>();
        for (DiveCourse.Rock rk : course.rocks()) {
            float[] orbit = fish && r.nextFloat() < ORBIT_CHANCE ? orbit(course, rk, r) : null;
            if (orbit != null) {
                out.add(new Spot(orbit, true));
                taken.add(spaced(DivePath.of(orbit).bounds()));
            } else if (resting && r.nextFloat() < REST_CHANCE) {
                float[] p = {rk.restX(), rk.restY(), 0, 0, 0, 0, 0};
                out.add(new Spot(p, false));
                taken.add(new float[]{p[0] - 13, p[1] - 13, p[0] + 13, p[1] + 13});
            }
        }
        if (fish) for (float[] p : loops(course, r, lure, taken, bottom)) out.add(new Spot(p, true));
        return out;
    }

    /** The resting places: one per standing rock, top to bottom (the entry's numbers, a thing sitting still). */
    public static List<float[]> resting(DiveCourse course) {
        List<float[]> out = new ArrayList<>();
        for (DiveCourse.Rock rk : course.rocks()) out.add(new float[]{rk.restX(), rk.restY(), 0, 0, 0, 0, 0});
        return out;
    }

    /**
     * A fish circling this rock: a rounded rectangle round it, as far out as the narrower way past allows (the
     * middle of it, at most 18 px off the rock), or null if no such path keeps clear of the rock and the walls.
     */
    static float[] orbit(DiveCourse course, DiveCourse.Rock rk, Random r) {
        float l = course.leftMax(rk.top() - 24, rk.bottom() + 24), rr = course.rightMin(rk.top() - 24, rk.bottom() + 24);
        float gap = Math.min(rk.x0() - l, rr - rk.x1());
        float dir = r.nextBoolean() ? 1 : -1, phase = r.nextFloat();
        for (float pad = Math.min(18F, gap / 2F); pad >= FISH_R + 2; pad -= 2) {
            float[] p = {(rk.x0() + rk.x1()) / 2F, (rk.top() + rk.bottom()) / 2F, (rk.x1() - rk.x0()) / 2F + pad, dir, phase,
                    DivePath.ORBIT, (rk.bottom() - rk.top()) / 2F + pad + 2};
            if (pathClear(course, DivePath.of(p), FISH_R)) return p;
        }
        return null;
    }

    /**
     * The loops in the open lava, top to bottom.
     *
     * @param taken boxes {x0, y0, x1, y1} already in use (rocks with something on or round them); each loop's box is added
     */
    public static List<float[]> loops(DiveCourse course, Random r, int lure, List<float[]> taken, float bottom) {
        List<float[]> out = new ArrayList<>();
        // The standing rocks leave some shafts short of room: with fewer than two loops, go down the shaft again
        // with smaller ones, which fit in the gaps the first pass left. (Rocks with a fish round them count too.)
        for (float size = 1F; size > 0.55F && (size == 1F || out.size() < 2); size -= 0.2F) pass(course, r, lure, taken, bottom, size, out);
        out.sort((a, b) -> Float.compare(a[1], b[1]));
        return out;
    }

    private static void pass(DiveCourse course, Random r, int lure, List<float[]> taken, float bottom, float size, List<float[]> out) {
        int gapRoll = Math.max(6, 50 - 14 * lure);
        float tight = (1F - 0.06F * Math.min(lure, 3)) * size;
        float y = 100 + r.nextInt(40) - 10 * Math.min(lure, 3);
        while (y < bottom) {
            float used = 0;
            for (int attempt = 0; attempt < 8 && used == 0; attempt++) {
                float k = r.nextFloat();
                int kind = k < 0.4F ? DivePath.TRIANGLE : k < 0.7F ? DivePath.ZIGZAG : DivePath.WANDER;
                float shrink = (1F - attempt * 0.04F) * tight;
                // Wide rather than tall: the open lava between two standing rocks is 64-112 px high.
                float ry = kind == DivePath.TRIANGLE ? 22 + r.nextFloat() * 16 : kind == DivePath.ZIGZAG ? 12 + r.nextFloat() * 10 : 20 + r.nextFloat() * 14;
                ry *= shrink;
                float cy = y + ry;
                if (cy + ry + FISH_R >= bottom) break;
                // As wide as the open lava is across this band (between the walls, or beside a rock), most of the time.
                float[] span = span(course, cy - ry - FISH_R, cy + ry + FISH_R);
                // the first pass only takes bands with no rock in the way: big loops; the next passes fit beside rocks
                if (size == 1F && span[1] - span[0] < 0.8F * (course.rightMin(cy - ry - FISH_R, cy + ry + FISH_R) - course.leftMax(cy - ry - FISH_R, cy + ry + FISH_R))) continue;
                float rx = ((span[1] - span[0]) / 2F - FISH_R - 1F) * (0.88F + 0.12F * r.nextFloat()) * shrink;
                if (rx < 18F) continue;
                float lo = span[0] + rx + FISH_R, hi = span[1] - rx - FISH_R;
                if (hi < lo) continue;
                float cx = lo + r.nextFloat() * (hi - lo);
                // a triangle points up or down; any kind goes either way round
                float h = kind == DivePath.TRIANGLE && r.nextBoolean() ? -ry : ry;
                float[] p = {cx, cy, rx, r.nextBoolean() ? 1 : -1, r.nextFloat(), kind, h};
                DivePath path = DivePath.of(p);
                float[] box = spaced(path.bounds());
                if (overlaps(box, taken) || !pathClear(course, path, FISH_R)) continue;
                out.add(p);
                taken.add(box);
                used = ry;
            }
            y += used == 0 ? 6 : used * 0.6F + 10 + r.nextInt(gapRoll);
        }
    }

    /** The widest stretch of open lava {lo, hi} across the band y0..y1: between the walls, cut by any standing rock in it. */
    static float[] span(DiveCourse course, float y0, float y1) {
        float left = course.leftMax(y0, y1), right = course.rightMin(y0, y1);
        float bestLo = left, bestHi = left, lo = left;
        for (float x = left; x < right; x += DiveCourse.BLOCK) {
            float x1 = Math.min(right, x + DiveCourse.BLOCK);
            if (course.rockIn(x + 0.5F, y0, x1 - 0.5F, y1)) {
                if (x - lo > bestHi - bestLo) { bestLo = lo; bestHi = x; }
                lo = x1;
            }
        }
        if (right - lo > bestHi - bestLo) { bestLo = lo; bestHi = right; }
        return new float[]{bestLo, bestHi};
    }

    /** True if every point of the path keeps {@code rad} off the walls and the rocks (and inside the shaft). */
    public static boolean pathClear(DiveCourse course, DivePath path, float rad) {
        float[] pt = new float[4];
        for (float s = 0; s < path.length(); s += 2F) {
            path.at(s, pt);
            if (!course.clear(pt[0] - rad, pt[1] - rad, pt[0] + rad, pt[1] + rad)) return false;
        }
        return true;
    }

    private static float[] spaced(float[] b) {
        float m = SPACING / 2F;
        return new float[]{b[0] - m, b[1] - m, b[2] + m, b[3] + m};
    }

    static boolean overlaps(float[] box, List<float[]> taken) {
        for (float[] t : taken) if (box[0] < t[2] && box[2] > t[0] && box[1] < t[3] && box[3] > t[1]) return true;
        return false;
    }
}
