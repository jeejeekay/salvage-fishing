package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Ids;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A picture painted in code once and then drawn every frame (the rock, the far wall, the light shafts).
 * Paint it with {@link #set}, then {@link #upload()}; {@link #release()} when the dive ends.
 */
public final class Baked {
    private final ResourceLocation id;
    private final DynamicTexture texture;
    private final NativeImage image;
    private final int width, height;

    /** A fully transparent picture. {@code name} only has to be unique among live pictures. */
    Baked(String name, int width, int height) {
        this.id = Ids.of("salvagefishing:" + name);
        this.width = width;
        this.height = height;
        this.texture = new DynamicTexture(width, height, true);
        this.image = texture.getPixels();
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** One pixel, 0xAARRGGBB. */
    public void set(int x, int y, int argb) {
        // this version's images store ABGR
        image.setPixelRGBA(x, y, argb & 0xFF00FF00 | (argb >> 16 & 0xFF) | (argb & 0xFF) << 16);
    }

    /** Sends the painted picture to the graphics card; call after painting. */
    public void upload() {
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(id, texture);
    }

    public void release() {
        Minecraft.getInstance().getTextureManager().release(id);
        texture.close();
    }

    ResourceLocation id() {
        return id;
    }
}
