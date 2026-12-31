package IGoByJake.salvagefishing;

import java.util.Random;

/**
 * The shape of one dive, the same on server and client from the same seed: the rock walls on either side, row by
 * row. Units are GUI pixels of the shaft; x = 0 is the middle, y grows downward from the surface.
 *
 * <p>A lava dive ({@link #isLava}) has a different shape: the walls stay back (a wide channel with only small
 * bulges, no shelves or coves), and rocks stand in the channel itself, to be steered round.
 */
public final class DiveCourse {
    /** Shaft width. */
    public static final int WIDTH = 160;
    /** How deep the line goes. */
    public static final int DEPTH = 700;
    /** How fast the hook sinks, per second. */
    public static final float SPEED = 47.5F;
    /** Wall rows are this tall: blocky, like the game. */
    public static final int ROW = 16;
    /** Walls step sideways in blocks this wide. */
    public static final int STEP = 8;
    /** Narrowest gap the walls ever leave. */
    public static final int MIN_GAP = 56;

    /** Standing rocks are made of blocks this size. */
    public static final int BLOCK = 8;

    private final float[] left, right;
    private final boolean[] shelfTopRow;
    private final java.util.List<Shelf> shelves = new java.util.ArrayList<>();
    private final java.util.List<Cove> coves = new java.util.ArrayList<>();
    private final boolean lava;
    /** Standing rock, one flag per block: [depth / BLOCK][(x + WIDTH / 2) / BLOCK]. Null when there is none. */
    private boolean[][] rock;
    private final java.util.List<Rock> rocks = new java.util.ArrayList<>();
    private final java.util.List<Ledge> ledges = new java.util.ArrayList<>();

    /** Does a pool with this theme dive the lava way? */
    public static boolean isLava(String theme) {
        return "lava".equals(theme);
    }

    /**
     * A rock standing in the channel (lava dives): its box, in whole blocks. Its corners may be missing, but the
     * middle of its top is always rock, so something can rest there.
     */
    public record Rock(float x0, float top, float x1, float bottom, float lo, float hi, float speed, boolean[][] cells) {
        public float restX() { return (x0 + x1) / 2F; }
        public float restY() { return top - 12; }

        /**
         * Does it drift? A drifting rock slides sideways at {@code speed} px per second (its sign = the way it sets
         * off) between the walls, turning back when it touches one: {@code lo}..{@code hi} is how far it can move
         * from where it starts. A rock that doesn't drift is part of the fixed terrain.
         */
        public boolean drifts() { return speed != 0 && hi - lo > 0; }

        /** How far it has moved sideways from its starting place at time t (seconds into the dive). */
        public float dx(float t) {
            if (!drifts()) return 0;
            float range = hi - lo, start = speed > 0 ? -lo : 2 * range + lo;
            float p = (start + Math.abs(speed) * t) % (2 * range);
            return lo + (p < range ? p : 2 * range - p);
        }

        /** Is block (i, j) of its box rock? (cells[row][column]; its corners may be missing.) */
        public boolean cell(int i, int j) {
            return j >= 0 && j < cells.length && i >= 0 && i < cells[j].length && cells[j][i];
        }
    }

    /**
     * A ledge (lava dives): a shelf of rock jutting from one wall across about half the channel, so the hook has
     * to go round its tip. They come in pairs from opposite walls. side -1 = from the left wall, 1 = from the
     * right. Part of the fixed terrain.
     */
    public record Ledge(float x0, float top, float x1, float bottom, int side) {
        /** Where something resting on it sits: on top, near the tip. */
        public float restX() { return side < 0 ? x1 - 14 : x0 + 14; }
        public float restY() { return top - 12; }
    }

    /**
     * A cove: a pocket cut sideways into one wall, two rows tall, for a bottom feeder to hide in; the hook has to be
     * jigged sideways into it while passing. side -1 = left wall, 1 = right wall. {@code top} / {@code bottom} are
     * its depths, {@code back} its far wall, {@code mouth} where the shaft's wall is above and below it.
     */
    public record Cove(float top, float bottom, int side, float back, float mouth) {
        /** Where something resting at the back of the cove sits (its centre). */
        public float restX() { return back - side * 12; }
        public float restY() { return bottom - 12; }
    }

    /**
     * A flat shelf of rock jutting out from one wall, for treasure to rest on. side -1 = left wall, 1 = right wall.
     * {@code base} is where the wall is just above the shelf, {@code tip} where the shelf ends; the shelf's flat
     * top is at depth {@code top}, between the two.
     */
    public record Shelf(float top, int side, float base, float tip) {
        /** Room on the shelf for something 24 wide to sit. */
        public boolean roomy() {
            return Math.abs(tip - base) >= 28;
        }

        /** How many things fit on it side by side (each 24 wide). */
        public int room() {
            float w = Math.abs(tip - base);
            return w >= 60 ? 2 : w >= 28 ? 1 : 0;
        }
    }

    /** Kinds of rock structure stacked down the shaft (see the constructor). */
    private enum Kind { CLIFF, SHELF, COVE, OVERHANG, NARROWS }

    /**
     * Builds the shaft from structures stacked down it, over a base of gently wandering walls:
     * <ul>
     *   <li><b>Cliff</b>: one wall pushes out into a sheer face for 4-7 rows, its top and bottom rounded off.</li>
     *   <li><b>Shelf</b>: a slab that juts out flat on top (treasure rests there) and is cut away underneath.</li>
     *   <li><b>Cove</b>: a cliff with a bay cut into it, through the cliff and back into the wall: a rock lip above,
     *   a floor below. A bottom feeder rests at the back.</li>
     *   <li><b>Overhang</b>: rock that leans out at the top and is hollowed underneath.</li>
     *   <li><b>Narrows</b>: both walls close in for a few rows.</li>
     * </ul>
     * Structures never overlap (at least a row of plain wall between them), never leave less than {@link #MIN_GAP},
     * and keep to whole {@link #STEP} blocks, so the rock stays blocky. Which kind comes next leans on how many of
     * each there are so far (2-4 coves and shelves a dive) and on depth (narrows deeper down).
     */
    public DiveCourse(long seed) {
        this(seed, false);
    }

    /** {@code lava}: the lava shape (see the class comment). */
    public DiveCourse(long seed, boolean lava) {
        this.lava = lava;
        Random r = new Random(seed);
        int rows = DEPTH / ROW + 80;
        left = new float[rows];
        right = new float[rows];
        shelfTopRow = new boolean[rows];
        float edge = WIDTH / 2F - 4F;
        if (lava) {
            buildLava(r, rows, edge);
            return;
        }
        // Base walls: wide open at the top, narrowing a little with depth, wandering side to side.
        float[] centre = noise(r, rows), width = noise(r, rows);
        for (int i = 0; i < rows; i++) {
            float wy = i * ROW;
            float frac = Math.min(1F, wy / DEPTH);
            float open = wy < 80 ? (80 - wy) / 80F * 30F : 0F;
            // wide: the structures bring the rock in
            float half = 70F - 6F * frac + width[i] * 6F + open;
            float c = centre[i] * 10F * Math.min(1F, wy / 120F);
            left[i] = Math.max(-edge, c - half);
            right[i] = Math.min(edge, c + half);
        }
        // Structures, one after another down the shaft.
        java.util.List<int[]> shelfPlan = new java.util.ArrayList<>(); // row, side
        java.util.List<float[]> covePlan = new java.util.ArrayList<>(); // top row, side, back, mouth
        // Each wall has its own "free from" row: a structure never overlaps another on the same wall, but the two
        // walls' structures overlap in depth, staggered, so the shaft winds between them.
        int row = 9 + r.nextInt(3), lastSide = r.nextBoolean() ? -1 : 1;
        int freeL = row, freeR = row;
        int end = DEPTH / ROW - 5;
        int nShelf = 0, nCove = 0;
        while (row < end) {
            float frac = row * ROW / (float) DEPTH;
            Kind kind = pickKind(r, frac, nShelf, nCove);
            int side = r.nextFloat() < 0.7F ? -lastSide : lastSide;
            if ((side < 0 ? freeL : freeR) > row) side = -side;
            boolean bothFree = freeL <= row && freeR <= row;
            if ((side < 0 ? freeL : freeR) > row || kind == Kind.NARROWS && !bothFree) {
                row++;
                continue;
            }
            int used = switch (kind) {
                case CLIFF -> cliff(r, row, side, 4 + r.nextInt(4), 3 + r.nextInt(3), edge);
                case SHELF -> {
                    int u = shelf(r, row, side, edge);
                    if (u > 0) { shelfPlan.add(new int[]{row, side}); nShelf++; }
                    yield u;
                }
                case COVE -> {
                    float[] cv = cove(r, row, side, edge);
                    if (cv != null) { covePlan.add(cv); nCove++; }
                    yield cv == null ? 0 : 6;
                }
                case OVERHANG -> overhang(r, row, side, edge);
                case NARROWS -> narrows(r, row, edge);
            };
            if (used > 0) {
                int free = row + used + 1 + (kind == Kind.SHELF ? 1 : 0); // a free row above the next thing
                if (kind == Kind.NARROWS) { freeL = free; freeR = free; }
                else if (side < 0) freeL = free; else freeR = free;
                lastSide = side;
                row += 1 + r.nextInt(3);
            } else row++;
        }
        // Whole blocks, and never shut.
        for (int i = 0; i < rows; i++) {
            float l = (float) Math.ceil(left[i] / STEP) * STEP, rr = (float) Math.floor(right[i] / STEP) * STEP;
            if (rr - l < MIN_GAP) {
                // widen round the middle, in whole blocks (MIN_GAP is 7 blocks: 3 one side of the middle, 4 the other)
                float mid = Math.round((l + rr) / 2F / STEP) * STEP;
                l = mid - 3 * STEP;
                rr = mid + (MIN_GAP / STEP - 3) * STEP;
            }
            left[i] = l;
            right[i] = rr;
        }
        // Records for what rests on the rock, from the final walls.
        for (int[] sh : shelfPlan) {
            int r0 = sh[0], side = sh[1];
            float base = side < 0 ? left[r0 - 1] : right[r0 - 1];
            float tip = side < 0 ? left[r0] : right[r0];
            shelfTopRow[r0] = true;
            shelves.add(new Shelf(r0 * ROW, side, base, tip));
        }
        for (float[] cv : covePlan) {
            int r0 = (int) cv[0], side = (int) cv[1];
            float back = side < 0 ? left[r0] : right[r0];
            // the mouth: where the lip and the floor of the bay reach to (the nearer of the two)
            float mouth = side < 0 ? Math.min(left[r0 - 1], left[r0 + 2]) : Math.max(right[r0 - 1], right[r0 + 2]);
            shelfTopRow[r0 + 2] = true; // the cove's floor gets the pale top
            coves.add(new Cove(r0 * ROW, (r0 + 2) * ROW, side, back, mouth));
        }
    }

    /**
     * The lava shape. Walls: far apart all the way down, wandering a little, with a small bulge (one or two blocks)
     * here and there. Then, from about 140 px down, rocks and pairs of ledges with 64-96 px of open lava between
     * them. Rocks are big enough to have to be worked round (five to eight blocks wide, three to six tall, lumpy:
     * 40-64 px by 24-48 px in a channel about 130 px wide), anywhere across the channel as long as there is a way
     * past on both sides; three in five drift from wall to wall ({@link Rock#drifts}). A pair of ledges
     * ({@link Ledge}) leaves no straight way down. (1.16.0: ledges and drifting; before, every rock stood still.)
     */
    private void buildLava(Random r, int rows, float edge) {
        float[] centre = noise(r, rows), width = noise(r, rows);
        for (int i = 0; i < rows; i++) {
            float wy = i * ROW;
            float open = wy < 80 ? (80 - wy) / 80F * 20F : 0F;
            float half = 68F + width[i] * 5F + open;
            float c = centre[i] * 5F * Math.min(1F, wy / 120F);
            left[i] = Math.max(-edge, c - half);
            right[i] = Math.min(edge, c + half);
        }
        int end = DEPTH / ROW - 4;
        for (int row = 8 + r.nextInt(3); row < end; row += 3 + r.nextInt(5)) {
            int side = r.nextBoolean() ? -1 : 1, h = 3 + r.nextInt(3);
            float a = anchor(row, h, side);
            float o = reach(row, h, side, a, 1 + r.nextInt(2), 1);
            if (o <= 0) continue;
            float[] shape = new float[h];
            for (int i = 0; i < h; i++) shape[i] = i == 0 || i == h - 1 ? 0.5F : 1F;
            push(row, side, a, o, shape);
        }
        for (int i = 0; i < rows; i++) {
            left[i] = (float) Math.ceil(left[i] / STEP) * STEP;
            right[i] = (float) Math.floor(right[i] / STEP) * STEP;
        }
        rock = new boolean[DEPTH / BLOCK + 1][WIDTH / BLOCK];
        // Down the channel, from about 9 m: rocks and pairs of ledges, with 64-96 px of open lava after each for
        // the fish. Never two pairs running, and at least one pair in every dive.
        int y = 136 + r.nextInt(6) * BLOCK;
        boolean ledgeNext = r.nextInt(3) == 0, any = false;
        while (y < DEPTH - 120) {
            int used = ledgeNext ? ledgePair(r, y) : rock(r, y);
            any |= ledgeNext;
            ledgeNext = !ledgeNext && (r.nextInt(20) < 9 || !any && y > 260);
            y += used + 64 + r.nextInt(5) * BLOCK;
        }
    }

    /** A standing rock with its top at y. Gives its height in px. */
    private int rock(Random r, int y) {
        int w = 5 + r.nextInt(4), h = 3 + r.nextInt(4);
        float l = leftMax(y, y + h * BLOCK - 1), rr = rightMin(y, y + h * BLOCK - 1);
        // a way past on both sides (24 px at least), and 64 px of open lava in all, so one side is roomy
        while (w > 3 && rr - l < w * BLOCK + 64) w--;
        int lo = Math.round(l) + 24, hi = Math.round(rr) - 24 - w * BLOCK;
        if (hi < lo) return h * BLOCK;
        int x0 = lo + r.nextInt((hi - lo) / BLOCK + 1) * BLOCK;
        // A lump, not a box: the top and bottom rows are cut in up to two blocks from each end (and on a
        // tall rock the rows next to them may be cut in one), never so far that the middle goes.
        boolean[][] cells = new boolean[h][w];
        int most = (w - 2) / 2;
        for (int j = 0; j < h; j++) {
            int fromEnd = Math.min(j, h - 1 - j);
            int cutL = fromEnd == 0 ? r.nextInt(3) : fromEnd == 1 && h >= 5 ? r.nextInt(2) : 0;
            int cutR = fromEnd == 0 ? r.nextInt(3) : fromEnd == 1 && h >= 5 ? r.nextInt(2) : 0;
            for (int i = Math.min(most, cutL); i < w - Math.min(most, cutR); i++) cells[j][i] = true;
        }
        // Three rocks in five drift: side to side at 12-24 px a second, from wall to wall. The others stand still
        // (a fish may circle one, or something rest on it) and are part of the fixed terrain.
        boolean drifts = r.nextInt(5) < 3;
        float speed = drifts ? (r.nextBoolean() ? 1 : -1) * (12 + r.nextFloat() * 12) : 0;
        if (!drifts) {
            int cx = (x0 + WIDTH / 2) / BLOCK, cy = y / BLOCK;
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) if (cells[j][i]) rock[cy + j][cx + i] = true;
        }
        rocks.add(new Rock(x0, y, x0 + w * BLOCK, y + h * BLOCK, l - x0, rr - (x0 + w * BLOCK), speed, cells));
        return h * BLOCK;
    }

    /**
     * Two ledges, the first with its top at y from one wall, the second 56-72 px lower from the other. The first
     * reaches about half way across (44-56%); the second comes to under the first one's tip, or one block past it,
     * so there is no straight way down: the hook has to go round one tip and back round the other. A ledge is one
     * block thick, two at the wall end. Gives the pair's height in px.
     */
    private int ledgePair(Random r, int y) {
        int side = r.nextBoolean() ? -1 : 1, drop = 56 + r.nextInt(3) * BLOCK;
        float tip = 0;
        for (int k = 0; k < 2; k++, side = -side) {
            int top = y + k * drop;
            float l = leftMax(top, top + 2 * BLOCK - 1), rr = rightMin(top, top + 2 * BLOCK - 1);
            int len;
            if (k == 0) {
                len = Math.round((rr - l) * (0.44F + r.nextFloat() * 0.12F) / BLOCK);
                tip = side < 0 ? Math.round(l) + len * BLOCK : Math.round(rr) - len * BLOCK;
            } else {
                // from this wall to the first one's tip, and half the time a block more
                len = Math.round((side < 0 ? tip - l : rr - tip) / BLOCK) + r.nextInt(2);
            }
            int from = side < 0 ? Math.round(l) : Math.round(rr) - len * BLOCK;
            int cx = (int) Math.floor((from + WIDTH / 2F) / BLOCK), cy = top / BLOCK;
            for (int i = 0; i < len; i++) {
                rock[cy][cx + i] = true;
                boolean wallHalf = side < 0 ? i < len / 2 : i >= len - len / 2;
                if (wallHalf) rock[cy + 1][cx + i] = true;
            }
            // fill any gap between the ledge and a wall that steps back on these rows
            for (int j = 0; j < 2; j++) {
                float wall = side < 0 ? left[row(top + j * BLOCK)] : right[row(top + j * BLOCK)];
                if (side < 0) for (int i = (int) Math.floor((wall + WIDTH / 2F) / BLOCK); i < cx; i++) rock[cy + j][Math.max(0, i)] = true;
                else for (int i = cx + len; i < (int) Math.ceil((wall + WIDTH / 2F) / BLOCK); i++) rock[cy + j][Math.min(rock[cy].length - 1, i)] = true;
            }
            shelfTopRow[row(top)] = true;
            int bx = cx * BLOCK - WIDTH / 2;
            ledges.add(new Ledge(bx, top, bx + len * BLOCK, top + BLOCK, side));
        }
        return drop + 2 * BLOCK;
    }

    public boolean lava() {
        return lava;
    }

    /** Standing rock at (x, y)? (Not the walls.) */
    public boolean rockAt(float x, float y) {
        if (rock == null || y < 0) return false;
        int j = (int) (y / BLOCK), i = (int) Math.floor((x + WIDTH / 2F) / BLOCK);
        return j < rock.length && i >= 0 && i < rock[j].length && rock[j][i];
    }

    /**
     * Does the box touch rock in the channel, wherever the drifting rocks may be? A drifting rock counts as the
     * whole band it sweeps, wall to wall. This is the one for laying a dive out; a moment in a dive is
     * {@link #rockInAt}.
     */
    public boolean rockIn(float x0, float y0, float x1, float y1) {
        if (rock == null) return false;
        for (Rock rk : rocks) if (rk.drifts() && y1 >= rk.top() && y0 < rk.bottom()) return true;
        return fixedRockIn(x0, y0, x1, y1);
    }

    /** Does the box touch rock in the channel at time t (seconds into the dive)? Drifting rocks are where they are then. */
    public boolean rockInAt(float t, float x0, float y0, float x1, float y1) {
        if (rock == null) return false;
        for (Rock rk : rocks) {
            if (!rk.drifts() || y1 < rk.top() || y0 >= rk.bottom()) continue;
            float left = rk.x0() + rk.dx(t);
            int i0 = (int) Math.floor((x0 - left) / BLOCK), i1 = (int) Math.floor((x1 - left) / BLOCK);
            int j0 = (int) Math.floor((y0 - rk.top()) / BLOCK), j1 = (int) Math.floor((y1 - rk.top()) / BLOCK);
            for (int j = j0; j <= j1; j++) for (int i = i0; i <= i1; i++) if (rk.cell(i, j)) return true;
        }
        return fixedRockIn(x0, y0, x1, y1);
    }

    /** The rocks standing (or drifting) in the channel, top to bottom. */
    public java.util.List<Rock> rocks() {
        return rocks;
    }

    /** The ledges, top to bottom. */
    public java.util.List<Ledge> ledges() {
        return ledges;
    }

    private boolean fixedRockIn(float x0, float y0, float x1, float y1) {
        for (float y = y0; ; y = Math.min(y1, y + BLOCK)) {
            for (float x = x0; ; x = Math.min(x1, x + BLOCK)) {
                if (rockAt(x, y)) return true;
                if (x >= x1) break;
            }
            if (y >= y1) break;
        }
        return false;
    }

    /** True if the box is open liquid: inside both walls, above the floor, and clear of standing rock. */
    public boolean clear(float x0, float y0, float x1, float y1) {
        if (y0 < 0 || y1 >= DEPTH) return false;
        return x0 >= leftMax(y0, y1) && x1 <= rightMin(y0, y1) && !rockIn(x0, y0, x1, y1);
    }

    private static Kind pickKind(Random r, float frac, int shelves, int coves) {
        float wCliff = 22, wShelf = shelves < 4 ? 28 - shelves * 6 : 0, wCove = coves < 4 ? 28 - coves * 6 : 0;
        float wOver = 14, wNarrow = frac > 0.3F ? 6 + frac * 8 : 0;
        float t = r.nextFloat() * (wCliff + wShelf + wCove + wOver + wNarrow);
        if ((t -= wCliff) < 0) return Kind.CLIFF;
        if ((t -= wShelf) < 0) return Kind.SHELF;
        if ((t -= wCove) < 0) return Kind.COVE;
        if ((t -= wOver) < 0) return Kind.OVERHANG;
        return Kind.NARROWS;
    }

    /** The wall's edge on {@code side} at row i (how far toward the middle the rock reaches). */
    private float wall(int i, int side) {
        return side < 0 ? left[i] : right[i];
    }

    /** How far out (in px, toward the middle) the rock on {@code side} may reach over rows r0..r0+h-1. */
    private float room(int r0, int h, int side) {
        float m = Float.MAX_VALUE;
        for (int k = r0; k < r0 + h && k < left.length; k++) m = Math.min(m, right[k] - left[k] - MIN_GAP);
        return Math.max(0, m);
    }

    /** The outermost point of the wall on {@code side} over rows r0..r0+h-1: a structure's face starts from here. */
    private float anchor(int r0, int h, int side) {
        float a = side < 0 ? -Float.MAX_VALUE : Float.MAX_VALUE;
        for (int k = r0; k < r0 + h && k < left.length; k++) a = side < 0 ? Math.max(a, left[k]) : Math.min(a, right[k]);
        return a;
    }

    /** Pushes the wall on {@code side} out from {@code anchor} by {@code out}, scaled per row by {@code shape} (1 = all of it). */
    private void push(int r0, int side, float anchor, float out, float[] shape) {
        for (int i = 0; i < shape.length && r0 + i < left.length; i++) {
            float reach = Math.round(out * shape[i] / STEP) * STEP;
            if (side < 0) left[r0 + i] = Math.max(left[r0 + i], anchor + reach);
            else right[r0 + i] = Math.min(right[r0 + i], anchor - reach);
        }
    }

    /** How far out a structure can go from {@code anchor} here, in whole blocks, up to {@code want}; 0 if under {@code min}. */
    private float reach(int r0, int h, int side, float anchor, int want, int min) {
        // the face may come no nearer than MIN_GAP to the other wall in any of its rows
        float other = side < 0 ? Float.MAX_VALUE : -Float.MAX_VALUE;
        for (int k = r0; k < r0 + h && k < left.length; k++) other = side < 0 ? Math.min(other, right[k]) : Math.max(other, left[k]);
        float spare = side < 0 ? other - MIN_GAP - anchor : anchor - MIN_GAP - other;
        int blocks = Math.min(want, (int) Math.floor(spare / STEP));
        return blocks < min ? 0 : blocks * STEP;
    }

    private int cliff(Random r, int r0, int side, int h, int out, float edge) {
        float a = anchor(r0, h, side);
        float o = reach(r0, h, side, a, out, 2);
        if (o <= 0) return 0;
        float[] shape = new float[h];
        for (int i = 0; i < h; i++) shape[i] = i == 0 || i == h - 1 ? 0.5F : i == 1 || i == h - 2 ? 0.85F : 1F;
        push(r0, side, a, o, shape);
        return h;
    }

    private int shelf(Random r, int r0, int side, float edge) {
        int h = 2 + r.nextInt(2);
        float a = anchor(r0 - 1, h + 1, side);
        float o = reach(r0, h, side, a, 4 + r.nextInt(4), 4); // 4 blocks: room for one thing to rest on it
        if (o <= 0) return 0;
        float[] shape = h == 2 ? new float[]{1F, 0.55F} : new float[]{1F, 0.7F, 0.35F};
        push(r0, side, a, o, shape);
        return h;
    }

    /** A cliff six rows tall with a bay in rows 2-3: [top row, side, back, mouth], or null if there's no room. */
    private float[] cove(Random r, int r0, int side, float edge) {
        int h = 6;
        float a = anchor(r0, h, side);
        float o = reach(r0, h, side, a, 3 + r.nextInt(3), 2);
        if (o <= 0) return null;
        push(r0, side, a, o, new float[]{0.6F, 1F, 1F, 1F, 1F, 0.6F});
        float face = a - side * Math.round(o / STEP) * STEP;
        // The bay goes through the cliff and 1-2 blocks back into the wall behind it.
        float back = a + side * (1 + r.nextInt(2)) * STEP;
        if (side < 0) back = Math.max(back, -edge + STEP);
        else back = Math.min(back, edge - STEP);
        if (Math.abs(face - back) < 3 * STEP) back = face + side * 3 * STEP;
        if (Math.abs(back) > edge) return null;
        for (int k = r0 + 2; k <= r0 + 3; k++) {
            if (side < 0) left[k] = back;
            else right[k] = back;
        }
        return new float[]{r0 + 2, side, back, face};
    }

    private int overhang(Random r, int r0, int side, float edge) {
        int h = 4;
        float a = anchor(r0, h, side);
        float o = reach(r0, h, side, a, 3 + r.nextInt(3), 2);
        if (o <= 0) return 0;
        push(r0, side, a, o, new float[]{0.7F, 1F, 0.5F, 0.25F});
        return h;
    }

    private int narrows(Random r, int r0, float edge) {
        int h = 3 + r.nextInt(2);
        float spare = room(r0, h, -1);
        int each = Math.min(2 + r.nextInt(2), (int) Math.floor(spare / 2F / STEP));
        if (each < 1) return 0;
        float[] shape = new float[h];
        for (int i = 0; i < h; i++) shape[i] = i == 0 || i == h - 1 ? 0.5F : 1F;
        push(r0, -1, anchor(r0, h, -1), each * STEP, shape);
        push(r0, 1, anchor(r0, h, 1), each * STEP, shape);
        return h;
    }

    public java.util.List<Cove> coves() {
        return coves;
    }

    /** Where the floor treasure rests: the middle of the gap just above the floor. */
    public float floorX() {
        float y = DEPTH - ROW / 2F;
        return Math.round((left(y) + right(y)) / 2F / STEP) * STEP;
    }

    public java.util.List<Shelf> shelves() {
        return shelves;
    }

    /** True for the top row of a shelf (drawn with a lighter top). */
    public boolean isShelfTop(float y) {
        return shelfTopRow[row(y)];
    }

    /** Smooth values in -1..1, one per row: random points every 8 rows, eased between. */
    private static float[] noise(Random r, int rows) {
        int step = 5;
        float[] pts = new float[rows / step + 2];
        for (int i = 0; i < pts.length; i++) pts[i] = r.nextFloat() * 2F - 1F;
        float[] out = new float[rows];
        for (int i = 0; i < rows; i++) {
            int a = i / step;
            float t = (i % step) / (float) step;
            t = t * t * (3 - 2 * t);
            out[i] = pts[a] + (pts[a + 1] - pts[a]) * t;
        }
        return out;
    }

    private int row(float y) {
        int i = (int) Math.floor(y / ROW);
        return Math.max(0, Math.min(left.length - 1, i));
    }

    public float left(float y) {
        return left[row(y)];
    }

    public float right(float y) {
        return right[row(y)];
    }

    /** The narrowest the shaft gets between two depths. */
    public float leftMax(float y0, float y1) {
        float m = -WIDTH;
        for (int i = row(y0); i <= row(y1); i++) m = Math.max(m, left[i]);
        return m;
    }

    public float rightMin(float y0, float y1) {
        float m = WIDTH;
        for (int i = row(y0); i <= row(y1); i++) m = Math.min(m, right[i]);
        return m;
    }
}
