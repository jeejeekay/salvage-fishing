package IGoByJake.salvagefishing.client;

/**
 * The void dive's tile sheet, {@code assets/salvagefishing/textures/gui/void_meteors.png}: the pictures the void
 * game draws from a file, so they can be edited (or replaced by a resource pack) without touching code.
 *
 * <p>The sheet is {@value #SHEET_W} x {@value #SHEET_H}: cells of {@value #CELL} x {@value #CELL}, 4 columns by 6
 * rows. Rows 0-2 = end stone (the End): large, medium, small; rows 3-5 = the same in obsidian (every other dimension); each column is a different rock. A cell is drawn
 * centred on its meteor and turned as the meteor spins, so a rock belongs in the middle of its cell. What the game
 * collides with is a circle round the cell's centre (radius 18, 12 and 7 px: {@code DiveSpace.ROCK_RADIUS}). The numbers here are the size it is drawn at: the picture has
 * half as many pixels each way (each is drawn as 2 x 2), and any size with the same layout works.
 * {@code tools/void_platforms/paint.py use} paints it, together with the platforms' sheet.
 */
public final class VoidTiles {
    public static final int CELL = 48, SHEET_W = 192, SHEET_H = 288;

    private VoidTiles() {
    }
}
