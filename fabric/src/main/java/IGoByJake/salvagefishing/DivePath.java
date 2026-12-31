package IGoByJake.salvagefishing;

/**
 * The loop a lava fish swims round, and the current that runs round it. Built the same on server and client from
 * the fish's entry in the start message (see {@link DiveStart}): centre, half width, half height, and the kind.
 * The lava along the whole loop flows the way the fish swims it, and carries the hook that way; the stretch the fish
 * has just been through (its wake) flows about twice as hard.
 * <ul>
 *   <li>{@link #TRIANGLE}: a triangle with rounded corners. Its point is at the top when the half height is
 *   positive, at the bottom when it is negative.</li>
 *   <li>{@link #ZIGZAG}: a zig-zag across the channel and back along itself. Its lava flows the way the fish last
 *   went, so it turns round behind the fish each time the fish comes back.</li>
 *   <li>{@link #ORBIT}: round a standing rock, a rectangle with rounded corners just clear of it, so its current
 *   runs round the rock too.</li>
 *   <li>{@link #WANDER}: a meandering loop through five to seven points scattered round the centre, smoothed into
 *   curves; where they go comes from the entry's own numbers, so server and client make the same one.</li>
 * </ul>
 * A fish's speed may be negative: it goes round the other way.
 *
 * <p>Units are the shaft's (see {@link DiveCourse}). Plain Java: nothing here names a Minecraft class.
 */
public final class DivePath {
    /** How an entry moves (field 5 of its numbers); 0-2 are the water kinds. */
    public static final int TRIANGLE = 3, ZIGZAG = 4, ORBIT = 5, WANDER = 6;
    /** The current reaches this far either side of the loop's line. */
    public static final float FLOW_WIDTH = 16F;

    /** The whole loop flows at this share of the current's full push; the fish's wake is the rest. */
    public static final float BASE = 0.55F;

    private final float[] xs, ys, at;
    private final float length;
    private final float[] box;
    /** A zig-zag: the loop goes out along a line and back along the same line. */
    private final boolean doubled;
    /** A zig-zag: twice how far along the loop its first turning point is (the points s and fold - s are the same spot). */
    private final float fold;

    /** True for the kinds that swim a loop (and drag a current). */
    public static boolean loops(float[] p) {
        return p[5] >= TRIANGLE && p[5] <= WANDER;
    }

    public static DivePath of(float[] p) {
        float cx = p[0], cy = p[1], rx = Math.abs(p[2]), ry = p[6];
        if (p[5] == ZIGZAG) {
            float h = Math.abs(ry);
            int teeth = Math.max(3, Math.min(6, Math.round(rx / (h * 0.8F))));
            // there along the teeth, and back the same way
            float[] vx = new float[teeth * 2], vy = new float[teeth * 2];
            for (int i = 0; i <= teeth; i++) {
                float x = cx - rx + 2 * rx * i / teeth, y = cy + (i % 2 == 0 ? -h : h);
                vx[i] = x;
                vy[i] = y;
                if (i > 0 && i < teeth) {
                    vx[2 * teeth - i] = x;
                    vy[2 * teeth - i] = y;
                }
            }
            return new DivePath(vx, vy, Math.min(h, rx / teeth) * 0.5F, true);
        }
        if (p[5] == ORBIT) {
            float h = Math.abs(ry);
            return new DivePath(new float[]{cx - rx, cx + rx, cx + rx, cx - rx}, new float[]{cy - h, cy - h, cy + h, cy + h},
                    Math.min(16F, Math.min(rx, h) * 0.5F), false);
        }
        if (p[5] == WANDER) {
            float h = Math.abs(ry);
            java.util.Random r = new java.util.Random(Float.floatToIntBits(cx) * 31L + Float.floatToIntBits(cy) * 17L + Float.floatToIntBits(rx));
            int n = 5 + r.nextInt(3);
            float step = (float) (2 * Math.PI / n), base = r.nextFloat() * step;
            float[] vx = new float[n], vy = new float[n];
            for (int i = 0; i < n; i++) {
                float a = base + i * step + (r.nextFloat() - 0.5F) * 0.6F * step, f = 0.7F + 0.3F * r.nextFloat();
                vx[i] = cx + (float) Math.cos(a) * rx * f;
                vy[i] = cy + (float) Math.sin(a) * h * f;
            }
            return new DivePath(vx, vy, Math.min(rx, h) * 0.5F, false);
        }
        // a triangle: corners only lightly rounded, so the fish swims well out into them
        return new DivePath(new float[]{cx, cx + rx, cx - rx}, new float[]{cy - ry, cy + ry, cy + ry},
                Math.min(rx, Math.abs(ry)) * 0.3F, false);
    }

    /** A closed loop through the corners given, each corner cut off in a curve starting {@code round} before it. */
    private DivePath(float[] vx, float[] vy, float round, boolean doubled) {
        this.doubled = doubled;
        int n = vx.length, per = 6;
        float[] px = new float[n * (per + 1) + 1], py = new float[px.length];
        int k = 0;
        for (int i = 0; i < n; i++) {
            float x = vx[i], y = vy[i];
            float ax = vx[(i + n - 1) % n] - x, ay = vy[(i + n - 1) % n] - y, bx = vx[(i + 1) % n] - x, by = vy[(i + 1) % n] - y;
            float al = (float) Math.sqrt(ax * ax + ay * ay), bl = (float) Math.sqrt(bx * bx + by * by);
            float ar = Math.min(round, al / 2F) / Math.max(al, 0.001F), br = Math.min(round, bl / 2F) / Math.max(bl, 0.001F);
            float x0 = x + ax * ar, y0 = y + ay * ar, x1 = x + bx * br, y1 = y + by * br;
            for (int s = 0; s <= per; s++) {
                float t = s / (float) per, a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
                px[k] = a * x0 + b * x + c * x1;
                py[k++] = a * y0 + b * y + c * y1;
            }
        }
        px[k] = px[0];
        py[k] = py[0];
        xs = px;
        ys = py;
        at = new float[px.length];
        for (int i = 1; i < px.length; i++) {
            float dx = px[i] - px[i - 1], dy = py[i] - py[i - 1];
            at[i] = at[i - 1] + (float) Math.sqrt(dx * dx + dy * dy);
        }
        length = Math.max(1F, at[at.length - 1]);
        fold = at[per];
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0; i < xs.length; i++) {
            x0 = Math.min(x0, xs[i]);
            x1 = Math.max(x1, xs[i]);
            y0 = Math.min(y0, ys[i]);
            y1 = Math.max(y1, ys[i]);
        }
        box = new float[]{x0, y0, x1, y1};
    }

    /** The whole way round. */
    public float length() {
        return length;
    }

    /** How long the stronger current behind the fish (its wake) is. */
    public float trail() {
        return Math.max(50F, Math.min(120F, length * 0.5F));
    }

    /** How far round the loop the fish is at time t. */
    public static float where(float[] p, DivePath path, float t) {
        return p[4] * path.length + p[3] * t;
    }

    /**
     * How hard this fish's wake pushes at its strongest, px per second: about 28-35, under drifting (38) and the
     * hook's own sinking (47.5), so a current nudges the hook and never holds it. (Until 1.12.3 it was 100-130.)
     */
    public static float push(float[] p) {
        return 24F + 0.12F * Math.abs(p[3]);
    }

    /**
     * The point {@code s} along the loop (any number: it wraps): fills {@code out} with x, y and the direction the
     * loop runs there (a unit vector).
     */
    public void at(float s, float[] out) {
        s = (s % length + length) % length;
        int lo = 0, hi = at.length - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (at[mid] <= s) lo = mid; else hi = mid;
        }
        float seg = at[hi] - at[lo];
        float t = seg <= 0 ? 0 : (s - at[lo]) / seg;
        out[0] = xs[lo] + (xs[hi] - xs[lo]) * t;
        out[1] = ys[lo] + (ys[hi] - ys[lo]) * t;
        float dx = xs[hi] - xs[lo], dy = ys[hi] - ys[lo];
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        out[2] = l <= 0 ? 1 : dx / l;
        out[3] = l <= 0 ? 0 : dy / l;
    }

    /**
     * How strong the current is {@code behind} px behind the fish (measured back along the way it came), 0..1.
     * The whole loop flows at {@link #BASE}; the stretch the fish has just swum through flows harder, strongest
     * right behind it and back down to the base {@link #trail()} behind it.
     */
    public float strength(float behind) {
        return BASE + (1F - BASE) * Math.max(0F, 1F - behind / trail());
    }

    /**
     * The current at (x, y) at time t: added to {@code out} (x and y speed, px per second). It runs along the loop,
     * the way the fish last went there. Returns how strong it is there, 0..1.
     */
    public float flow(float[] p, float t, float x, float y, float[] out) {
        if (x < box[0] - FLOW_WIDTH || x > box[2] + FLOW_WIDTH || y < box[1] - FLOW_WIDTH || y > box[3] + FLOW_WIDTH) return 0;
        float dir = p[3] < 0 ? -1 : 1, head = where(p, this, t);
        float best = FLOW_WIDTH * FLOW_WIDTH, bestB = -1, tx = 0, ty = 0;
        float[] pt = new float[4];
        for (float b = 0; b < length; b += 3F) {
            if (!latest(mirror(head, dir, b), b)) continue;
            at(head - dir * b, pt);
            float dx = pt[0] - x, dy = pt[1] - y, d = dx * dx + dy * dy;
            if (d < best) {
                best = d;
                bestB = b;
                tx = pt[2] * dir;
                ty = pt[3] * dir;
            }
        }
        if (bestB < 0) return 0;
        // full strength over the middle of the band, easing off toward its edge
        float across = 1F - (float) Math.sqrt(best) / FLOW_WIDTH;
        float k = Math.min(1F, across * 1.6F) * strength(bestB);
        float v = push(p) * k;
        out[0] += tx * v;
        out[1] += ty * v;
        return k;
    }

    /**
     * On a zig-zag: how far behind the fish the other point at the same spot is (see {@link #latest}); on any other
     * loop, a number bigger than any distance behind.
     */
    public float mirror(float head, float dir, float behind) {
        if (!doubled) return Float.MAX_VALUE;
        float s = head - dir * behind;            // where this point is along the loop
        float other = fold - s;                   // the same spot on the other pass
        return ((dir * (head - other)) % length + length) % length;
    }

    /** True if the point {@code behind} px behind the fish is the newer of the two at its spot (always, off a zig-zag). */
    public boolean latest(float mirrorBehind, float behind) {
        return behind <= mirrorBehind;
    }

    /** The box the loop fits in: {x0, y0, x1, y1}. */
    public float[] bounds() {
        return box;
    }
}
