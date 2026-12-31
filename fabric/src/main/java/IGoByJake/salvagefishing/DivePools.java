package IGoByJake.salvagefishing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Which liquids start a dive, and what's down there: {@code data/<ns>/salvagefishing_pools/<name>.json}
 * <pre>{ "fluid": "#minecraft:water", "loot_table": "minecraft:gameplay/fishing", "theme": "water" }</pre>
 * {@code "loot_table"} may be left out: the pool then uses its theme's base table ({@link #baseTable}), which for
 * lava is {@code salvagefishing:fishing/lava} (cooked cod and cooked salmon). Salvage Fishing ships that table but no
 * lava pool: lava only starts a dive when another mod or a pack adds a pool for it.
 * Floor treasure: one item rests in the middle of the floor, rolled from {@code "floor_loot_table"} if the pool names
 * one, else from {@code <pool namespace>:floor/<pool name>} (e.g. {@code salvagefishing:floor/water}) if a pack adds
 * it, else from {@code <pool namespace>:floor/<pool name>_default}; no table (or an empty roll) means no floor
 * treasure. Salvage Fishing ships only {@code salvagefishing:floor/water_default} (one roll of vanilla fishing treasure), so a
 * pack's {@code floor/water} wins without overriding anything: two mods shipping the same file would be decided by
 * load order, which a mod can't control for data.
 * Optional: {@code "hook"} (only bobbers of this entity type, e.g. a mod's lava bobber), {@code "direct": true}
 * (catches go straight to the inventory instead of flying out, for liquids that would burn them).
 * If {@code <loot_table>/<dimension namespace>/<dimension path>} exists it is used in that dimension instead.
 * <b>Nether or not</b>: {@code "nether_loot_table"} names a second table, used in the Nether in place of
 * {@code "loot_table"}. What counts as the Nether is {@code "nether": "dimension"} (the default: the dimension
 * {@code minecraft:the_nether}) or {@code "nether": "ceiling"} (any dimension with a ceiling). Other mods' lava
 * fishing picks its table one of these two ways, so a pool can follow either; the per-dimension rule above then
 * applies to whichever table was picked. Salvage Fishing ships such pools for the lava bobbers of Nether Depths
 * Upgrade and Aquaculture 2: a pool for a bobber type that isn't installed never matches anything.
 * Themes: {@code water}, {@code lava}. The theme is also how the dive plays: a lava dive has a wide channel with
 * rocks standing in it, and fish that drag a current round a loop (see {@link DiveLava}). Any theme's colours can be set with {@code "colors"}: an object with any of
 * {@code sky, top, mid, bottom, foam, light, deep, bubble} as {@code "#RRGGBB"} or {@code "#AARRGGBB"} (top/mid/bottom
 * are the water from surface to floor; foam/light/deep are the waves; the rock is always a dark silhouette).
 *
 * <p>Ids are kept as plain {@code "namespace:path"} text here; {@link Platform} turns them into the game's own
 * id type where the game needs one (that type was renamed between Minecraft versions).
 */
public final class DivePools {
    private static final Logger LOG = LogUtils.getLogger();
    static final String FOLDER = "salvagefishing_pools";

    /**
     * {@code tag} or {@code fluid} is set, never both; neither for a pool with no liquid ({@link #air()}: one bobber
     * type hanging in the air, such as Ore Fish Farm's over the void). {@code hook} and {@code floorDefault} may be null.
     */
    public record Pool(TagKey<Fluid> tag, Fluid fluid, String table, String theme,
                       String hook, boolean direct, int[] colors, String floorTable,
                       String floorDefault, String netherTable, boolean netherByCeiling) {
        /** No liquid: for a bobber of its {@code hook} type that is in no liquid at all. */
        public boolean air() {
            return tag == null && fluid == null;
        }

        boolean matches(FluidState state, FishingHook entity) {
            if (hook != null && !hook.equals(Platform.entityTypeId(entity))) return false;
            if (air()) return state.isEmpty();
            if (state.isEmpty()) return false;
            return tag != null ? state.is(tag) : same(state.getType(), fluid);
        }

        /** The same liquid, still or flowing. */
        private static boolean same(Fluid a, Fluid b) {
            return a == b || a instanceof net.minecraft.world.level.material.FlowingFluid f && (f.getSource() == b || f.getFlowing() == b);
        }
    }

    /** The colour keys, in the order they're sent to the client. */
    public static final String[] COLOR_KEYS = {"sky", "top", "mid", "bottom", "foam", "light", "deep", "bubble"};

    private static List<Pool> pools = List.of();

    private DivePools() {
    }

    static List<Pool> all() {
        return pools;
    }

    /** The pool for a bobber sitting in this fluid, or null. Pools with a hook type win over general ones. */
    public static Pool find(FluidState state, FishingHook hook) {
        Pool any = null;
        for (Pool p : pools) {
            if (!p.matches(state, hook)) continue;
            if (p.hook() != null) return p;
            if (any == null) any = p;
        }
        return any;
    }

    /** Reads every pool file whenever data packs (re)load. Registered by the version's mod class. */
    public static final class Listener implements ResourceManagerReloadListener {
        @Override
        public void onResourceManagerReload(ResourceManager manager) {
            List<Pool> out = new ArrayList<>();
            manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).forEach((file, resource) -> {
                // data/<ns>/salvagefishing_pools/<name>.json -> <ns>:<name>
                String ns = file.getNamespace();
                String name = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
                try (Reader reader = resource.openAsReader()) {
                    Pool pool = parse(ns, name, JsonParser.parseReader(reader));
                    if (pool != null) out.add(pool);
                } catch (Exception ex) {
                    LOG.error("Bad dive pool {}:{}: {}", ns, name, ex.getMessage());
                }
            });
            pools = List.copyOf(out);
        }
    }

    /** One pool file. Null when its fluid doesn't exist (a pool for a mod that isn't installed). */
    static Pool parse(String ns, String name, JsonElement json) {
        JsonObject o = json.getAsJsonObject();
        String hook = o.has("hook") ? full(GsonHelper.getAsString(o, "hook")) : null;
        TagKey<Fluid> tag = null;
        Fluid fluid = null;
        if (o.has("fluid")) {
            String f = GsonHelper.getAsString(o, "fluid");
            if (f.startsWith("#")) tag = Platform.fluidTag(full(f.substring(1)));
            else fluid = Platform.fluid(full(f));
            if (tag == null && fluid == null) return null;
        } else if (hook == null) {
            throw new IllegalArgumentException("needs a \"fluid\", or a \"hook\" (a bobber type that fishes outside any liquid)");
        }
        int[] colors = new int[COLOR_KEYS.length]; // 0 = theme's own
        if (o.has("colors")) {
            JsonObject c = GsonHelper.getAsJsonObject(o, "colors");
            for (int i = 0; i < COLOR_KEYS.length; i++) {
                if (!c.has(COLOR_KEYS[i])) continue;
                String hex = GsonHelper.getAsString(c, COLOR_KEYS[i]).replace("#", "");
                long v = Long.parseLong(hex, 16);
                colors[i] = (int) (hex.length() <= 6 ? v | 0xFF000000L : v);
            }
        }
        boolean named = o.has("floor_loot_table");
        String floor = named ? full(GsonHelper.getAsString(o, "floor_loot_table")) : ns + ":floor/" + name;
        String floorDefault = named ? null : ns + ":floor/" + name + "_default";
        String theme = GsonHelper.getAsString(o, "theme", "water");
        String nether = o.has("nether_loot_table") ? full(GsonHelper.getAsString(o, "nether_loot_table")) : null;
        String netherIs = GsonHelper.getAsString(o, "nether", "dimension");
        if (!netherIs.equals("dimension") && !netherIs.equals("ceiling")) throw new IllegalArgumentException("\"nether\" must be \"dimension\" or \"ceiling\", not \"" + netherIs + "\"");
        return new Pool(tag, fluid, o.has("loot_table") ? full(GsonHelper.getAsString(o, "loot_table")) : baseTable(theme),
                theme, hook, GsonHelper.getAsBoolean(o, "direct", false), colors, floor, floorDefault,
                nether, netherIs.equals("ceiling"));
    }

    /**
     * The table a pool uses when it names none: vanilla fishing for water, {@code salvagefishing:fishing/<theme>} for
     * any other theme. A pack changes what every such pool gives by overriding that one table.
     */
    public static String baseTable(String theme) {
        return "water".equals(theme) ? "minecraft:gameplay/fishing" : Platform.MODID + ":fishing/" + theme;
    }

    /** {@code "water"} -> {@code "minecraft:water"}, as the game reads ids. */
    static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
