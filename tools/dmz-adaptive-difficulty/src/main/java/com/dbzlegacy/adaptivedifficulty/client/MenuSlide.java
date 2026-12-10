package com.dbzlegacy.adaptivedifficulty.client;

/**
 * 4.8.12 (D): the page-open slide of the native menu as plain math, shared by drawing, hover and click.
 *
 * <p>For {@link #TRANSITION_NS} after a page opens it is drawn shifted down by {@link #offset} screen pixels (up to
 * {@link #SLIDE_PX}). Hover always took that shift off the pointer; clicks did not, so for the first 160 ms a tap hit
 * up to 6 px above the drawn button. {@link #pointerDesignY} is the one formula both use now.
 *
 * <p>No Minecraft client classes here, so the server-side rig probe can check it.
 */
public final class MenuSlide {
    public static final long TRANSITION_NS = 160_000_000L;
    public static final float SLIDE_PX = 6f;

    private MenuSlide() {}

    /** 0 when the page just opened, 1 once its fade-in is over (ease-out); always 1 in Lite. */
    public static float progress(long elapsedNs, boolean lite) {
        if (lite) {
            return 1f;
        }
        float t = Math.min(1f, Math.max(0L, elapsedNs) / (float) TRANSITION_NS);
        return 1f - (1f - t) * (1f - t);
    }

    /** Screen pixels the current page is drawn below its rest position. */
    public static float offset(long elapsedNs, boolean lite) {
        return SLIDE_PX * (1f - progress(elapsedNs, lite));
    }

    /** Design-space y under a pointer at screen {@code mouseY}, for a page drawn shifted {@code dy}. */
    public static double pointerDesignY(double mouseY, float dy, double originY, double scale) {
        return (mouseY - dy - originY) / scale;
    }

    /** True when the pointer at screen {@code mouseY} lands on the design rows {@code [top, top + height)}. */
    public static boolean hits(double mouseY, float dy, double originY, double scale, double top, double height) {
        double y = pointerDesignY(mouseY, dy, originY, scale);
        return y >= top && y < top + height;
    }
}
