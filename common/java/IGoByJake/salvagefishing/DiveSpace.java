package IGoByJake.salvagefishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The void (space) dive's field, shared by the server (where catches go) and the client (asteroids, drift). A pool
 * whose theme is {@code void} gets this dive instead of a shaft: an open starfield under a "surface" at y = 0, the
 * camera on the hook, which flies forward all the time and turns (see {@code client.SpaceDive}).
 *
 * <p>Entries use the start message's seven numbers (see {@link DiveStart}) as: x, y, direction (radians), speed,
 * phase (0..1, also each fish's own random seed), kind, spin (radians per second; drifters only).
 * <ul>
 *   <li>{@link #DRIFT}: anything that isn't a fish slowly drifts in a straight line and spins, bouncing off the
 *   field's edges.</li>
 *   <li>Fish swim one of {@link #DART}, {@link #FLEE}, {@link #CIRCLE}, {@link #SKITTER}, {@link #COMET}, worked out on
 *   the client as the dive runs (some react to the hook, so they have to be chased), and leave a trail that drags
 *   the hook along the way they went.</li>
 * </ul>
 * Meteors are not catches: both sides make the same ones from the dive's seed ({@link #asteroids}); they drift and
 * spin like the drifters, only faster, and hitting one ends the dive.
 *
 * <p>Units are GUI pixels, like the shaft's. Plain Java: nothing here names a Minecraft class.
 */
public final class DiveSpace {
    /** The field: x from -FIELD_W / 2 to FIELD_W / 2, y from the surface (0) down to FIELD_H. */
    public static final int FIELD_W = 480, FIELD_H = 900;
    /** Where the hook starts (just under the surface, in the middle, going down). */
    public static final float START_X = 0F, START_Y = 40F;
    /** The hook's forward speed, px per second (about 2.4 times a water dive's sinking; 76 until 1.13.0). */
    public static final float SPEED = 115F;
    /** How much line there is: the dive ends when the hook has flown this far. About 25 s at full speed. */
    public static final float LINE = 2900F;
    /** Entry kinds (field 5); 0-6 are the water and lava kinds. */
    public static final int DRIFT = 7, DART = 8, FLEE = 9, CIRCLE = 10, SKITTER = 11, COMET = 12;
    /** Nothing is put this close to where the hook starts. */
    static final float START_CLEAR = 90F;

    private DiveSpace() {
    }

    /** The void game, or its lasso variant (a test: see {@link #lasso}). */
    public static boolean isVoid(String theme) {
        return "void".equals(theme) || lasso(theme);
    }

    /**
     * The lasso test (theme {@code lasso}): the hook's line is a wall, as in a light-cycle game. Nothing is caught
     * by touching it; closing a loop of line round catches catches them, and crossing the line with nothing inside
     * ends the dive. Fish turn back from the line.
     */
    public static boolean lasso(String theme) {
        return "lasso".equals(theme);
    }

    public static boolean swims(float[] p) {
        return p[5] >= DART && p[5] <= COMET;
    }

    /** One place: the entry's numbers, and whether a fish (true) or a drifter (false) goes there. */
    public record Spot(float[] p, boolean swims) {
    }

    /**
     * Where the catches start. Fish: five, plus one per Lure level; drifters: six (eight, plus Lure, when there are
     * no fish). Spread over the field on a jittered grid, none near the start.
     */
    public static List<Spot> layout(Random r, int lure, boolean fish, boolean others) {
        int nFish = fish ? 5 + Math.min(lure, 3) : 0;
        int nDrift = others ? (fish ? 6 : 8 + Math.min(lure, 3)) : 0;
        List<float[]> places = spread(r, nFish + nDrift, 20F, 60F);
        List<Spot> out = new ArrayList<>();
        int[] kinds = {DART, FLEE, CIRCLE, SKITTER, COMET};
        for (int i = 0; i < places.size(); i++) {
            float[] at = places.get(i);
            boolean isFish = i < nFish;
            float dir = r.nextFloat() * (float) (Math.PI * 2);
            float[] p = isFish
                    ? new float[]{at[0], at[1], dir, 135 + r.nextFloat() * 75, r.nextFloat(), kinds[r.nextInt(kinds.length)], 0}
                    : new float[]{at[0], at[1], dir, 8 + r.nextFloat() * 10, r.nextFloat(), DRIFT, (r.nextBoolean() ? 1 : -1) * (0.5F + r.nextFloat() * 1.1F)};
            out.add(new Spot(p, isFish));
        }
        return out;
    }

    /** n places on a jittered grid over the field, shuffled, at least {@code margin} off the sides, none near the start. */
    private static List<float[]> spread(Random r, int n, float margin, float top) {
        List<float[]> cells = new ArrayList<>();
        int cols = 4, rows = 8;
        float cw = (FIELD_W - 2 * margin) / cols, ch = (FIELD_H - top - margin) / rows;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                float x = -FIELD_W / 2F + margin + (i + 0.15F + r.nextFloat() * 0.7F) * cw;
                float y = top + (j + 0.15F + r.nextFloat() * 0.7F) * ch;
                if (Math.hypot(x - START_X, y - START_Y) < START_CLEAR) continue;
                cells.add(new float[]{x, y});
            }
        }
        java.util.Collections.shuffle(cells, r);
        return cells.subList(0, Math.min(n, cells.size()));
    }

    /** A meteor's collision radius by size (0 large, 1 medium, 2 small); the tile sheet's rocks are drawn to match. */
    public static final float[] ROCK_RADIUS = {18F, 12F, 7F};

    /**
     * A meteor flying through the void: hitting it ends the dive. {@code size} (0 large, 1 medium, 2 small) and
     * {@code variant} (0-3) pick its picture: row and column of the tile sheet (textures/gui/void_tiles.png).
     */
    public record Asteroid(float x, float y, float dir, float speed, float spin, int size, int variant) {
        public float radius() {
            return ROCK_RADIUS[size];
        }

        /** Where it is at time t: x, y and how far it has turned. */
        public void at(float t, float[] out) {
            drift(x, y, dir, speed, t, radius(), out);
            out[2] = spin * t;
        }
    }

    /** The dive's meteors: 14, made from its seed (the same on both sides), none near the start. */
    public static List<Asteroid> asteroids(long seed) {
        Random r = new Random(seed * 0x9E3779B97F4A7C15L + 7);
        List<Asteroid> out = new ArrayList<>();
        for (int tries = 0; out.size() < 14 && tries < 200; tries++) {
            int roll = r.nextInt(10), size = roll < 3 ? 0 : roll < 7 ? 1 : 2;
            float radius = ROCK_RADIUS[size];
            float x = -FIELD_W / 2F + radius + r.nextFloat() * (FIELD_W - 2 * radius);
            float y = 70 + r.nextFloat() * (FIELD_H - 70 - radius);
            // none near the start, nor in the first stretch straight down from it
            if (Math.hypot(x - START_X, y - START_Y) < START_CLEAR + 130 || Math.abs(x - START_X) < 55 && y < 420) continue;
            out.add(new Asteroid(x, y, r.nextFloat() * (float) (Math.PI * 2), 27 + r.nextFloat() * 36,
                    (r.nextBoolean() ? 1 : -1) * (0.5F + r.nextFloat() * 1.4F), size, r.nextInt(4)));
        }
        return out;
    }

    /**
     * Something drifting in a straight line from (x, y) at {@code speed} px per second, bouncing off the field's
     * sides, bottom and just under the surface: fills out[0], out[1].
     */
    public static void drift(float x, float y, float dir, float speed, float t, float margin, float[] out) {
        out[0] = bounce(x + (float) Math.cos(dir) * speed * t, -FIELD_W / 2F + margin, FIELD_W / 2F - margin);
        out[1] = bounce(y + (float) Math.sin(dir) * speed * t, 30F + margin, FIELD_H - margin);
    }

    /** v folded back and forth into lo..hi, as if bouncing between them. */
    static float bounce(float v, float lo, float hi) {
        float l = hi - lo;
        if (l <= 0) return lo;
        float u = ((v - lo) % (2 * l) + 2 * l) % (2 * l);
        return lo + (u < l ? u : 2 * l - u);
    }
}
