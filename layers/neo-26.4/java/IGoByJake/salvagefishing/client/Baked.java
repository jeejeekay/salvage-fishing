package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Ids;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.ResourceLocation;

/**
 * A picture painted in code once and then drawn every frame (the rock, the far wall, the light shafts).
 * Paint it with {@link #set}, then {@link #upload()}; {@link #release()} when the dive ends.
 */
public final class Baked {
    private final ResourceLocation id;
    /** On the graphics card, from {@link #upload()} on. */
    private TextureResources texture;
    private final NativeImage image;
    private final int width, height;

    /** A fully transparent picture. {@code name} only has to be unique among live pictures. */
    Baked(String name, int width, int height) {
        this.id = Ids.of("salvagefishing:" + name);
        this.width = width;
        this.height = height;
        this.image = new NativeImage(width, height, true);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** One pixel, 0xAARRGGBB. */
    public void set(int x, int y, int argb) {
        image.setPixel(x, y, argb);
    }

    /** Sends the painted picture to the graphics card; call after painting. */
    public void upload() {
        texture = TextureResources.from2dImage(id::toString, image);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
    }

    public void release() {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            texture.close();
            texture = null;
        }
        image.close();
    }

    ResourceLocation id() {
        return id;
    }
}
