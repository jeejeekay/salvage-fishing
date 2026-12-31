package IGoByJake.salvagefishing.client;

/**
 * The void dive's platform sheet, {@code assets/salvagefishing/textures/gui/void_platforms.png}: the big rocks that
 * bottom feeders ride on, so they can be edited (or replaced by a resource pack) without touching code.
 *
 * <p>The sheet is {@value #SHEET_W} x {@value #SHEET_H}: cells of {@value #CELL} x {@value #CELL}, 4 columns (different
 * rocks) by 2 rows. Row 0 = end stone (the End), row 1 = obsidian (every other dimension). A cell is drawn centred on its rock and turned as it
 * turns, so a rock belongs in the middle of its cell. Things sit on the middle of its top, right, bottom and left
 * side, 28 px from the centre ({@code DiveSpace.PLATFORM_R}): the rock should reach that far there. The numbers here are the size it is drawn at: the picture has
 * half as many pixels each way (each is drawn as 2 x 2), and any size with the same layout works.
 */
public final class PlatformTiles {
    public static final int CELL = 72, SHEET_W = 288, SHEET_H = 144;

    private PlatformTiles() {
    }
}
