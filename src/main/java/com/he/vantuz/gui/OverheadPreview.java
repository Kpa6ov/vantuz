package com.he.vantuz.gui;

import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.module.render.PlayerESP;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Ephemeral controls and local sample data only. No player, module activation or config keys. */
final class OverheadPreview {
    private static final String SAMPLE_NAME = "Tulipeni";
    private static final Text SAMPLE_DISPLAY = Text.empty()
            .append(Text.literal("VIP ").formatted(Formatting.GOLD))
            .append(Text.literal(SAMPLE_NAME).formatted(Formatting.WHITE))
            .append(Text.literal(" I").formatted(Formatting.AQUA));

    private ItemPanel.Kind weapon = ItemPanel.Kind.SWORD;
    private List<ItemStack> six;
    boolean high = true;
    boolean names = true;

    ItemPanel.Kind weapon() { return weapon; }

    void select(ItemPanel.Kind kind) {
        if (kind != ItemPanel.Kind.ARMOR && kind != weapon) {
            weapon = kind;
            six = null;
        }
    }

    private Nameplate.Data sampleName(Nametags tags) {
        return names ? nameSample(tags) : null;
    }

    static Nameplate.Data nameSample(Nametags tags) {
        return Nameplate.Data.styled(SAMPLE_NAME, SAMPLE_DISPLAY, SAMPLE_DISPLAY, null, tags.plateOptions(),
                tags.ping.get() ? 26 : null, tags.health.get() ? 16.6f : null,
                tags.distance.get() ? 12d : null, false);
    }

    void draw(DrawContext ctx, TextRenderer tr, OverheadEditorLayout.Box box, GuiMetrics g,
              PlayerESP esp, Nametags tags) {
        if (six == null) six = ItemPanel.sample(weapon);
        float scale = esp.itemHudScale.get().floatValue() / 100f;
        int inset = g.dp(6), top = box.y() + g.dp(22);
        int height = box.bottom() - top - inset;
        float old = UiFont.scale();
        ctx.enableScissor(box.x(), box.y(), box.right(), box.bottom());
        try {
            UiFont.setScale(1f);
            OverheadHud.drawSampleCentered(ctx, tr, box.cx(), top + height / 2, scale, six, esp.itemOptions(),
                    sampleName(tags), tags.plateOpacity.get().intValue(), box.x() + inset, box.right() - inset, height, high);
        } finally {
            UiFont.setScale(old);
            ctx.disableScissor();
        }
    }
}
