package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveSpace;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The void (space) dive, for a pool whose theme is {@code void} (see {@link DiveSpace}). {@link Dive} hands
 * everything to this when the theme says so; the version's screen doesn't know the difference.
 * <ul>
 *   <li>The hook always flies forward (no sinking): A and D turn it (angular velocity, like tank controls; at the
 *   start, going down, A turns it toward the left of the screen), W slows it. Momentum carries: turning swings the
 *   hook round rather than snapping it. A double tap on A or D dashes sideways. Holding the left mouse button turns
 *   it toward the cursor.</li>
 *   <li>The camera keeps the hook in the middle. The bar on the right is the line left: it runs out as the hook
 *   flies (dashes use it up faster), and then the dive ends with nothing.</li>
 *   <li>The void's "surface" is at the top, where the hook went in: flying back into it ends the dive, as does
 *   hitting an asteroid. The field's other edges turn the hook back.</li>
 *   <li>Things that aren't fish drift and spin. Fish move in ways that have to be chased (darting, fleeing the
 *   hook, circling, skittering, streaking across), and leave a glowing trail that drags the hook the way they went.</li>
 *   <li>The line is drawn where the hook has been: the hook draws it behind itself, back to where it went in.</li>
 *   <li>Meteors are drawn from a tile sheet ({@link VoidTiles}), so their pictures can be edited.</li>
 * </ul>
 *
 * <h2>The lasso test</h2>
 * With the theme {@code lasso} (only reachable from the test command for now) the line is a wall, as in a
 * light-cycle game: touching a catch does nothing; closing a loop of line round one or more catches catches them;
 * crossing the line with nothing inside ends the dive; fish turn back when they meet the line, so it can be used
 * to cut them off and box them in.
 */
final class SpaceDive {
    private static final float TURN_MAX = 3.4F, TURN_ACC = 14F;
    /** How fast the hook's velocity swings round to where it points (lower = more momentum). */
    private static final float GRIP = 2.2F;
    private static final float SLOW = 0.64F;
    private static final float DASH = 165F, DASH_COOLDOWN = 0.5F, DOUBLE_TAP = 0.3F;
    private static final float HOOK_R = 3F, ITEM_R = 11F;
    /** A fish's trail: how long a point of it lasts, how near the hook has to be to be dragged, how hard it drags. */
    private static final float TRAIL_LIFE = 1.0F, TRAIL_R = 13F, TRAIL_DRAG = 125F, DRAG_MAX = 190F;
    /** The hook's own line: a point every this many px flown. */
    private static final float PATH_STEP = 2F;
    /** Lasso: the newest stretch of line the hook can't cross (it is still leaving it), in points. */
    private static final int PATH_SKIP = 10;
    private static final int TRAIL_POINTS = 36;
    private static final float TRAIL_STEP = TRAIL_LIFE / TRAIL_POINTS;

    private enum State { PLAY, CATCH, FAIL, DONE }

    private final int id;
    private final long seed;
    private final List<ItemStack> stacks;
    private final List<float[]> pos;
    private final Gear gear;
    private final Palette pal;
    private final Dive.Sender sender;
    private final List<DiveSpace.Asteroid> rocks;
    private final Fish[] fish;
    /** The lasso test (see the class comment). */
    private final boolean lasso;
    /** Where the hook has been: the line. pathN points, PATH_STEP apart, from where it went in. */
    private final float[] pathX, pathY;
    private int pathN;
    private float sinceLast;
    /** Lasso: what the closing loop caught (entry indexes), and the loop's first point (to draw it closed). */
    private final List<Integer> lassoed = new ArrayList<>();
    private int loopFrom = -1;

    private State state = State.PLAY;
    private float time, animTime;
    private int caught = -1;
    private long lastNanos = -1;
    // the hook
    private float hx = DiveSpace.START_X, hy = DiveSpace.START_Y, vx, vy = DiveSpace.SPEED;
    private float heading = (float) (Math.PI / 2), omega, used;
    private float dragX, dragY;
    // input
    private boolean left, right, up, down, dragging;
    private double mouseX, mouseY;
    private float lastTap = -10F, lastDash = -10F;
    private int lastTapDir;
    // view
    private int width, height, px0, py0, pw, ph;

    SpaceDive(DiveStart p, Dive.Sender sender) {
        this.id = p.id();
        this.seed = p.seed();
        this.stacks = p.stacks();
        this.pos = p.pos();
        this.gear = p.gear() == null ? Gear.NONE : p.gear();
        this.pal = Palette.of(p.colors());
        this.sender = sender;
        this.rocks = DiveSpace.asteroids(p.seed());
        this.lasso = DiveSpace.lasso(p.theme());
        int cap = (int) (DiveSpace.LINE / PATH_STEP) + 64;
        this.pathX = new float[cap];
        this.pathY = new float[cap];
        addPoint(DiveSpace.START_X, 0F);
        addPoint(DiveSpace.START_X, DiveSpace.START_Y);
        this.fish = new Fish[pos.size()];
        for (int i = 0; i < fish.length; i++) if (DiveSpace.swims(pos.get(i))) fish[i] = new Fish(pos.get(i), i);
    }

    int id() {
        return id;
    }

    boolean done() {
        return state == State.DONE;
    }

    // ---- input ---------------------------------------------------------------------------------------------

    void key(int which, boolean pressed) {
        switch (which) {
            case Dive.KEY_UP -> up = pressed;
            case Dive.KEY_DOWN -> down = pressed;
            case Dive.KEY_LEFT -> {
                if (pressed && !left) tap(-1);
                left = pressed;
            }
            case Dive.KEY_RIGHT -> {
                if (pressed && !right) tap(1);
                right = pressed;
            }
            default -> { }
        }
    }

    void mouseDown(double x, double y, int button) {
        if (button == Dive.MOUSE_RIGHT) close();
        else if (button == Dive.MOUSE_LEFT) {
            dragging = true;
            mouseX = x;
            mouseY = y;
        }
    }

    void mouseMoved(double x, double y) {
        if (dragging) {
            mouseX = x;
            mouseY = y;
        }
    }

    void mouseUp(int button) {
        if (button == Dive.MOUSE_LEFT) dragging = false;
    }

    void close() {
        if (state == State.PLAY) sender.result(id, Dive.ABORT, -1);
        state = State.DONE;
    }

    void serverEnded() {
        if (state == State.PLAY) {
            state = State.FAIL;
            animTime = 0;
        }
    }

    void release() {
    }

    private void tap(int dir) {
        if (state != State.PLAY) return;
        boolean doubleTap = dir == lastTapDir && time - lastTap <= DOUBLE_TAP;
        lastTap = time;
        lastTapDir = dir;
        if (doubleTap && time - lastDash >= DASH_COOLDOWN) {
            // sideways to the way it's going: A to the side A turns toward, D the other
            float a = heading + dir * -(float) (Math.PI / 2);
            vx += (float) Math.cos(a) * DASH;
            vy += (float) Math.sin(a) * DASH;
            lastDash = time;
            lastTapDir = 0;
            sound(SoundEvents.FISHING_BOBBER_THROW, 1.5F);
        }
    }

    private static void sound(SoundEvent e, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch));
    }

    // ---- simulation ----------------------------------------------------------------------------------------

    private void step(float dt) {
        time += dt;
        // Turning: A turns clockwise on screen (going down, toward the left), D the other way; the mouse turns
        // toward the cursor. Angular velocity eases toward its target.
        float turnMax = TURN_MAX * gear.steer();
        float want = 0;
        if (left != right) want = (left ? 1 : -1) * turnMax;
        else if (dragging) {
            float sx = sx(hx), sy = sy(hy);
            float to = (float) Math.atan2(mouseY - sy, mouseX - sx);
            float diff = wrap(to - heading);
            want = clamp(diff * 4F, -turnMax, turnMax);
        }
        float dw = want - omega, maxDw = TURN_ACC * dt;
        omega += clamp(dw, -maxDw, maxDw);
        heading = wrap(heading + omega * dt);

        // Steady forward flight: the velocity swings toward where the hook points (momentum carries it round).
        float speed = DiveSpace.SPEED * gear.sink() * (up ? SLOW : 1F);
        float tx = (float) Math.cos(heading) * speed, ty = (float) Math.sin(heading) * speed;
        float k = Math.min(1F, GRIP * dt);
        vx += (tx - vx) * k;
        vy += (ty - vy) * k;

        // Fish move, and their trails drag the hook.
        for (Fish f : fish) if (f != null) f.step(dt);
        float gx = 0, gy = 0;
        for (Fish f : fish) {
            if (f == null) continue;
            f.drag(hx, hy, time, gear.flow());
            gx += f.pullX;
            gy += f.pullY;
        }
        float m = (float) Math.sqrt(gx * gx + gy * gy);
        if (m > DRAG_MAX) { gx *= DRAG_MAX / m; gy *= DRAG_MAX / m; }
        float ease = Math.min(1F, dt * 12F);
        dragX += (gx - dragX) * ease;
        dragY += (gy - dragY) * ease;

        float mx = (vx + dragX) * dt, my = (vy + dragY) * dt, ox = hx, oy = hy;
        hx += mx;
        hy += my;
        float moved = (float) Math.sqrt(mx * mx + my * my);
        used += moved;

        // Lasso: has the hook crossed its own line? Then the loop it closed catches what is inside, or, empty, ends
        // the dive.
        if (lasso) {
            // crossed it in this step, or come up against it (a hook running back along its own line touches it
            // without ever crossing)
            int hit = crossing(ox, oy, hx, hy, pathN - PATH_SKIP);
            if (hit < 0) hit = touching(hx, hy, pathN - PATH_SKIP, 1.6F);
            if (hit >= 0) {
                closeLoop(hit);
                return;
            }
        }
        sinceLast += moved;
        if (sinceLast >= PATH_STEP) {
            sinceLast = 0;
            addPoint(hx, hy);
        }

        // The field's sides and bottom turn the hook back.
        float edge = DiveSpace.FIELD_W / 2F - HOOK_R;
        if (Math.abs(hx) > edge) {
            hx = Math.signum(hx) * edge;
            vx = -vx * 0.5F;
            heading = wrap((float) Math.PI - heading);
        }
        if (hy > DiveSpace.FIELD_H - HOOK_R) {
            hy = DiveSpace.FIELD_H - HOOK_R;
            vy = -vy * 0.5F;
            heading = wrap(-heading);
        }

        // A catch first: touching one in the same moment as a rock still counts. (Not in the lasso test: there
        // only a loop of line catches.)
        float reach = ITEM_R * gear.reach() + HOOK_R;
        float[] at = new float[3];
        for (int i = 0; i < stacks.size() && !lasso; i++) {
            where(i, at);
            if (Math.abs(at[0] - hx) <= reach && Math.abs(at[1] - hy) <= reach) {
                caught = i;
                state = State.CATCH;
                animTime = 0;
                sender.result(id, Dive.CATCH, i);
                sound(SoundEvents.FISHING_BOBBER_SPLASH, 1.4F);
                return;
            }
        }
        if (hy - HOOK_R <= 0) { fail(); return; }                 // back into the surface
        if (used >= DiveSpace.LINE) { fail(); return; }            // out of line
        for (DiveSpace.Asteroid a : rocks) {
            a.at(time, at);
            float dx = at[0] - hx, dy = at[1] - hy, r = a.radius() * 0.85F + HOOK_R;
            if (dx * dx + dy * dy < r * r) { fail(); return; }
        }
    }

    private void addPoint(float x, float y) {
        if (pathN >= pathX.length) return;
        pathX[pathN] = x;
        pathY[pathN] = y;
        pathN++;
    }

    /**
     * Does the step from (ax, ay) to (bx, by) cross the line? Looks at the line's segments 0..upTo-1 and gives the
     * first one crossed (its starting point's index), or -1. Segments nowhere near are skipped cheaply.
     */
    private int crossing(float ax, float ay, float bx, float by, int upTo) {
        float reach = Math.abs(bx - ax) + Math.abs(by - ay) + PATH_STEP * 2;
        for (int i = 0; i + 1 < upTo; i++) {
            float cx = pathX[i], cy = pathY[i];
            if (Math.abs(cx - ax) > reach + 40 || Math.abs(cy - ay) > reach + 40) continue; // the first segment (from the surface) is long
            float dx = pathX[i + 1], dy = pathY[i + 1];
            float d1 = side(cx, cy, dx, dy, ax, ay), d2 = side(cx, cy, dx, dy, bx, by);
            float d3 = side(ax, ay, bx, by, cx, cy), d4 = side(ax, ay, bx, by, dx, dy);
            if ((d1 > 0) != (d2 > 0) && (d3 > 0) != (d4 > 0)) return i;
        }
        return -1;
    }

    /** Is (x, y) within {@code r} of the line's segments 0..upTo-1? Gives the first such segment, or -1. */
    private int touching(float x, float y, int upTo, float r) {
        for (int i = 0; i + 1 < upTo; i++) {
            float cx = pathX[i], cy = pathY[i];
            if (Math.abs(cx - x) > r + 42 || Math.abs(cy - y) > r + 42) continue;
            float dx = pathX[i + 1] - cx, dy = pathY[i + 1] - cy, len2 = dx * dx + dy * dy;
            float t = len2 <= 0 ? 0 : clamp(((x - cx) * dx + (y - cy) * dy) / len2, 0, 1);
            float ex = cx + dx * t - x, ey = cy + dy * t - y;
            if (ex * ex + ey * ey <= r * r) return i;
        }
        return -1;
    }

    private static float side(float ax, float ay, float bx, float by, float px, float py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    /** Lasso: the hook crossed its line at segment {@code from}. Everything inside the loop is caught; nothing = a miss. */
    private void closeLoop(int from) {
        loopFrom = from + 1;
        float[] at = new float[3];
        for (int i = 0; i < stacks.size(); i++) {
            where(i, at);
            if (inLoop(at[0], at[1])) lassoed.add(i);
        }
        if (lassoed.isEmpty()) {
            fail();
            return;
        }
        // fish first (they are the hard ones); the server pays out one catch a dive
        caught = lassoed.get(0);
        for (int i : lassoed) if (fish[i] != null) { caught = i; break; }
        state = State.CATCH;
        animTime = 0;
        sender.result(id, Dive.CATCH, caught);
        sound(SoundEvents.FISHING_BOBBER_SPLASH, 1.4F);
    }

    /** Is (x, y) inside the closed loop (the line's points loopFrom..pathN-1 and the hook)? */
    private boolean inLoop(float x, float y) {
        boolean in = false;
        int n = pathN - loopFrom + 1;
        for (int k = 0, j = n - 1; k < n; j = k++) {
            float xi = k == n - 1 ? hx : pathX[loopFrom + k], yi = k == n - 1 ? hy : pathY[loopFrom + k];
            float xj = j == n - 1 ? hx : pathX[loopFrom + j], yj = j == n - 1 ? hy : pathY[loopFrom + j];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }

    private void fail() {
        state = State.FAIL;
        animTime = 0;
        sender.result(id, Dive.FAIL, -1);
        sound(SoundEvents.STONE_HIT, 0.6F);
    }

    /** Where entry i is now: x, y, and the angle to draw it at. */
    private void where(int i, float[] out) {
        if (fish[i] != null) {
            out[0] = fish[i].x;
            out[1] = fish[i].y;
            out[2] = fish[i].angle;
            return;
        }
        float[] p = pos.get(i);
        DiveSpace.drift(p[0], p[1], p[2], p[3], time, 10F, out);
        out[2] = p[6] * time;
    }

    /**
     * A fish, moved on the client as the dive runs (the server only checks a catch is plausible, not where the fish
     * was). Each keeps its own random numbers, from its entry.
     */
    private final class Fish {
        final int kind;
        final float speed;
        final Random r;
        float x, y, fvx, fvy, angle, timer, cx, cy, orbitA;
        /** Circling: which way round (1 or -1). */
        float lap;
        int phase;
        float pullX, pullY;
        // trail: a ring of points, each x, y, direction x, direction y, time laid
        final float[][] trail = new float[TRAIL_POINTS][5];
        int head = -1;
        float lastLaid = -1;

        Fish(float[] p, int index) {
            this.kind = (int) p[5];
            this.speed = p[3];
            this.r = new Random(Float.floatToIntBits(p[4]) * 31L + index);
            this.x = cx = p[0];
            this.y = cy = p[1];
            float a = p[2];
            float s = kind == DiveSpace.COMET ? speed * 1.1F : speed * 0.3F;
            fvx = (float) Math.cos(a) * s;
            fvy = (float) Math.sin(a) * s;
            orbitA = a;
            lap = (Float.floatToIntBits(speed) & 1) == 0 ? 1 : -1;
            timer = r.nextFloat();
            if (kind == DiveSpace.CIRCLE) {
                // start on its circle, not at the centre
                float rad = circleRadius();
                x = cx + (float) Math.cos(orbitA) * rad;
                y = cy + (float) Math.sin(orbitA) * rad;
            }
        }

        float circleRadius() {
            return 32 + (speed - 90) * 0.6F;
        }

        void step(float dt) {
            timer -= dt;
            float dx = x - hx, dy = y - hy, near = (float) Math.sqrt(dx * dx + dy * dy);
            switch (kind) {
                case DiveSpace.DART -> {
                    // rests, then shoots off (away from the hook if it is close), then slows to rest again
                    if (timer <= 0) {
                        float a = near < 80 ? (float) Math.atan2(dy, dx) + (r.nextFloat() - 0.5F) * 1.4F : r.nextFloat() * 6.2832F;
                        fvx = (float) Math.cos(a) * speed * 1.5F;
                        fvy = (float) Math.sin(a) * speed * 1.5F;
                        timer = 0.9F + r.nextFloat() * 0.9F;
                    }
                    slow(dt, 2.2F);
                }
                case DiveSpace.FLEE -> {
                    // cruises; when the hook is close it bolts straight away for a while, then has to rest
                    if (near < 100 && timer <= -1.0F) timer = 1.4F;
                    if (timer > 0) {
                        float s = Math.max(near, 1);
                        steer(dx / s * speed * 0.9F, dy / s * speed * 0.9F, dt, 5F);
                    } else if (timer > -1.0F) {
                        slow(dt, 1.5F);
                    } else {
                        if (r.nextFloat() < dt * 0.8F) orbitA = r.nextFloat() * 6.2832F;
                        steer((float) Math.cos(orbitA) * 25F, (float) Math.sin(orbitA) * 25F, dt, 1.5F);
                    }
                }
                case DiveSpace.CIRCLE -> {
                    // laps a wide circle round a centre that wanders slowly
                    float rad = circleRadius();
                    orbitA += speed / rad * dt * lap;
                    cx += (float) Math.cos(time * 0.3F + speed) * 10F * dt;
                    cy += (float) Math.sin(time * 0.23F + speed) * 10F * dt;
                    float nx = cx + (float) Math.cos(orbitA) * rad, ny = cy + (float) Math.sin(orbitA) * rad;
                    fvx = (nx - x) / Math.max(dt, 1e-4F);
                    fvy = (ny - y) / Math.max(dt, 1e-4F);
                }
                case DiveSpace.SKITTER -> {
                    // a new direction every quarter to half second, quick
                    if (timer <= 0) {
                        float a = r.nextFloat() * 6.2832F;
                        fvx = (float) Math.cos(a) * speed * 0.85F;
                        fvy = (float) Math.sin(a) * speed * 0.85F;
                        timer = 0.25F + r.nextFloat() * 0.25F;
                    }
                }
                default -> { } // COMET: straight on, turned back by the edges
            }
            if (kind != DiveSpace.CIRCLE) keepIn();
            // Lasso: the line is a wall. A fish about to cross it turns straight back instead.
            if (lasso && crossing(x, y, x + fvx * dt, y + fvy * dt, pathN) >= 0) {
                if (kind == DiveSpace.CIRCLE) {
                    lap = -lap;
                    fvx = fvy = 0;
                } else {
                    fvx = -fvx;
                    fvy = -fvy;
                    orbitA += (float) Math.PI;
                    if (kind == DiveSpace.FLEE && timer > 0) timer = 0; // a bolt into the line ends the bolt
                }
            }
            x += fvx * dt;
            y += fvy * dt;
            if (kind == DiveSpace.CIRCLE) {
                cx = clamp(cx, -DiveSpace.FIELD_W / 2F + 80, DiveSpace.FIELD_W / 2F - 80);
                cy = clamp(cy, 110, DiveSpace.FIELD_H - 80);
            }
            if (fvx * fvx + fvy * fvy > 4) angle = (float) Math.atan2(fvy, fvx);
            // lay a trail point every TRAIL_STEP while moving
            if (time - lastLaid >= TRAIL_STEP) {
                lastLaid = time;
                head = (head + 1) % TRAIL_POINTS;
                float s = (float) Math.sqrt(fvx * fvx + fvy * fvy);
                float[] t = trail[head];
                t[0] = x;
                t[1] = y;
                t[2] = s > 1 ? fvx / s : 0;
                t[3] = s > 1 ? fvy / s : 0;
                t[4] = s > 20 ? time : -100; // a fish sitting still leaves no trail
            }
        }

        private void slow(float dt, float rate) {
            float k = Math.max(0, 1 - rate * dt);
            fvx *= k;
            fvy *= k;
        }

        private void steer(float tx, float ty, float dt, float rate) {
            float k = Math.min(1, rate * dt);
            fvx += (tx - fvx) * k;
            fvy += (ty - fvy) * k;
        }

        /** Turned back from the field's edges and from just under the surface. */
        private void keepIn() {
            float m = 16, w = DiveSpace.FIELD_W / 2F - m;
            if (x < -w && fvx < 0 || x > w && fvx > 0) fvx = -fvx;
            if (y < 40 && fvy < 0 || y > DiveSpace.FIELD_H - m && fvy > 0) fvy = -fvy;
        }

        /** How hard this fish's trail is dragging a hook at (px, py) (into pullX, pullY). */
        void drag(float px, float py, float now, float k) {
            pullX = pullY = 0;
            float best = 0;
            for (float[] t : trail) {
                float age = now - t[4];
                if (age < 0 || age > TRAIL_LIFE) continue;
                float dx = t[0] - px, dy = t[1] - py, d2 = dx * dx + dy * dy;
                if (d2 > TRAIL_R * TRAIL_R) continue;
                float s = (1 - age / TRAIL_LIFE) * (1 - (float) Math.sqrt(d2) / TRAIL_R);
                if (s > best) {
                    best = s;
                    pullX = t[2] * TRAIL_DRAG * s * k;
                    pullY = t[3] * TRAIL_DRAG * s * k;
                }
            }
        }
    }

    // ---- drawing -------------------------------------------------------------------------------------------

    private int sx(float x) {
        return px0 + pw / 2 + Math.round(x - hx);
    }

    private int sy(float y) {
        return py0 + ph / 2 + Math.round(y - hy);
    }

    void frame(Gfx g, int screenWidth, int screenHeight) {
        this.width = screenWidth;
        this.height = screenHeight;
        if (state == State.DONE) return;
        long now = System.nanoTime();
        float dt = lastNanos < 0 ? 0 : Math.min(0.05F, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        if (state == State.PLAY) step(dt);
        else animTime += dt;

        pw = Math.max(192, Math.min(300, this.width - 90)); // wider than a shaft: the hook is fast and goes any way
        ph = Math.max(140, this.height - 44);
        px0 = (this.width - pw) / 2;
        py0 = (this.height - ph) / 2 - 4;

        g.clip(px0, py0, px0 + pw, py0 + ph);
        drawSpace(g);
        drawSurface(g);
        drawEdges(g);
        drawTrails(g);
        drawRocks(g);
        drawItems(g);
        drawLine(g);
        drawHook(g);
        if (state != State.PLAY) drawEnd(g);
        g.unclip();
        drawFrame(g);

        if (state == State.CATCH && animTime > 1.45F || state == State.FAIL && animTime > 1.0F) state = State.DONE;
    }

    /** Deep space, three layers of stars at different depths (nearer ones move more), and a few soft nebulae. */
    private void drawSpace(Gfx g) {
        g.fill(px0, py0, px0 + pw, py0 + ph, pal.space);
        Random nr = new Random(seed * 17 + 5);
        for (int k = 0; k < 5; k++) {
            float wx = (nr.nextFloat() - 0.5F) * DiveSpace.FIELD_W * 1.4F, wy = nr.nextFloat() * DiveSpace.FIELD_H;
            int r0 = 30 + nr.nextInt(40);
            int c = Dive.lerp(pal.space, k % 2 == 0 ? pal.light : pal.deep, 0.5F);
            float par = 0.35F;
            int cx = px0 + pw / 2 + Math.round((wx - hx) * par), cy = py0 + ph / 2 + Math.round((wy - hy) * par);
            for (int ring = 4; ring >= 1; ring--) {
                int rr = r0 * ring / 4, a = 10 + (4 - ring) * 6;
                g.fill(cx - rr, cy - rr * 2 / 3, cx + rr, cy + rr * 2 / 3, (a << 24) | (c & 0xFFFFFF));
            }
        }
        float[] par = {0.15F, 0.4F, 0.75F};
        int tile = 160;
        for (int layer = 0; layer < 3; layer++) {
            float ox = hx * par[layer], oy = hy * par[layer];
            int tx0 = (int) Math.floor((ox - pw / 2F) / tile) - 1, tx1 = (int) Math.floor((ox + pw / 2F) / tile) + 1;
            int ty0 = (int) Math.floor((oy - ph / 2F) / tile) - 1, ty1 = (int) Math.floor((oy + ph / 2F) / tile) + 1;
            for (int ty = ty0; ty <= ty1; ty++) {
                for (int tx = tx0; tx <= tx1; tx++) {
                    Random r = new Random(seed * 31 + tx * 73856093L + ty * 19349663L + layer * 83492791L);
                    int n = 10 + layer * 4;
                    for (int s = 0; s < n; s++) {
                        float wx = tx * tile + r.nextFloat() * tile, wy = ty * tile + r.nextFloat() * tile;
                        float tw = r.nextFloat() * 6.2832F;
                        int x = px0 + pw / 2 + Math.round(wx - ox), y = py0 + ph / 2 + Math.round(wy - oy);
                        if (x < px0 || x >= px0 + pw || y < py0 || y >= py0 + ph) continue;
                        int a = Math.round(90 + 90 * layer / 2F + Mth.sin(time * (1.5F + layer) + tw) * 50);
                        int size = layer == 2 && s % 5 == 0 ? 2 : 1;
                        g.fill(x, y, x + size, y + size, (Math.max(30, Math.min(255, a)) << 24) | (s % 7 == 0 ? pal.light : pal.star) & 0xFFFFFF);
                    }
                }
            }
        }
    }

    /** The surface the hook went in through: the world above, then a rippling edge in the void's colours. */
    private void drawSurface(Gfx g) {
        int surf = sy(0);
        if (surf < py0 - 8) return;
        if (surf > py0) g.fill(px0, py0, px0 + pw, Math.min(py0 + ph, surf), pal.sky);
        if (surf > py0 + ph + 8) return;
        for (int x = 0; x < pw; x += 4) {
            float wx = x + hx;
            int h = Math.round(Mth.sin((wx + time * 14F) * 0.06F) * 2F + Mth.sin((wx - time * 9F) * 0.13F));
            int xs = px0 + x;
            g.fill(xs, surf + h - 2, xs + 4, surf + h, pal.foam);
            g.fill(xs, surf + h, xs + 4, surf + h + 3, pal.light);
            g.fill(xs, surf + h + 3, xs + 4, surf + h + 8, (0x70 << 24) | (pal.deep & 0xFFFFFF));
        }
    }

    /** The field's sides and bottom: a faint glowing band, so the hook turning back there makes sense. */
    private void drawEdges(Gfx g) {
        int l = sx(-DiveSpace.FIELD_W / 2F), r = sx(DiveSpace.FIELD_W / 2F), b = sy(DiveSpace.FIELD_H);
        int glow = (0x40 << 24) | (pal.light & 0xFFFFFF), outside = (0xA0 << 24) | (pal.deep & 0xFFFFFF);
        if (l > px0) { g.fill(px0, py0, l, py0 + ph, outside); g.fill(l, py0, l + 2, py0 + ph, glow); }
        if (r < px0 + pw) { g.fill(r, py0, px0 + pw, py0 + ph, outside); g.fill(r - 2, py0, r, py0 + ph, glow); }
        if (b < py0 + ph) { g.fill(px0, b, px0 + pw, py0 + ph, outside); g.fill(px0, b - 2, px0 + pw, b, glow); }
    }

    /** Each fish's trail: dots from bright and warm at the fish to faint and deep at the tail. */
    private void drawTrails(Gfx g) {
        for (int i = 0; i < fish.length; i++) {
            Fish f = fish[i];
            if (f == null || i == caught || f.head < 0) continue;
            for (int n = TRAIL_POINTS - 1; n >= 0; n--) {
                float[] t = f.trail[(f.head - n + TRAIL_POINTS) % TRAIL_POINTS];
                float age = time - t[4];
                if (age < 0 || age > TRAIL_LIFE) continue;
                float k = 1 - age / TRAIL_LIFE;
                int x = sx(t[0]), y = sy(t[1]);
                if (x < px0 - 4 || x > px0 + pw + 4 || y < py0 - 4 || y > py0 + ph + 4) continue;
                int c = Dive.lerp(pal.deep, k > 0.5F ? Dive.lerp(pal.light, pal.foam, (k - 0.5F) * 2) : pal.light, Math.min(1, k * 2));
                int a = Math.round(200 * k * k);
                int s = k > 0.6F ? 2 : 1;
                g.fill(x - s, y - s, x + s, y + s, (a << 24) | (c & 0xFFFFFF));
            }
        }
    }

    /** Meteors, from the tile sheet: row = size, column = variant, the cell centred on the meteor and turned with it. */
    private void drawRocks(Gfx g) {
        float[] at = new float[3];
        int cell = VoidTiles.CELL;
        for (DiveSpace.Asteroid a : rocks) {
            a.at(time, at);
            int x = sx(at[0]), y = sy(at[1]);
            if (x < px0 - cell || x > px0 + pw + cell || y < py0 - cell || y > py0 + ph + cell) continue;
            g.push();
            g.move(x, y);
            g.turn(at[2]);
            g.move(-cell / 2F, -cell / 2F);
            g.voidTile(a.variant() * cell, a.size() * cell, cell, cell);
            g.pop();
        }
    }

    private void drawItems(Gfx g) {
        float[] at = new float[3];
        for (int i = 0; i < stacks.size(); i++) {
            if (i == caught) continue;
            where(i, at);
            int x = sx(at[0]), y = sy(at[1]);
            if (x < px0 - 20 || x > px0 + pw + 20 || y < py0 - 20 || y > py0 + ph + 20) continue;
            g.push();
            g.move(x, y);
            if (fish[i] != null) {
                // Turned to the way it swims; going right, the sprite is mirrored first, so it's never on its back.
                boolean rightward = Math.cos(at[2]) >= 0;
                g.turn(rightward ? at[2] : at[2] + (float) Math.PI);
                if (rightward) g.flip();
            } else {
                g.turn(at[2]); // drifting things slowly spin
            }
            g.scale(1.5F, 1.5F);
            g.item(stacks.get(i), -8, -8);
            g.pop();
        }
    }

    /**
     * The line: drawn where the hook has been, from where it went in at the surface, as if the hook were drawing
     * it behind itself. Every point and the spot halfway to the next, so it reads as an unbroken line. In the lasso
     * test it is a wall, so it is drawn brighter and thicker, and a closed loop lights up.
     */
    private void drawLine(Gfx g) {
        int c = gear.lineColor() != 0 ? gear.lineColor() : lasso ? 0xFFE8DCFF : 0xB4DDD6F0;
        int w = lasso ? 2 : 1;
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        for (int i = 0; i < pathN; i++) {
            float x0 = pathX[i], y0 = pathY[i];
            boolean lastPoint = i == pathN - 1;
            // the last stretch runs to the hook's eye, which trails behind it
            float x1 = lastPoint ? hx - (float) Math.cos(heading) * 6.5F : pathX[i + 1];
            float y1 = lastPoint ? hy - (float) Math.sin(heading) * 6.5F : pathY[i + 1];
            if (lastPoint && state != State.PLAY) break;
            int steps = Math.max(1, Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
            if (steps > 3 && (sy(Math.max(y0, y1)) < py0 || sy(Math.min(y0, y1)) > py0 + ph)) continue;
            int col = loopFrom >= 0 && i >= loopFrom ? 0xFFFFFFFF : c;
            for (int k = 0; k < steps; k++) {
                float t = k / (float) steps;
                int x = sx(x0 + (x1 - x0) * t), y = sy(y0 + (y1 - y0) * t);
                if (x == lastX && y == lastY || x < px0 || x >= px0 + pw || y < py0 || y >= py0 + ph) continue;
                g.fill(x, y, x + w, y + w, col);
                lastX = x;
                lastY = y;
            }
        }
    }

    /** The hook, turned to the way it points (the bend leading, the eye trailing toward the line). */
    private void drawHook(Gfx g) {
        if (state == State.CATCH) return;
        int x = sx(hx), y = sy(hy);
        g.push();
        g.above(250);
        g.move(x, y);
        g.turn(heading - (float) (Math.PI / 2));
        g.move(-7.5F, -8F);
        g.hook();
        g.pop();
        // slow: a chevron behind the hook
        if (state == State.PLAY && up) {
            int bx = x - Math.round((float) Math.cos(heading) * 16), by = y - Math.round((float) Math.sin(heading) * 16);
            g.fill(bx - 2, by - 2, bx + 2, by + 2, 0xCC7CC8FF);
        }
    }

    /** A catch rises to the middle, big, with sparks; a miss: the void closes in. */
    private void drawEnd(Gfx g) {
        g.push();
        g.above(300);
        float t = animTime;
        if (state == State.CATCH && caught >= 0) {
            float p = clamp(t / 0.45F, 0, 1);
            p = 1 - (1 - p) * (1 - p) * (1 - p);
            int cx = px0 + pw / 2, cy = py0 + ph / 2;
            Random r = new Random(seed);
            for (int k = 0; k < 18; k++) {
                float a = r.nextFloat() * 6.2832F, sp = 40 + r.nextFloat() * 70;
                int x = cx + Math.round((float) Math.cos(a) * sp * t), y = cy + Math.round((float) Math.sin(a) * sp * t);
                int alpha = Math.round(255 * clamp(1 - t / 1.2F, 0, 1));
                g.fill(x, y, x + 2, y + 2, (alpha << 24) | ((k % 3 == 0 ? pal.foam : pal.light) & 0xFFFFFF));
            }
            float s = 1.5F + 1.5F * p;
            g.push();
            g.move(cx, cy);
            g.scale(s, s);
            g.item(stacks.get(caught), -8, -8);
            g.pop();
            // Lasso: everything else the loop held, in a row underneath.
            int others = lassoed.size() - 1, k = 0;
            for (int i : lassoed) {
                if (i == caught) continue;
                g.push();
                g.move(cx + (k - (others - 1) / 2F) * 22F, cy + 44);
                g.scale(1.25F, 1.25F);
                g.item(stacks.get(i), -8, -8);
                g.pop();
                k++;
            }
            if (t > 1.0F) g.fill(px0, py0, px0 + pw, py0 + ph, (Math.round(clamp((t - 1.0F) / 0.45F, 0, 1) * 255) << 24) | (pal.space & 0xFFFFFF));
        } else {
            int a = Math.round(clamp(t / 0.8F, 0, 1) * 230);
            g.fill(px0, py0, px0 + pw, py0 + ph, (a << 24) | (pal.deep & 0xFFFFFF));
        }
        g.pop();
    }

    private void drawFrame(Gfx g) {
        int x0 = px0, y0 = py0, x1 = px0 + pw, y1 = py0 + ph;
        g.fill(x0 - 4, y0 - 4, x1 + 4, y0, 0xFF1E1E24);
        g.fill(x0 - 4, y1, x1 + 4, y1 + 4, 0xFF1E1E24);
        g.fill(x0 - 4, y0, x0, y1, 0xFF1E1E24);
        g.fill(x1, y0, x1 + 4, y1, 0xFF1E1E24);
        g.fill(x0 - 2, y0 - 2, x1 + 2, y0 - 1, 0xFF5A5A66);
        g.fill(x0 - 2, y1 + 1, x1 + 2, y1 + 2, 0xFF5A5A66);
        g.fill(x0 - 2, y0 - 1, x0 - 1, y1 + 1, 0xFF5A5A66);
        g.fill(x1 + 1, y0 - 1, x1 + 2, y1 + 1, 0xFF5A5A66);
        // The line left, on the right: full at the start, empty when it runs out.
        int gx = x1 + 8;
        float left = clamp(1 - used / DiveSpace.LINE, 0, 1);
        g.fill(gx, y0, gx + 4, y1, 0xFF1E1E24);
        int top = y1 - Math.round(left * ph);
        g.fill(gx, top, gx + 4, y1, left < 0.2F ? 0xFFFF6A5A : pal.light);
        g.fill(gx - 2, top - 1, gx + 6, top + 1, 0xFFFFFFFF);
        int metres = Math.max(0, Math.round((DiveSpace.LINE - used) / 16F));
        g.text(Component.translatable(lasso ? "salvagefishing.test.lasso" : "salvagefishing.line", metres), px0 + pw / 2, y0 - 14, 0xFFFFFFFF);
    }

    // ---- helpers -------------------------------------------------------------------------------------------

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    private static float wrap(float a) {
        float twoPi = (float) (Math.PI * 2);
        a %= twoPi;
        if (a > Math.PI) a -= twoPi;
        if (a < -Math.PI) a += twoPi;
        return a;
    }

    /**
     * The void's colours, from the same eight a pool can set (see DivePools): sky = the world above the surface,
     * top = space, mid / bottom unused here, foam and light = the surface's edge and glows, deep = the dark tint,
     * bubble = stars.
     */
    private record Palette(int sky, int space, int foam, int light, int deep, int star) {
        static Palette of(int[] custom) {
            int[] c = {0xFF120A1E, 0xFF07040E, 0xFF06030C, 0xFF020105, 0xFFF0DCFF, 0xFFB48CFF, 0xFF2A1450, 0xFFFFFFFF};
            for (int i = 0; i < c.length && custom != null && i < custom.length; i++) if (custom[i] != 0) c[i] = custom[i];
            return new Palette(c[0], c[1], c[4], c[5], c[6], c[7]);
        }
    }
}
