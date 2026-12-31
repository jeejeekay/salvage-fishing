package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveCourse;
import IGoByJake.salvagefishing.DivePath;
import IGoByJake.salvagefishing.DiveStart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Random;

/**
 * The dive. The hook sinks at a steady pace down a shaft between rock walls; steer it left and right.
 * <ul>
 *   <li>Hold A/D (or the strafe or arrow keys): a slow drift that way.</li>
 *   <li>Jig: a sideways jerk on the line, like a flappy-bird hop. It adds to the hook's speed if it's already going
 *       that way, and replaces it if it's going the other way. Double-tap A/D to jig; while the jig is live (within
 *       {@link #JIG_CHAIN} s of the last one) each single tap jigs again. Jigs are at least {@link #JIG_COOLDOWN} s
 *       apart (an early tap is held until then).</li>
 *   <li>Hold the left mouse button: the hook drifts toward the cursor, at full speed from {@link #DRAG_RANGE} px
 *       away; past {@link #JIG_RANGE} px it jigs toward it instead.</li>
 *   <li>Touching anything snags it: the catch races up on a wave and the screen closes. Hitting rock, or running
 *       out of line at the bottom, ends with nothing. Right-click (or Esc) reels in straight away.</li>
 * </ul>
 * It gets darker the deeper you go, with a little light round the hook. When the floor comes into view the view
 * stops and the hook sinks on to it. Rock is drawn as dark silhouettes over the pool's colours, so any liquid can
 * have its own look with no textures.
 *
 * <h2>Lava</h2>
 * A pool with the lava theme plays differently. The walls stay back and rocks stand in the channel instead. Fish
 * swim big patterns (triangles, zig-zags, meandering loops, laps round a rock: {@link DivePath}), and the lava flows
 * round each pattern with its fish, hardest in the fish's wake, carrying the hook along with it. The currents are
 * gentle: weaker than drifting sideways, and one going up only slows the hook's sinking, never stops it.
 *
 * <h2>Void</h2>
 * A pool with the void theme gets a different game altogether: {@link SpaceDive}.
 *
 * <p>This class is the same on every Minecraft version. It never touches the game's screen or drawing classes
 * directly: the version's {@code DiveScreen} passes input in and hands it a {@link Gfx} to draw with, and
 * {@link Baked} holds the painted textures. Those three small classes are what differs between versions.
 */
public final class Dive {
    /** Result kinds reported to the server. */
    public static final int CATCH = 0, FAIL = 1, ABORT = 2;
    /** Steering keys, as the version's screen reports them. */
    public static final int KEY_LEFT = 0, KEY_RIGHT = 1, KEY_UP = 2, KEY_DOWN = 3;
    /** Mouse buttons, as the version's screen reports them. */
    public static final int MOUSE_LEFT = 0, MOUSE_RIGHT = 1;

    /** How the dive reports what happened to the server (the version's network code). */
    public interface Sender {
        void result(int id, int kind, int index);
    }

    /** Drift: top speed and how fast it's reached; water drag on anything faster. */
    private static final float DRIFT_V = 38F, DRIFT_ACCEL = 110F, DRAG = 2.4F, GLIDE = 22F;
    /** A jig's push (sideways speed), the most sideways speed jigs can build, the gap between jigs, and how long
     *  a jig stays live so single taps keep jigging. */
    private static final float JIG = 100F, JIG_MAX = 210F;
    private static final float JIG_COOLDOWN = 0.5F, JIG_CHAIN = 0.75F, DOUBLE_TAP = 0.3F;
    /** Sink speed in slow mode (30.4/s, the same as before 1.5.0); there is no fast mode, the normal speed is it. */
    private static final float SLOW = 0.64F;
    /** Mouse: drag this far above the hook for slow mode (short, since the hook sits high in the view). */
    private static final float SLOW_REACH = 10F;
    /** Mouse: full drift speed at this distance from the hook (sideways; up/down for slow/fast); a jig past this
     *  plus 40% (a buffer of full drift). */
    private static final float DRAG_RANGE = 25F, JIG_RANGE = DRAG_RANGE * 1.4F;
    private static final float HOOK_R = 2.5F, ITEM_R = 11F;
    /** Lava: the most all the currents at one spot push together, px per second (drifting is 38, sinking 47.5). */
    private static final float FLOW_MAX = 36F;
    private static final float START_DEPTH = -40F;

    private enum State { PLAY, CATCH, FAIL, DONE }

    private final int id;
    private final DiveCourse course;
    private final Theme theme;
    private final List<ItemStack> stacks;
    private final List<float[]> pos;
    private final long seed;
    /** Lava: the loop each entry swims round (null for one that doesn't), and the box each loop's current fits in. */
    private final DivePath[] paths;
    private final float[][] pathBox;
    /** Lava: the current at the hook, px per second (eased, so the hook isn't jerked at a current's edge). */
    private float flowX, flowY;

    private State state = State.PLAY;
    private float hookX, vx, depth = START_DEPTH, time;
    private long lastNanos = -1;
    private float animTime;
    private int caught = -1;
    private boolean left, right, up, down, dragging;
    /** Sink speed: 1, or slow (W / drag up). */
    private float sink = 1F;
    private double mouseYNow;
    private double mouseXNow;
    private float lastJig = -10F, lastTap = -10F;
    private int chain, lastTapDir, pendingJig, lastJigDir;
    // The line: its top end follows the hook loosely; a jig yanks it sideways and makes it bow.
    private float lineTop, lineTopV, bend, bendV, hookAngle;

    private final Sender sender;
    /** The screen's size in GUI pixels, set each frame. */
    private int width, height;

    /** How the player's tackle changes the dive (weight, bite window, line colour). */
    private final IGoByJake.salvagefishing.Gear gear;
    /** Whether the rock is drawn from the terrain tile sheet (see {@link TerrainTiles}) or painted in the pool's own colours. */
    private final boolean tiled;
    /** A void (space) dive: everything is handed to this (see {@link SpaceDive}); null for water and lava. */
    private final SpaceDive space;

    public Dive(DiveStart p, Sender sender) {
        this.space = IGoByJake.salvagefishing.DiveSpace.isVoid(p.theme()) ? new SpaceDive(p, sender) : null;
        this.sender = sender;
        this.id = p.id();
        this.seed = p.seed();
        this.course = new DiveCourse(space != null ? 0L : p.seed(), DiveCourse.isLava(p.theme()));
        this.theme = Theme.of(p.theme(), p.colors());
        // Rock comes from the theme's tile sheet, unless the pool has its own rock colours (mid, bottom, light).
        int[] own = p.colors();
        this.tiled = own == null || (own.length <= 2 || own[2] == 0) && (own.length <= 3 || own[3] == 0) && (own.length <= 5 || own[5] == 0);
        this.stacks = p.stacks();
        this.pos = p.pos();
        this.gear = p.gear() == null ? IGoByJake.salvagefishing.Gear.NONE : p.gear();
        this.paths = new DivePath[pos.size()];
        this.pathBox = new float[pos.size()][];
        for (int i = 0; i < paths.length; i++) {
            if (!course.lava() || !DivePath.loops(pos.get(i))) continue;
            paths[i] = DivePath.of(pos.get(i));
            pathBox[i] = paths[i].bounds();
        }
    }

    public int id() {
        return this.id;
    }

    /**
     * True once the dive is over. The version's screen checks this every tick and closes itself; the dive never
     * closes the screen in the middle of drawing a frame, because newer Minecraft versions only really draw the
     * frame afterwards, and by then the painted textures would be gone.
     */
    public boolean done() {
        if (space != null) return space.done();
        return state == State.DONE;
    }

    // ---- input ---------------------------------------------------------------------------------------------

    /** A steering key went down or up. */
    public void key(int which, boolean pressed) {
        if (space != null) { space.key(which, pressed); return; }
        switch (which) {
            case KEY_UP -> up = pressed;
            case KEY_DOWN -> down = pressed;
            case KEY_LEFT -> {
                if (pressed && !left) tap(-1);
                left = pressed;
            }
            case KEY_RIGHT -> {
                if (pressed && !right) tap(1);
                right = pressed;
            }
            default -> { }
        }
    }

    /** A mouse button went down at (x, y). Right-click reels in. */
    public void mouseDown(double x, double y, int button) {
        if (space != null) { space.mouseDown(x, y, button); return; }
        if (button == MOUSE_RIGHT) {
            close();
        } else if (button == MOUSE_LEFT) {
            dragging = true;
            mouseXNow = x;
            mouseYNow = y;
        }
    }

    public void mouseMoved(double x, double y) {
        if (space != null) { space.mouseMoved(x, y); return; }
        if (dragging) {
            mouseXNow = x;
            mouseYNow = y;
        }
    }

    public void mouseUp(int button) {
        if (space != null) { space.mouseUp(button); return; }
        if (button == MOUSE_LEFT) dragging = false;
    }

    /** The screen is closing (Esc, or anything else that closes it): a dive still going is reeled in. */
    public void close() {
        if (space != null) { space.close(); return; }
        if (state == State.PLAY) send(ABORT, -1);
        state = State.DONE;
    }

    /** The server cut the dive short. */
    public void serverEnded() {
        if (space != null) { space.serverEnded(); return; }
        if (state == State.PLAY) {
            state = State.FAIL;
            animTime = 0;
        }
    }

    private void send(int kind, int index) {
        sender.result(this.id, kind, index);
    }

    private static void sound(SoundEvent e, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(e), pitch, 0.25F));
    }

    // ---- simulation ----------------------------------------------------------------------------------------

    /**
     * Where entry i is at time t, and which way it faces: [x, y, heading]. Heading 0 = left (how item sprites are
     * drawn), 1 = right, 2 = down, 3 = up. Back-and-forth swimmers cross their stretch at a steady speed; fast
     * swimmers lap a square (right along the top, down, left along the bottom, up), turning 90 degrees at each corner.
     * A lava fish on its loop: heading 4, and a fourth number, the angle it is swimming at (0 = right, clockwise).
     */
    private float[] motion(int i, float t) {
        float[] p = pos.get(i);
        if (paths[i] != null) {
            float[] at = new float[4];
            paths[i].at(DivePath.where(p, paths[i], t), at);
            float dir = p[3] < 0 ? -1 : 1;
            return new float[]{at[0], at[1], 4, (float) Math.atan2(at[3] * dir, at[2] * dir)};
        }
        float rx = p[2], speed = p[3], ry = p.length > 6 ? p[6] : 0;
        if (p[5] == 0 || rx <= 0 || speed <= 0) return new float[]{p[0], p[1], p[5] == 0 && ry == 1 ? 1 : 0}; // still: a 1 here means it faces right
        if (p[5] == 2 && ry > 0) {
            float lap = 4 * rx + 4 * ry;
            float u = ((t * speed + p[4] * lap) % lap + lap) % lap;
            if (u < 2 * rx) return new float[]{p[0] - rx + u, p[1] - ry, 1};
            u -= 2 * rx;
            if (u < 2 * ry) return new float[]{p[0] + rx, p[1] - ry + u, 2};
            u -= 2 * ry;
            if (u < 2 * rx) return new float[]{p[0] + rx - u, p[1] + ry, 0};
            u -= 2 * rx;
            return new float[]{p[0] - rx, p[1] + ry - u, 3};
        }
        float lap = 4 * rx;
        float u = ((t * speed + p[4] * lap) % lap + lap) % lap;
        return new float[]{p[0] + (u < 2 * rx ? u - rx : 3 * rx - u), p[1], u < 2 * rx ? 1 : 0};
    }

    /** A key tap toward dir: the first jig needs a double tap; while a jig is live, every tap the same way jigs
     *  again. A tap the other way doesn't: it just steers against the jig (a double tap jigs back). */
    private void tap(int dir) {
        if (state != State.PLAY) return;
        boolean live = chain > 0 && time - lastJig <= JIG_CHAIN && dir == lastJigDir;
        boolean doubleTap = dir == lastTapDir && time - lastTap <= DOUBLE_TAP;
        lastTap = time;
        lastTapDir = dir;
        if (live || doubleTap) {
            if (time - lastJig >= JIG_COOLDOWN) jig(dir);
            else pendingJig = dir; // held until the cooldown ends
            lastTapDir = 0;
        }
    }

    private boolean canJig() {
        return time - lastJig >= JIG_COOLDOWN;
    }

    private void jig(int dir) {
        chain = time - lastJig <= JIG_CHAIN ? chain + 1 : 1;
        float size = JIG;
        // Keeps the hook's momentum going the same way; going the other way, the jig replaces it.
        if (dir != lastJigDir) chain = 1;
        lastJigDir = dir;
        vx = vx * dir > 0 ? dir * Math.min(JIG_MAX, Math.abs(vx) + JIG) : dir * JIG;
        lastJig = time;
        pendingJig = 0;
        lineTopV += dir * size * 1.4F;  // the line is yanked first...
        bendV += dir * size * 2.2F;     // ...and bows with it
        sound(SoundEvents.FISHING_BOBBER_THROW, 1.5F);
    }

    private void step(float dt) {
        time += dt;
        if (chain > 0 && time - lastJig > JIG_CHAIN && pendingJig == 0) chain = 0;
        if (pendingJig != 0 && canJig()) {
            if (time - lastJig <= JIG_CHAIN + 0.05F) jig(pendingJig);
            else pendingJig = 0;
        }

        // Drift toward the held key, or toward the mouse while it's in reach; jig toward a far-off mouse.
        int dir = (right ? 1 : 0) - (left ? 1 : 0);
        float target = Float.NaN;
        if (dir != 0) target = dir * DRIFT_V;
        else if (dragging) {
            float dx = (float) (mouseXNow - sx(hookX));
            if (Math.abs(dx) > JIG_RANGE) {
                if (canJig()) jig((int) Math.signum(dx));
                target = Math.signum(dx) * DRIFT_V; // keep drifting toward it between jigs
            } else {
                target = clamp(dx / DRAG_RANGE, -1F, 1F) * DRIFT_V;
            }
        }
        boolean fast = Math.abs(vx) > DRIFT_V;
        if (!Float.isNaN(target) && !(fast && Math.signum(vx) == Math.signum(target))) {
            float d = target - vx, max = DRIFT_ACCEL * dt;
            vx += clamp(d, -max, max);
        }
        if (fast) {
            // Water drag after a jig, but only down to drift speed: the hook carries on rather than stopping dead.
            float slowed = vx * (float) Math.exp(-DRAG * dt);
            vx = Math.abs(slowed) < DRIFT_V ? Math.signum(vx) * DRIFT_V : slowed;
        } else if (Float.isNaN(target)) {
            vx -= clamp(vx, -GLIDE * dt, GLIDE * dt);             // no input: a slow glide to a stop
        }
        // Lava: the currents the fish drag behind them carry the hook along (on top of its own steering and sinking).
        float fx = 0, fy = 0;
        if (course.lava() && depth > 0) {
            float[] f = new float[2];
            for (int i = 0; i < paths.length; i++) if (paths[i] != null && i != caught) paths[i].flow(pos.get(i), time, hookX, depth, f);
            float m = (float) Math.sqrt(f[0] * f[0] + f[1] * f[1]);
            if (m > FLOW_MAX) { f[0] *= FLOW_MAX / m; f[1] *= FLOW_MAX / m; }
            fx = f[0];
            fy = f[1];
        }
        float ease = Math.min(1F, dt * 14F);
        flowX += (fx - flowX) * ease;
        flowY += (fy - flowY) * ease;
        bendV += flowX * 1.5F * dt; // the line bows with the current
        float nx = hookX + (vx * gear.steer() + flowX * gear.flow()) * dt, edge = DiveCourse.WIDTH / 2F - HOOK_R;
        if (Math.abs(nx) > edge) vx = 0;
        hookX = clamp(nx, -edge, edge);

        // The line's top end trails the hook on a spring; the bow swings and settles.
        lineTopV += (8F * (hookX - lineTop) - 4F * lineTopV) * dt;
        lineTop += lineTopV * dt;
        bendV += (-55F * bend - 5F * bendV) * dt;
        bend += bendV * dt;
        // Slow: W, or the mouse dragged more than SLOW_REACH above the hook. (No fast mode.)
        boolean slow = up || dragging && mouseYNow - hookScreenY < -SLOW_REACH;
        sink = slow ? SLOW : 1F;
        // A current going up only slows the hook: it always keeps at least 40% of its own sinking, so it never stops.
        float own = DiveCourse.SPEED * sink * gear.sink();
        depth += (own + Math.max(flowY * gear.flow(), -0.6F * own)) * dt;

        // A catch first: touching a catch in the same moment as rock still counts.
        float bx = hookX, by = depth;
        for (int i = 0; i < stacks.size(); i++) {
            float[] m = motion(i, time);
            float reach = ITEM_R * gear.reach() + HOOK_R;
            if (Math.abs(m[1] - by) > reach) continue;
            if (Math.abs(m[0] - bx) <= reach) {
                caught = i;
                state = State.CATCH;
                animTime = 0;
                send(CATCH, i);
                sound(theme.lava ? SoundEvents.LAVA_POP : SoundEvents.FISHING_BOBBER_SPLASH, 1.0F);
                return;
            }
        }
        if (depth + HOOK_R >= DiveCourse.DEPTH) { fail(); return; }
        if (by > 0) {
            float l = course.leftMax(by - HOOK_R, by + HOOK_R), r = course.rightMin(by - HOOK_R, by + HOOK_R);
            if (bx - HOOK_R < l || bx + HOOK_R > r) { fail(); return; }
            if (course.rockInAt(time, bx - HOOK_R, by - HOOK_R, bx + HOOK_R, by + HOOK_R)) { fail(); return; }
        }
    }


    private void fail() {
        state = State.FAIL;
        animTime = 0;
        send(FAIL, -1);
        sound(SoundEvent.createVariableRangeEvent(IGoByJake.salvagefishing.Ids.of("minecraft:block.stone.hit")), 0.8F);
        sound(theme.lava ? SoundEvents.LAVA_POP : SoundEvents.GENERIC_SPLASH, 0.9F);
    }

    // ---- drawing -------------------------------------------------------------------------------------------

    private int px0, py0, pw, ph, hookScreenY;
    /** The world depth at the top of the view: follows the hook, but stops once the floor is 80% down the view. */
    private float camTop;

    private int sx(float x) {
        return px0 + pw / 2 + Math.round(x);
    }

    private int sy(float y) {
        return py0 + Math.round(y - camTop);
    }

    /** One frame: moves the dive on by the time since the last frame, then draws it. */
    public void frame(Gfx g, int screenWidth, int screenHeight) {
        if (space != null) { space.frame(g, screenWidth, screenHeight); return; }
        this.width = screenWidth;
        this.height = screenHeight;
        if (state == State.DONE) return; // over: nothing more to show while the screen closes
        if (bakedFor != viewHeight()) bake(viewHeight());
        long now = System.nanoTime();
        float dt = lastNanos < 0 ? 0 : Math.min(0.05F, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        if (state == State.PLAY) step(dt);
        else if (state != State.DONE) animTime += dt;

        pw = DiveCourse.WIDTH;
        ph = viewHeight();
        px0 = (this.width - pw) / 2;
        py0 = (this.height - ph) / 2 - 4;
        camTop = Math.min(depth - ph * 0.3F, DiveCourse.DEPTH - ph * 0.8F);
        hookScreenY = sy(depth);

        g.clip(px0, py0, px0 + pw, py0 + ph);
        drawWater(g);
        drawBackdrop(g);
        drawWalls(g);
        drawWeeds(g);
        drawFlows(g);
        drawItems(g);
        drawDark(g);
        drawHook(g);
        if (state == State.CATCH || state == State.FAIL) drawEnd(g);
        g.unclip();
        drawFrame(g);

        if (state == State.CATCH && animTime > 1.45F || state == State.FAIL && animTime > 1.0F) {
            state = State.DONE; // the screen closes itself on its next tick (see done())
        }
    }

    private void drawWater(Gfx g) {
        int top = py0, bottom = py0 + ph;
        int surf = sy(0);
        // Sky down to the surface, then water in 4-deep bands fixed to the world (not the screen), so bands and
        // the sky/water edge move with the scroll instead of flickering between colours.
        if (surf > top) g.fill(px0, top, px0 + pw, Math.min(bottom, surf), theme.sky);
        int firstBand = Math.max(0, (int) Math.floor(camTop / 4F));
        for (int b = firstBand; ; b++) {
            int y0 = sy(b * 4F), y1 = sy(b * 4F + 4F);
            if (y0 >= bottom) break;
            float f = (float) Math.pow(clamp(b * 4F / DiveCourse.DEPTH, 0, 1), 0.8);
            int c = f < 0.5F ? lerp(theme.top, theme.mid, f * 2) : lerp(theme.mid, theme.bottom, (f - 0.5F) * 2);
            g.fill(px0, Math.max(top, y0), px0 + pw, Math.min(bottom, y1), c);
        }
        // The surface: gentle drifting waves, each 4-wide column filled solidly from sky to water so no gaps open.
        if (surf > top - 8 && surf < bottom + 8) {
            for (int x = 0; x < pw; x += 4) {
                int h = Math.round(Mth.sin((x + time * 10F) * 0.07F) * 2F);
                int xs = px0 + x;
                if (h < 0) g.fill(xs, surf + h, xs + 4, surf, theme.top);   // crest above the line: water
                if (h > 0) g.fill(xs, surf, xs + 4, surf + h, theme.sky);   // trough below the line: sky
                g.fill(xs, surf + h - 2, xs + 4, surf + h, theme.foam);
                g.fill(xs, surf + h, xs + 4, surf + h + 2, theme.light);
            }
        }
        // Bubbles (or embers) drifting up.
        Random r = new Random(seed * 31);
        for (int k = 0; k < 40; k++) {
            float bx = r.nextFloat() * pw;
            float base = r.nextFloat() * (DiveCourse.DEPTH + 200);
            float wy = base - (time * (12 + r.nextFloat() * 10)) % 200F;
            int y = sy(wy), x = px0 + Math.round(bx + Mth.sin(time * 2 + k) * 2);
            if (y < top || y > bottom || wy < 0) continue;
            g.fill(x, y, x + 2, y + 2, theme.bubble);
        }
    }

    // ---- rock, floor and backdrop ------------------------------------------------------------------------------
    //
    // The look borrows from the DS salvage game (dark rounded rock framing blue water, a far cave wall, light from
    // the surface) in Minecraft's terms: rock and sand are drawn as 8 px blocks of 2 px texels with a little speckle,
    // lit on the faces that meet the water (tops brightest, the light comes from above), darkening into the rock
    // away from the water so the walls read as silhouettes. Outer corners lose a texel so the rock looks worn
    // round. Everything is coloured from the pool's theme, so lava and modded liquids keep their own look.
    //
    // None of it changes during a dive, so it is painted once (init) into three textures, one GUI pixel per texel:
    // the rock and floor for the whole shaft, the far wall, and the light shafts. Each frame just shows the visible
    // part of each (three quads). Only the seagrass sways, from a list worked out at the same time.

    /** Block and texel size, GUI px. */
    private static final int TILE = 8, TEXEL = 2;
    /** The backdrop scrolls at this fraction of the camera's speed. */
    private static final float PARALLAX = 0.5F;
    /** Light shafts reach this deep. */
    private static final int SHAFT_DEPTH = 360;
    private Baked rockTex, farTex, shaftTex;
    private int rockH, farH;
    /**
     * The rock and floor as tiles from the theme's terrain sheet (see {@link TerrainTiles}): one entry per 8 px
     * block, row by row, -1 = open, else the tile's column + 256 x its row. Null when the pool has its own rock
     * colours: then the rock is painted in code (rockTex), as it always was.
     */
    private int[] tiles;
    private int tileRows;
    /** The same for each drifting rock (lava): its own blocks, row by row, drawn where the rock is each frame. */
    private int[][] driftTiles;
    /** Seagrass: {world x, ground y, length in texels, phase}. */
    private final java.util.List<float[]> weeds = new java.util.ArrayList<>();
    private int bakedFor = -1;

    private int viewHeight() {
        return Math.max(140, this.height - 44);
    }

    /** Frees the painted textures (the screen was removed). They are painted again if another frame is drawn. */
    public void release() {
        if (space != null) { space.release(); return; }
        if (rockTex != null) rockTex.release();
        if (farTex != null) farTex.release();
        if (shaftTex != null) shaftTex.release();
        rockTex = farTex = shaftTex = null;
        tiles = null;
        driftTiles = null;
        bakedFor = -1;
    }

    /** Paints the rock, far wall and light shafts for this dive (and a view this tall). */
    private void bake(int viewH) {
        release();
        bakedFor = viewH;
        pw = DiveCourse.WIDTH;
        String key = "dive/" + this.id + "_" + Integer.toHexString(System.identityHashCode(this));
        // the view's bottom goes at most 20% of a view past the floor
        rockH = DiveCourse.DEPTH + viewH / 5 + TILE * 2;
        if (tiled) {
            layTiles();
        } else {
            rockTex = new Baked(key + "_rock", pw, rockH);
            paintRock(rockTex);
            rockTex.upload();
        }
        layDrift();
        farH = Math.round(DiveCourse.DEPTH * PARALLAX) + viewH + TILE;
        farTex = new Baked(key + "_far", pw, farH);
        paintFar(farTex);
        farTex.upload();
        if (!theme.lava) {
            shaftTex = new Baked(key + "_shafts", pw, SHAFT_DEPTH);
            paintShafts(shaftTex);
            shaftTex.upload();
        }
        findWeeds();
    }

    private static void rect(Baked img, int x0, int y0, int x1, int y1, int argb) {
        x0 = Math.max(0, x0); y0 = Math.max(0, y0);
        x1 = Math.min(img.width(), x1); y1 = Math.min(img.height(), y1);
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) img.set(x, y, argb);
    }

    /** Rock (or the floor) at world (x, y)? x is from the middle of the shaft, y down from the surface. */
    private boolean solid(float x, float y) {
        if (y < 0) return false;
        if (x < -DiveCourse.WIDTH / 2F || x >= DiveCourse.WIDTH / 2F) return true;
        if (y >= DiveCourse.DEPTH) return true;
        return x < course.left(y) || x >= course.right(y) || course.rockAt(x, y);
    }

    /** How deep into the rock the block at (x, y) is: 1 next to water, 2 a block in, 3 deeper. */
    private int depthInRock(float cx, float cy) {
        for (int d = 1; d <= 2; d++)
            for (int i = -d; i <= d; i++)
                for (int j = -d; j <= d; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != d) continue;
                    if (!solid(cx + i * TILE, cy + j * TILE)) return d;
                }
        return 3;
    }

    private static int hash(int x, int y, long seed) {
        long h = x * 73856093L ^ y * 19349663L ^ seed * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (int) h;
    }

    /** Is block (cx, cy) floor sand (under the shaft's last opening)? DEPTH isn't a multiple of 8: go by the centre. */
    private boolean sandAt(float cx, float cy) {
        return cy >= DiveCourse.DEPTH && cx >= course.left(DiveCourse.DEPTH - 1) && cx < course.right(DiveCourse.DEPTH - 1);
    }

    /**
     * Picks a tile for every rock and floor block of the shaft (the rules are in {@link TerrainTiles}; they are the
     * ones {@link #paintRock} paints by, so the first sheets look the same as the painted rock).
     */
    private void layTiles() {
        int cols = DiveCourse.WIDTH / TILE;
        tileRows = (rockH + TILE - 1) / TILE;
        tiles = new int[cols * tileRows];
        for (int row = 0; row < tileRows; row++) {
            for (int tx = 0; tx < cols; tx++) {
                float cx = -DiveCourse.WIDTH / 2F + tx * TILE + TILE / 2F, cy = row * TILE + TILE / 2F;
                int at = row * cols + tx;
                if (!solid(cx, cy)) {
                    tiles[at] = -1;
                    continue;
                }
                int pick = hash(tx, row, seed * 31 + 7) >>> 8;
                boolean up = !solid(cx, cy - TILE);
                if (sandAt(cx, cy)) {
                    tiles[at] = (up ? 0 : 8) + (pick & 7) + 256 * TerrainTiles.ROW_FLOOR;
                    continue;
                }
                int open = (up ? TerrainTiles.UP : 0) | (!solid(cx + TILE, cy) ? TerrainTiles.RIGHT : 0)
                        | (!solid(cx, cy + TILE) ? TerrainTiles.DOWN : 0) | (!solid(cx - TILE, cy) ? TerrainTiles.LEFT : 0);
                if (open != 0) {
                    boolean shelf = up && (course.isShelfTop(row * TILE + TILE) || course.isShelfTop(row * TILE));
                    tiles[at] = open + 256 * (shelf ? TerrainTiles.ROW_SHELF : pick & 1);
                } else {
                    int d = depthInRock(cx, cy);
                    tiles[at] = d == 1 ? 256 * (pick & 1) : (d == 2 ? 0 : 8) + (pick & 7) + 256 * TerrainTiles.ROW_INSIDE;
                }
            }
        }
    }

    /** Picks the tiles of the drifting rocks: as {@link #layTiles} does, each rock on its own. */
    private void layDrift() {
        java.util.List<DiveCourse.Rock> rocks = course.rocks();
        driftTiles = new int[rocks.size()][];
        for (int k = 0; k < rocks.size(); k++) {
            DiveCourse.Rock rk = rocks.get(k);
            if (!rk.drifts()) continue;
            int w = Math.round((rk.x1() - rk.x0()) / TILE), h = Math.round((rk.bottom() - rk.top()) / TILE);
            int[] out = new int[w * h];
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++) {
                    if (!rk.cell(i, j)) { out[j * w + i] = -1; continue; }
                    int pick = hash(i + 37 * k, j, seed * 31 + 11) >>> 8;
                    int open = (!rk.cell(i, j - 1) ? TerrainTiles.UP : 0) | (!rk.cell(i + 1, j) ? TerrainTiles.RIGHT : 0)
                            | (!rk.cell(i, j + 1) ? TerrainTiles.DOWN : 0) | (!rk.cell(i - 1, j) ? TerrainTiles.LEFT : 0);
                    if (open != 0) { out[j * w + i] = open + 256 * (pick & 1); continue; }
                    boolean corner = !rk.cell(i - 1, j - 1) || !rk.cell(i + 1, j - 1) || !rk.cell(i - 1, j + 1) || !rk.cell(i + 1, j + 1);
                    out[j * w + i] = corner ? 256 * (pick & 1) : (pick & 7) + 256 * TerrainTiles.ROW_INSIDE;
                }
            }
            driftTiles[k] = out;
        }
    }

    /**
     * The drifting rocks (lava), where they are now. From the tile sheet, or for a pool with its own rock colours
     * as plain blocks in those colours with lit edges.
     */
    private void drawDrift(Gfx g) {
        if (driftTiles == null) return;
        java.util.List<DiveCourse.Rock> rocks = course.rocks();
        int t = Math.round(camTop);
        int rock = lerp(theme.mid, 0xFF000000, 0.45F), rim = lerp(theme.light, rock, 0.5F), under = lerp(rock, 0xFF000000, 0.5F);
        for (int k = 0; k < rocks.size() && k < driftTiles.length; k++) {
            int[] codes = driftTiles[k];
            DiveCourse.Rock rk = rocks.get(k);
            if (codes == null || rk.bottom() - t < 0 || rk.top() - t > ph) continue;
            int w = Math.round((rk.x1() - rk.x0()) / TILE);
            g.push();
            // to the pixel across (it moves smoothly), on the block lines down (like the rest of the rock)
            g.move(px0 + pw / 2F + rk.x0() + rk.dx(time), py0 + rk.top() - t);
            for (int at = 0; at < codes.length; at++) {
                int code = codes[at];
                if (code < 0) continue;
                int x = at % w * TILE, y = at / w * TILE;
                if (tiles != null) {
                    g.terrain(theme.lava, x, y, (code & 255) * TILE, (code >> 8) * TILE, TILE, TILE);
                    continue;
                }
                g.fill(x, y, x + TILE, y + TILE, rock);
                if ((code >> 8) < TerrainTiles.ROW_SHELF) {
                    if ((code & TerrainTiles.UP) != 0) g.fill(x, y, x + TILE, y + TEXEL, rim);
                    if ((code & TerrainTiles.DOWN) != 0) g.fill(x, y + TILE - TEXEL, x + TILE, y + TILE, under);
                }
            }
            g.pop();
        }
    }

    /** The whole shaft's rock and floor, texture row = world depth. */
    private void paintRock(Baked img) {
        int w = DiveCourse.WIDTH;
        // Rock is the water's middle colour pushed toward black. Sand is sand-coloured (not tinted by the water):
        // Minecraft sand's base, a darker and a lighter grain, a lighter top.
        int rockLit = lerp(theme.mid, 0xFF000000, 0.35F), rock = lerp(theme.mid, 0xFF000000, 0.55F);
        int rockDeep = lerp(theme.bottom, 0xFF000000, 0.65F);
        int rim = lerp(theme.light, rock, 0.5F), rimSide = lerp(theme.light, rock, 0.75F), under = lerp(rock, 0xFF000000, 0.5F);
        int sand = theme.lava ? 0xFF3A2620 : 0xFFC9B784, sandDark = theme.lava ? 0xFF2A1A16 : 0xFFB09E6C;
        int sandLight = theme.lava ? 0xFF5A3424 : 0xFFDCCB98, sandTop = theme.lava ? 0xFF6A3A22 : 0xFFE6D8A8;
        for (int wy = 0; wy < rockH; wy += TILE) {
            for (int tx = 0; tx < w / TILE; tx++) {
                float wx = -w / 2F + tx * TILE, cx = wx + TILE / 2F, cy = wy + TILE / 2F;
                if (!solid(cx, cy)) continue;
                boolean isSand = sandAt(cx, cy);
                int x0 = tx * TILE, x1 = x0 + TILE, y0 = isSand ? Math.max(wy, DiveCourse.DEPTH) : wy, y1 = wy + TILE;
                int d = depthInRock(cx, cy);
                int base = isSand ? sand : d == 1 ? rockLit : d == 2 ? rock : rockDeep;
                boolean wUp = !solid(cx, cy - TILE), wDown = !solid(cx, cy + TILE), wLeft = !solid(cx - TILE, cy), wRight = !solid(cx + TILE, cy);
                // worn corners: an outside corner (water on both sides of it) loses its corner texel
                boolean tl = wUp && wLeft, tr = wUp && wRight, bl = wDown && wLeft, br = wDown && wRight;
                rect(img, x0 + (tl ? TEXEL : 0), y0, x1 - (tr ? TEXEL : 0), y0 + TEXEL, base);
                rect(img, x0, y0 + TEXEL, x1, y1 - TEXEL, base);
                rect(img, x0 + (bl ? TEXEL : 0), y1 - TEXEL, x1 - (br ? TEXEL : 0), y1, base);
                // grain: sand gets more of it, finer; rock a few texels lighter or darker
                int specks = isSand ? 7 : 4;
                for (int k = 0; k < specks; k++) {
                    int h = hash(tx * 8 + k, wy / TILE, seed);
                    int u = (h >>> 4) & 3, v = (h >>> 6) & 3;
                    if ((u == 0 || u == 3) && (v == 0 || v == 3) && !isSand) continue; // keep rock corners clean
                    int ex = x0 + u * TEXEL, ey = y0 + v * TEXEL;
                    if (ey + TEXEL > y1) continue;
                    boolean dark = ((h >>> 9) & 1) == 0;
                    int c = isSand ? (dark ? sandDark : sandLight) : dark ? lerp(base, 0xFF000000, 0.18F) : lerp(base, rimSide, 0.25F);
                    rect(img, ex, ey, ex + TEXEL, ey + TEXEL, c);
                }
                if (isSand) {
                    if (wUp) rect(img, x0, y0, x1, y0 + TEXEL, sandTop); // the floor's top: just lighter sand
                    continue;
                }
                // lit faces: tops brightest (shelf tops a touch more), sides softer, undersides in shadow
                if (wUp) {
                    int c = course.isShelfTop(wy + TILE) || course.isShelfTop(wy) ? lerp(rim, 0xFFFFFFFF, 0.25F) : rim;
                    rect(img, wLeft ? x0 + TEXEL : x0, y0, wRight ? x1 - TEXEL : x1, y0 + TEXEL, c);
                }
                if (wLeft) rect(img, x0, wUp ? y0 + TEXEL : y0, x0 + TEXEL, wDown ? y1 - TEXEL : y1, rimSide);
                if (wRight) rect(img, x1 - TEXEL, wUp ? y0 + TEXEL : y0, x1, wDown ? y1 - TEXEL : y1, rimSide);
                if (wDown) rect(img, x0 + (bl ? TEXEL : 0), y1 - TEXEL, x1 - (br ? TEXEL : 0), y1, under);
            }
        }
    }

    /** The far cave wall: its own blocky profile from the seed, deep colours, a faint lit edge; row = backdrop y. */
    private void paintFar(Baked img) {
        int w = DiveCourse.WIDTH;
        int far = lerp(theme.deep, theme.bottom, 0.55F) & 0x00FFFFFF | 0x99000000;
        int farEdge = lerp(theme.deep, theme.light, 0.15F) & 0x00FFFFFF | 0x66000000;
        for (int by = 0; by < farH; by += TILE) {
            float worldY = by / PARALLAX;
            if (worldY < 40) continue; // open water just under the surface
            float depthFrac = clamp(worldY / DiveCourse.DEPTH, 0, 1);
            for (int side = -1; side <= 1; side += 2) {
                float n = smooth(by / 64F, seed * 3 + side) * 0.6F + smooth(by / 23F, seed * 5 + side) * 0.4F;
                int reach = Math.round((24 + n * 26 + depthFrac * 10) / TILE) * TILE;
                int x0 = side < 0 ? 0 : w - reach, x1 = side < 0 ? reach : w;
                rect(img, x0, by, x1, by + TILE, far);
                if (side < 0) rect(img, x1 - TEXEL, by, x1, by + TILE, farEdge);
                else rect(img, x0, by, x0 + TEXEL, by + TILE, farEdge);
            }
        }
    }

    /** Three slanted beams from the surface, brightest at the top and gone by SHAFT_DEPTH; row = world depth. */
    private void paintShafts(Baked img) {
        int w = DiveCourse.WIDTH;
        java.util.Random r = new java.util.Random(seed * 11);
        int[] alpha = new int[w * SHAFT_DEPTH];
        for (int b = 0; b < 3; b++) {
            float bx = 20 + r.nextFloat() * (w - 40);
            float bw = 10 + r.nextFloat() * 10, slope = 0.18F + r.nextFloat() * 0.12F;
            for (int y = 0; y < SHAFT_DEPTH; y++) {
                int a = Math.round(34 * (1 - y / (float) SHAFT_DEPTH));
                float x = bx + y * slope;
                for (int px = Math.max(0, Math.round(x - bw / 2)); px < Math.min(w, Math.round(x + bw / 2)); px++)
                    alpha[y * w + px] = Math.min(255, alpha[y * w + px] + a);
            }
        }
        int rgb = theme.light & 0x00FFFFFF;
        for (int y = 0; y < SHAFT_DEPTH; y++)
            for (int x = 0; x < w; x++) img.set(x, y, alpha[y * w + x] << 24 | rgb);
    }

    /** Where seagrass grows: about one rock or sand top in four, one or two strands (not in lava). */
    private void findWeeds() {
        weeds.clear();
        if (theme.lava) return;
        int w = DiveCourse.WIDTH;
        for (int wy = 0; wy <= DiveCourse.DEPTH; wy += TILE) {
            for (int tx = 0; tx < w / TILE; tx++) {
                float wx = -w / 2F + tx * TILE, cx = wx + TILE / 2F, cy = wy + TILE / 2F;
                if (!solid(cx, cy) || solid(cx, cy - TILE)) continue; // a top face only
                int h = hash(tx, wy / TILE, seed * 13);
                if ((h & 7) > 1) continue;
                float ground = cy >= DiveCourse.DEPTH ? DiveCourse.DEPTH : wy;
                int strands = 1 + ((h >>> 3) & 1);
                for (int k = 0; k < strands; k++)
                    weeds.add(new float[]{wx + 2 + k * 4, ground, 3 + ((h >>> (5 + k * 2)) & 3), tx + k * 1.3F});
            }
        }
    }

    /** Smooth noise in -1..1 along one axis, fixed per seed. */
    private static float smooth(float t, long seed) {
        int i = (int) Math.floor(t);
        float f = t - i;
        f = f * f * (3 - 2 * f);
        float a = (hash(i, 0, seed) & 0xFFFF) / 32767.5F - 1, b = (hash(i + 1, 0, seed) & 0xFFFF) / 32767.5F - 1;
        return a + (b - a) * f;
    }

    /** Shows rows v0..v0+h of a baked texture at screen y. */
    private void blitRows(Gfx g, Baked tex, int texH, int x, int y, int v0, int h, int dx) {
        if (tex == null || h <= 0) return;
        g.baked(tex, x + dx, y, v0, pw, h);
    }

    /** The part of a texture whose row 0 is at world/backdrop y = 0 that a view starting at {@code top} shows. */
    private void showBaked(Gfx g, Baked tex, int texH, float top, int dx) {
        int t = Math.round(top);
        int v0 = Math.max(0, t), y = py0 + v0 - t;
        int h = Math.min(texH - v0, py0 + ph - y);
        blitRows(g, tex, texH, px0, y, v0, h, dx);
    }

    /** Rock and floor; anything past the baked texture (only possible in a very tall view) as plain sand. */
    private void drawWalls(Gfx g) {
        if (tiles != null) drawTiles(g);
        else showBaked(g, rockTex, rockH, camTop, 0);
        drawDrift(g);
        int past = sy(rockH);
        if (past < py0 + ph) g.fill(px0, Math.max(py0, past), px0 + pw, py0 + ph, theme.lava ? 0xFF2A1A16 : 0xFFB09E6C);
    }

    /** The rock and floor tiles in view. The floor's first row starts at the floor line, not on a block line. */
    private void drawTiles(Gfx g) {
        int cols = DiveCourse.WIDTH / TILE, t = Math.round(camTop);
        int first = Math.max(0, Math.floorDiv(t, TILE)), last = Math.min(tileRows - 1, (t + ph) / TILE);
        for (int row = first; row <= last; row++) {
            int wy = row * TILE;
            for (int tx = 0; tx < cols; tx++) {
                int code = tiles[row * cols + tx];
                if (code < 0) continue;
                int u = (code & 255) * TILE, v = (code >> 8) * TILE, y = wy, h = TILE;
                if ((code >> 8) == TerrainTiles.ROW_FLOOR && wy < DiveCourse.DEPTH) {
                    y = DiveCourse.DEPTH; // only the top of the tile shows
                    h = wy + TILE - DiveCourse.DEPTH;
                }
                g.terrain(theme.lava, px0 + tx * TILE, py0 + y - t, u, v, TILE, h);
            }
        }
    }

    /** The far wall (half-speed scroll) and the light shafts (swaying a little). */
    private void drawBackdrop(Gfx g) {
        showBaked(g, farTex, farH, camTop * PARALLAX, 0);
        if (shaftTex != null && camTop < SHAFT_DEPTH) showBaked(g, shaftTex, SHAFT_DEPTH, camTop, Math.round(Mth.sin(time * 0.4F) * 4F));
    }

    /** Seagrass, swaying: only the strands in view. */
    private void drawWeeds(Gfx g) {
        if (weeds.isEmpty()) return;
        int dark = lerp(0xFF2F7A3E, theme.mid, 0.35F), lite = lerp(0xFF58B85A, theme.mid, 0.3F);
        float lo = camTop - 16, hi = camTop + ph + 16;
        for (float[] wd : weeds) {
            if (wd[1] < lo || wd[1] > hi) continue;
            int len = (int) wd[2];
            for (int t = 0; t < len; t++) {
                float bend = Mth.sin(time * 1.6F + wd[3] + t * 0.6F) * t * 0.6F;
                int x = sx(wd[0] + bend), y = sy(wd[1] - (t + 1) * TEXEL);
                g.fill(x, y, x + TEXEL, y + TEXEL, t % 2 == 0 ? dark : lite);
            }
        }
    }

    /**
     * Lava: the current round each fish's loop, as a glowing band (wider and brighter in the wake behind the fish)
     * with bright flecks running along it the way it pushes.
     */
    private void drawFlows(Gfx g) {
        if (!course.lava()) return;
        float[] at = new float[4];
        int glow = theme.light & 0x00FFFFFF | 0x26000000;
        for (int i = 0; i < paths.length; i++) {
            DivePath path = paths[i];
            if (path == null || i == caught) continue;
            if (pathBox[i][3] < camTop - 24 || pathBox[i][1] > camTop + ph + 24) continue;
            float[] p = pos.get(i);
            float dir = p[3] < 0 ? -1 : 1, head = DivePath.where(p, path, time), len = path.length(), push = DivePath.push(p);
            // from the far end of the loop up to the fish, so the wake is drawn over the rest
            for (float b = len - 3F; b >= 0; b -= 3F) {
                if (!path.latest(path.mirror(head, dir, b), b)) continue;
                float wake = (path.strength(b) - DivePath.BASE) / (1F - DivePath.BASE);
                path.at(head - dir * b, at);
                int half = Math.round(3F + wake * 6F);
                int x = sx(at[0]), y = sy(at[1]);
                g.fill(x - half, y - half, x + half, y + half, glow);
            }
            for (float b = len - 2F; b >= 0; b -= 2F) {
                if (!path.latest(path.mirror(head, dir, b), b)) continue;
                float s = head - dir * b;
                // flecks are carried by the lava: they run round the loop the way it pushes
                float u = ((dir * s - time * (push + 20F)) % 16F + 16F) % 16F;
                if (u >= 5F) continue;
                float wake = (path.strength(b) - DivePath.BASE) / (1F - DivePath.BASE);
                path.at(s, at);
                int c = lerp(theme.light, theme.foam, wake) & 0x00FFFFFF | Math.round(70 + wake * 150) << 24;
                for (int lane = -1; lane <= 1; lane++) {
                    if (lane != 0 && wake < 0.25F) continue;
                    float off = lane * (2F + wake * 4F);
                    int x = sx(at[0] - at[3] * off), y = sy(at[1] + at[2] * off);
                    g.fill(x, y, x + 2, y + 2, c);
                }
            }
        }
    }

    private void drawItems(Gfx g) {
        for (int i = 0; i < stacks.size(); i++) {
            if (i == caught) continue;
            float[] m = motion(i, time);
            int y = sy(m[1]);
            if (y < py0 - 20 || y > py0 + ph + 20) continue;
            int x = sx(m[0]);
            g.push();
            g.move(x, y);
            if (m[2] == 4) {
                // Round a loop: turned to the way it is going. Going right, the sprite is mirrored first, so the
                // fish is never on its back.
                boolean rightward = Math.cos(m[3]) >= 0;
                g.turn(rightward ? m[3] : m[3] + (float) Math.PI);
                if (rightward) g.flip();
            } else if (m[2] >= 2) {
                // Swimming down or up: the left-facing sprite turned a quarter so its head leads.
                g.turn((float) Math.toRadians(m[2] == 2 ? -90 : 90));
            } else if (m[2] == 1) {
                // Turned round to face right.
                g.flip();
            }
            g.scale(1.5F, 1.5F);
            g.item(stacks.get(i), -8, -8);
            g.pop();
        }
    }

    /** Darkness by depth, lighter in two steps round the hook. */
    private void drawDark(Gfx g) {
        float f = clamp(depth / DiveCourse.DEPTH, 0, 1);
        int a = (int) (Math.pow(f, 1.1) * 190);
        if (a <= 2) return;
        g.push();
        g.above(200);
        int hx = sx(hookX), hy = hookScreenY;
        int x0 = px0, y0 = py0, x1 = px0 + pw, y1 = py0 + ph;
        fillExcept(g, x0, y0, x1, y1, hx - 44, hy - 44, hx + 44, hy + 44, a << 24);
        fillExcept(g, hx - 44, hy - 44, hx + 44, hy + 44, hx - 24, hy - 24, hx + 24, hy + 24, (a * 6 / 10) << 24);
        g.fill(hx - 24, hy - 24, hx + 24, hy + 24, (a / 4) << 24);
        g.pop();
    }

    private static void fillExcept(Gfx g, int x0, int y0, int x1, int y1, int bx0, int by0, int bx1, int by1, int c) {
        g.fill(x0, y0, x1, by0, c);
        g.fill(x0, by1, x1, y1, c);
        g.fill(x0, Math.max(y0, by0), bx0, Math.min(y1, by1), c);
        g.fill(bx1, Math.max(y0, by0), x1, Math.min(y1, by1), c);
    }

    private void drawHook(Gfx g) {
        if (state == State.CATCH) return;
        g.push();
        g.above(250);
        int hx = sx(hookX), hy = hookScreenY;
        // The line: a loose curve from the top of the view to the hook's eye, one unbroken run of pixels. It is
        // sampled more finely than a pixel, so every pixel it passes through is drawn and none are skipped.
        float x0 = sx(lineTop), y0 = py0, x2 = hx, y2 = hy - 7;
        float midX = (x0 + x2) / 2F + bend - vx * 0.25F, midY = (y0 + y2) / 2F;
        int steps = Math.max(24, (int) ((Math.abs(y2 - y0) + Math.abs(midX - x0) + Math.abs(x2 - midX)) * 1.5F));
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps, a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
            int lx = Math.round(a * x0 + b * midX + c * x2), ly = Math.round(a * y0 + b * midY + c * y2);
            if (lx == lastX && ly == lastY) continue;
            g.fill(lx, ly, lx + 1, ly + 1, gear.lineColor() != 0 ? gear.lineColor() : 0xCCDDDDDD);
            lastX = lx;
            lastY = ly;
        }
        // The hook hangs along the line's last stretch, swinging smoothly.
        float tx = x2 - midX, ty = y2 - midY;
        float want = clamp((float) -Math.atan2(tx, Math.max(4F, ty)), -1.0F, 1.0F);
        hookAngle += (want - hookAngle) * 0.25F;
        g.push();
        g.move(x2, y2);
        g.turn(hookAngle);
        g.move(-x2, -y2);
        // The hook sprite (16x16), its eye at the line's end.
        g.move(x2 - 7.5F, y2 - 1.5F);
        g.hook();
        g.pop();
        if (state == State.PLAY) {
            // Slow: two chevrons above the hook pointing up.
            if (sink < 1F) {
                for (int k = 0; k < 2; k++) chevron(g, hx, hy - 22 - k * 6, 0, -1, 0xCC7CC8FF);
            }
            // Sideways: three chevrons pointing the way the hook is pulled, spreading apart and warming in colour
            // the harder the pull (red when the mouse is far enough to jig). They flash darker while a jig carries
            // the hook faster than drift speed, then settle back.
            int dirX = 0;
            float k = 0;
            boolean far = false;
            if (dragging) {
                float dx = (float) (mouseXNow - hx);
                if (Math.abs(dx) > 2) {
                    dirX = dx > 0 ? 1 : -1;
                    k = Math.min(1F, Math.abs(dx) / DRAG_RANGE);
                    far = Math.abs(dx) > JIG_RANGE;
                }
            } else if (left != right) {
                dirX = right ? 1 : -1;
                k = 1F;
            }
            boolean fast = Math.abs(vx) > DRIFT_V + 1;
            if (dirX == 0 && fast) { // a tap-jig with nothing held: show its direction while it lasts
                dirX = vx > 0 ? 1 : -1;
                k = 1F;
            }
            if (dirX != 0) {
                int c = far ? 0xFFFF5A4A : k < 0.5F ? lerp(0xFF7CFC6A, 0xFFFFE25A, k * 2) : lerp(0xFFFFE25A, 0xFFFF8A4A, (k - 0.5F) * 2);
                if (fast) {
                    float dark = clamp((Math.abs(vx) - DRIFT_V) / (JIG - DRIFT_V), 0F, 1F) * 0.65F;
                    c = lerp(c, 0xFF1A1A1E, dark);
                }
                float gap = 5F + k * 7F + (far ? 3F : 0F);
                for (int n = 0; n < 3; n++) chevron(g, hx + dirX * Math.round(9 + n * gap), hy + 2, dirX, 0, c);
            }
        }
        g.pop();
    }

    /** A small 2-pixel-thick chevron centred on (x, y), pointing along (dx, dy) (one of them 0). */
    private static void chevron(Gfx g, int x, int y, int dx, int dy, int c) {
        for (int i = 0; i < 3; i++) {
            if (dx != 0) { // > or <
                int px = x + dx * (i - 1);
                g.fill(px - 1, y - 3 + i, px + 1, y - 2 + i, c);
                g.fill(px - 1, y + 2 - i, px + 1, y + 3 - i, c);
            } else {       // v or ^
                int py = y + dy * (i - 1);
                g.fill(x - 3 + i, py - 1, x - 2 + i, py + 1, c);
                g.fill(x + 2 - i, py - 1, x + 3 - i, py + 1, c);
            }
        }
    }

    /** The catch (or nothing) riding a wave up, then everything sliding away down. */
    private void drawEnd(Gfx g) {
        boolean caughtSomething = state == State.CATCH;
        float t = animTime;
        float rise = caughtSomething ? 0.35F : 0.3F, hold = caughtSomething ? 0.85F : 0.5F, out = caughtSomething ? 0.55F : 0.45F;
        float p = easeOut(clamp(t / rise, 0, 1));
        float drop = t > hold ? easeIn(clamp((t - hold) / out, 0, 1)) * (ph + 90) : 0;
        int waveTop = Math.round(py0 + ph - p * ph * 0.62F + drop);
        g.push();
        g.above(300);
        drawWave(g, waveTop, t);
        if (caughtSomething && caught >= 0) {
            float ip = easeOutBack(clamp((t - 0.1F) / 0.45F, 0, 1));
            int targetY = py0 + Math.round(ph * 0.4F);
            int startY = py0 + ph + 40;
            int iy = Math.round(startY + (targetY - startY) * ip + drop + Mth.sin(t * 6) * 2);
            int ix = px0 + pw / 2;
            // splashes as it breaks the surface
            if (t > 0.4F) {
                Random r = new Random(seed);
                float st = t - 0.4F;
                for (int k = 0; k < 16; k++) {
                    float vxs = (r.nextFloat() - 0.5F) * 140, vys = 90 + r.nextFloat() * 90;
                    int x = Math.round(ix + vxs * st), y = Math.round(targetY + 10 - vys * st + 260 * st * st + drop);
                    if (y > py0 + ph) continue;
                    g.fill(x, y, x + 3, y + 3, k % 3 == 0 ? theme.light : theme.foam);
                }
            }
            g.push();
            g.move(ix - 24, iy - 24);
            g.scale(3F, 3F);
            g.item(stacks.get(caught), 0, 0);
            g.pop();
        }
        g.pop();
    }

    private void drawWave(Gfx g, int top, float t) {
        int bottom = py0 + ph;
        if (top >= bottom) return;
        for (int x = 0; x < pw; x += 4) {
            int back = Math.round((Mth.sin(x * 0.07F + t * 4F) * 4F + Mth.sin(x * 0.13F - t * 3F) * 2F) / 2F) * 2;
            int front = Math.round((Mth.sin(x * 0.05F - t * 5F) * 4F + Mth.sin(x * 0.11F + t * 2F) * 2F) / 2F) * 2;
            int xs = px0 + x;
            g.fill(xs, top - 10 + back, xs + 4, top + 4, theme.deep);
            g.fill(xs, top + front, xs + 4, bottom, theme.mid);
            g.fill(xs, top + front, xs + 4, top + front + 4, theme.light);
            if (((x / 4) + (int) (t * 8)) % 7 == 0) g.fill(xs, top + front + 10, xs + 4, top + front + 12, theme.light);
            g.fill(xs, top + front - 2, xs + 4, top + front, theme.foam);
        }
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
        // Depth gauge on the right.
        int gx = x1 + 8;
        g.fill(gx, y0, gx + 4, y1, 0xFF1E1E24);
        float f = clamp(depth / DiveCourse.DEPTH, 0, 1);
        g.fill(gx, y0, gx + 4, y0 + Math.round(f * ph), theme.light);
        int my = y0 + Math.round(f * ph);
        g.fill(gx - 2, my - 1, gx + 6, my + 1, 0xFFFFFFFF);
        int metres = Math.max(0, Math.round(depth / 16F));
        g.text(Component.translatable("salvagefishing.depth", metres), px0 + pw / 2, y0 - 14, 0xFFFFFFFF);
    }

    // ---- helpers -------------------------------------------------------------------------------------------

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    private static float easeOut(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static float easeIn(float t) {
        return t * t * t;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    static int lerp(int a, int b, float t) {
        t = clamp(t, 0, 1);
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return Math.round(aa + (ba - aa) * t) << 24 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }

    /** Colours for each kind of liquid; a pool can set any of them (see DivePools). */
    private record Theme(boolean lava, int sky, int top, int mid, int bottom, int foam, int light, int deep, int bubble) {
        static Theme of(String name, int[] custom) {
            boolean lava = "lava".equals(name);
            int[] c = lava
                    ? new int[]{0xFF2A0E08, 0xFFF07A1E, 0xFFA8360C, 0xFF2A0A04, 0xFFFFF0A0, 0xFFFFB238, 0xFFB8400C, 0xCCFFC850}
                    : new int[]{0xFF9CC8F5, 0xFF3F76E4, 0xFF173A8A, 0xFF040A1A, 0xFFEAF6FF, 0xFF6FA8F0, 0xFF2A55B8, 0x99D8ECFF};
            for (int i = 0; i < c.length && custom != null && i < custom.length; i++) if (custom[i] != 0) c[i] = custom[i];
            return new Theme(lava, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]);
        }
    }
}
