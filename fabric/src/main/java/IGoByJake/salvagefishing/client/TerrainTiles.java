package IGoByJake.salvagefishing.client;

/**
 * The dive's terrain tile sheets, {@code assets/salvagefishing/textures/gui/terrain_water.png} and
 * {@code terrain_lava.png}: the rock walls, the rocks standing in the shaft and the floor are put together from
 * their tiles, so the terrain's look can be edited (or replaced by a resource pack) without touching code.
 *
 * <p>A sheet is 64 x 20: 16 columns x 5 rows of 4 px tiles, each pixel drawn as 2 x 2. The numbers below are the size
 * it is <b>drawn</b> at ({@value #SHEET_W} x {@value #SHEET_H}, {@value #TILE} px tiles): a sheet of any size with the
 * same layout works, because the game goes by the share of the picture and not by its pixels.
 * <ul>
 *   <li><b>Rows 0 and 1</b>: rock that touches open water / lava, two versions of each tile (one is picked per
 *   block). The <b>column says which sides are open</b>: add {@link #UP} 1 if open above, {@link #RIGHT} 2 on the
 *   right, {@link #DOWN} 4 below, {@link #LEFT} 8 on the left. Column 0 = no open side (it touches open space only
 *   at a corner); column 3 = open above and right (an outer corner); column 15 = a lone block.</li>
 *   <li><b>Row 2</b>: the same for a block whose top is a shelf that catches rest on (a brighter top). Only the
 *   columns with "open above" (the odd ones) are used.</li>
 *   <li><b>Row 3</b>: inside the rock: columns 0-7 one block in (8 versions), 8-15 deep inside (8 versions).</li>
 *   <li><b>Row 4</b>: the floor: columns 0-7 its top row (8 versions), 8-15 under the top (8 versions).</li>
 * </ul>
 * Transparent pixels show the water behind (worn outer corners). {@code tools/gen_terrain_tiles.py} painted the
 * first sheets (the look the game used to paint in code). The sheets in use (1.16.1) are that original look
 * redrawn a little cleaner by Codex, then halved in size with their dark specks softened
 * ({@code tools/soften_specks.py}), so don't re-run that script over them. {@code tools/preview_terrain.py}
 * shows a sheet as a dive without the game.
 *
 * <p>A pool that sets its own {@code mid}, {@code bottom} or {@code light} colour still gets rock painted in those
 * colours by code, as before: a sheet's colours are fixed.
 */
public final class TerrainTiles {
    public static final int TILE = 8, SHEET_W = 128, SHEET_H = 40;
    public static final int UP = 1, RIGHT = 2, DOWN = 4, LEFT = 8;
    public static final int ROW_SHELF = 2, ROW_INSIDE = 3, ROW_FLOOR = 4;

    private TerrainTiles() {
    }
}
