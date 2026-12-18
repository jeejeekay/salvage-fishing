package IGoByJake.salvagefishing;

/**
 * How the player's tackle changes the dive itself, sent to the client with the start of a dive. Worked out on the
 * server from the bobber ({@link HookExtras#gear}); {@link #NONE} for a plain rod.
 *
 * @param sink      how fast the hook sinks (1 = normal)
 * @param steer     how fast steering and jigs move the hook sideways (1 = normal)
 * @param flow      how hard lava currents push the hook (1 = normal)
 * @param reach     how close the hook has to pass a catch to snag it (1 = normal; bigger = easier)
 * @param lineColor the fishing line's colour as 0xAARRGGBB, or 0 for the normal line
 */
public record Gear(float sink, float steer, float flow, float reach, int lineColor) {
    public static final Gear NONE = new Gear(1F, 1F, 1F, 1F, 0);
}
