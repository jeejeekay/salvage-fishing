package IGoByJake.salvagefishing.client;

/**
 * The void dive's tile sheet, {@code assets/salvagefishing/textures/gui/void_tiles.png}: the pictures the void
 * game draws from a file, so they can be edited (or replaced by a resource pack) without touching code.
 *
 * <p>The sheet is {@value #SHEET_W} x {@value #SHEET_H}: cells of {@value #CELL} x {@value #CELL}, 4 columns by 3
 * rows. Row 0 = large meteors, row 1 = medium, row 2 = small; each column is a different rock. A cell is drawn
 * centred on its meteor and turned as the meteor spins, so a rock belongs in the middle of its cell. What the game
 * collides with is a circle round the cell's centre (radius 18, 12 and 7 px: {@code DiveSpace.ROCK_RADIUS}).
 * {@code tools/gen_void_tiles.py} painted the first version; the sheet in use was redrawn from it by Codex
 * (2026-12-17), so don't re-run that script over it.
 */
public final class VoidTiles {
    public static final int CELL = 48, SHEET_W = 192, SHEET_H = 144;

    private VoidTiles() {
    }
}
