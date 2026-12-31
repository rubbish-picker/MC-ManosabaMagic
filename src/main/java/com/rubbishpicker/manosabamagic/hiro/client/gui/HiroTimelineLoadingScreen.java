package com.rubbishpicker.manosabamagic.hiro.client.gui;

import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib2.gui.texture.RectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.math.Size;
import com.rubbishpicker.manosabamagic.hiro.client.HiroClientState;

import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.joml.Vector4f;

public final class HiroTimelineLoadingScreen extends com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen {
    private final TextElement attemptsText;

    public HiroTimelineLoadingScreen() {
        this(new TextElement());
    }

    private HiroTimelineLoadingScreen(TextElement attemptsText) {
        super(createUi(attemptsText), Component.translatable("manosabamagic.hiro.timeline.loading.title"));
        this.attemptsText = attemptsText;
    }

    private static ModularUI createUi(TextElement attemptsText) {
        UIElement root = new UIElement()
                .layout(layout -> layout
                        .widthPercent(100)
                        .heightPercent(100)
                        .alignItems(AlignItems.CENTER)
                        .justifyContent(AlignContent.CENTER))
                .style(style -> style.backgroundTexture(new ColorRectTexture(0x00000000)));

        UIElement card = new UIElement()
                .layout(layout -> layout
                        .width(420)
                        .paddingAll(22)
                        .gapAll(10)
                        .flexDirection(FlexDirection.COLUMN))
                .style(style -> style.backgroundTexture(GuiTextureGroup.of(
                        RectTexture.of(0xC0101724).setRadius(new Vector4f(8, 8, 8, 8)),
                        new ColorBorderTexture(-1, 0x2CFFFFFF))));

        TextElement title = text(Component.translatable("manosabamagic.hiro.timeline.loading.title"), 18, 0xFFF8ECEC);
        TextElement subtitle = text(Component.translatable("manosabamagic.hiro.timeline.loading.subtitle"), 11, 0xFFC5C9D6);
        attemptsText.setText(Component.empty());
        attemptsText.layout(layout -> layout.widthPercent(100).height(18));
        attemptsText.textStyle(style -> style
                .fontSize(11)
                .textColor(0xFFA7B3C8)
                .textShadow(false)
                .textWrap(TextWrap.WRAP)
                .textAlignHorizontal(Horizontal.LEFT)
                .textAlignVertical(Vertical.CENTER));

        card.addChildren(title, subtitle, attemptsText);
        root.addChild(card);
        return ModularUI.of(UI.of(root, screenSize -> Size.of(screenSize.getWidth(), screenSize.getHeight())))
                .shouldCloseOnEsc(false);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xE4060B12);
        guiGraphics.fillGradient(0, 0, this.width, this.height, 0x7A11233D, 0x12060B12);
        guiGraphics.fillGradient(0, 0, this.width, this.height / 2, 0x303E6B9E, 0x00000000);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.attemptsText.setText(Component.translatable(
                "manosabamagic.hiro.timeline.loading.attempts",
                HiroClientState.getReconnectAttempts(),
                HiroClientState.getMaxRetriesLabel()));
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private static TextElement text(Component component, int fontSize, int color) {
        TextElement element = new TextElement();
        element.setText(component);
        element.layout(layout -> layout.widthPercent(100).height(fontSize + 8));
        element.textStyle(style -> style
                .fontSize(fontSize)
                .textColor(color)
                .textShadow(false)
                .textWrap(TextWrap.WRAP)
                .textAlignHorizontal(Horizontal.LEFT)
                .textAlignVertical(Vertical.CENTER));
        return element;
    }
}
