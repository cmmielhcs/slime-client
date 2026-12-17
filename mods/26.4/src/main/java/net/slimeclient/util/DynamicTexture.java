package net.slimeclient.util;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

/**
 * 26.4 dropped DynamicTexture / AbstractTexture (textures are now TextureProviders handing out TextureHandles).
 * This is the old DynamicTexture rebuilt on the new API: a CPU image (getPixels) uploaded to a GPU texture (upload),
 * registered under an id with {@link #register} so RenderTypes / blits can use it like before.
 */
public class DynamicTexture implements TextureHandle, AutoCloseable {
    private NativeImage pixels;
    protected GpuTexture texture;
    protected GpuTextureView textureView;
    protected GpuSampler sampler;

    public DynamicTexture(Supplier<String> label, NativeImage image) {
        this.pixels = image;
        create(label);
        upload();
    }

    public DynamicTexture(String label, int w, int h, boolean clear) {
        this(() -> label, w, h, clear);
    }

    public DynamicTexture(Supplier<String> label, int w, int h, boolean clear) {
        this.pixels = new NativeImage(w, h, clear);
        create(label);
    }

    private void create(Supplier<String> label) {
        var device = RenderSystem.getDevice();
        texture = device.createTexture(label, 5, GpuFormat.RGBA8_UNORM, pixels.getWidth(), pixels.getHeight(), 1, 1);
        sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
        textureView = device.createTextureView(texture);
    }

    public void upload() {
        if (pixels != null && texture != null && !texture.isClosed()) {
            pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture);
        }
    }

    public NativeImage getPixels() {
        return pixels;
    }

    public void setPixels(NativeImage image) {
        if (pixels != null) pixels.close();
        pixels = image;
    }

    public GpuTexture getTexture() {
        return texture;
    }

    public GpuTextureView getTextureView() {
        return textureView;
    }

    public GpuSampler getSampler() {
        return sampler;
    }

    /** Linear filtering instead of pixel-sharp (what setFilter / a linear sampler did before). */
    public void setSampler(GpuSampler s) {
        sampler = s;
    }

    @Override
    public GpuTextureView textureView() {
        return textureView;
    }

    @Override
    public GpuSampler sampler() {
        return sampler;
    }

    @Override
    public void close() {
        if (pixels != null) { pixels.close(); pixels = null; }
        if (textureView != null) { textureView.close(); textureView = null; }
        if (texture != null) { texture.close(); texture = null; }
    }

    /** TextureManager.register(id, texture) of before: the id now draws this texture (replacing what it had). */
    public static void register(Identifier id, DynamicTexture tex) {
        var tm = Minecraft.getInstance().getTextureManager();
        tm.registerProvider(id, new ExternalTextureProvider(tex, (i, path) -> {}));
    }
}
