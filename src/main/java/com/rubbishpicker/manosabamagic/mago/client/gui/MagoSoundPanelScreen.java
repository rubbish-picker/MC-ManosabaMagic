package com.rubbishpicker.manosabamagic.mago.client.gui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.math.Size;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleDisplayService;
import com.rubbishpicker.manosabamagic.mago.client.MagoClientState;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoMarkPayload;
import com.rubbishpicker.manosabamagic.mago.type.MagoMarkAction;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

public class MagoSoundPanelScreen extends ModularUIScreen {
    private static final int ROW_H = 42;
    private static final int BUTTON_HEIGHT = 26;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int OVERLAY_BUTTON_W = 84;
    private static final int OVERLAY_BUTTON_H = 22;
    private static final int RESIZE_HANDLE = 10;
    private static final int MIN_ELEMENT_SIZE = 12;
    private static final double DEFAULT_TEXT_SCALE = 1.0D;
    private static final double MAX_TEXT_SCALE = 1.85D;
    private static final double MAX_WRAPPED_TEXT_SCALE = 1.9D;
    private static final String LAYOUT_CONFIG_FILE_NAME = "manosabamagic-mago-layout.json";
    private static final ResourceLocation MAGO_UI_TEXTURE = ResourceLocation
            .fromNamespaceAndPath(ManosabaMagic.MODID, "texture/mago/mago_ui.png");
    private static final String VOICE_HEADER = "角色声音";
    private static final String SOUND_HEADER = "游戏声音";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final EnumMap<LayoutElement, MutableRect> CUSTOM_LAYOUT = new EnumMap<>(LayoutElement.class);
    private static final EnumMap<LayoutElement, MutableRect> DEFAULT_LAYOUT = new EnumMap<>(LayoutElement.class);
    private static final Map<String, String> SOUND_ALIASES = new LinkedHashMap<>();
    private static final long DOUBLE_CLICK_INTERVAL_MS = 280L;
    private static boolean editModeEnabled = false;
    private static boolean layoutLoadedFromDisk = false;
    private final int restoreGuiScale;

    private static boolean aliasesLoadedFromDisk = false;
    private int scrollPx = 0;
    private String hoveredSoundId = "";
    private String hoveredNameSoundId = "";
    private String selectedSoundId = "";
    private String searchQuery = "";
    private boolean favoritesFirst = true;
    private boolean favoritesOnly = false;
    private boolean showBlocked = true;
    private boolean searchFocused = false;
    private String renamingSoundId = "";
    private String renameBuffer = "";
    private long lastNameClickAtMs = 0L;
    private String lastNameClickedSoundId = "";

    private LayoutElement activeElement = null;
    private DragMode activeDragMode = DragMode.NONE;
    private double dragStartMouseX;
    private double dragStartMouseY;
    private EnumMap<LayoutElement, MutableRect> dragSnapshot = null;

    public MagoSoundPanelScreen() {
        this(Minecraft.getInstance() == null ? 0 : Minecraft.getInstance().options.guiScale().get());
    }

    private MagoSoundPanelScreen(int restoreGuiScale) {
        super(createModularUi(), Component.empty());
        this.restoreGuiScale = restoreGuiScale;
    }

    public static void open(Minecraft minecraft) {
        if (minecraft == null) {
            return;
        }
        int guiScale = minecraft.options.guiScale().get();
        if (guiScale != 1) {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        }
        minecraft.setScreen(new MagoSoundPanelScreen(guiScale));
    }

    private static ModularUI createModularUi() {
        UIElement root = new UIElement()
                .layout(layout -> layout
                        .widthPercent(100)
                        .heightPercent(100))
                .style(style -> style.backgroundTexture(new ColorRectTexture(0x00000000)));
        return ModularUI.of(UI.of(root, screenSize -> Size.of(screenSize.getWidth(), screenSize.getHeight())))
                .shouldCloseOnEsc(true);
    }

    @Override
    public void init() {
        ensureLayoutInitialized();
        if (this.selectedSoundId.isBlank()) {
            this.selectedSoundId = MagoClientState.getSelectedSoundId();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && this.restoreGuiScale > 0 && minecraft.options.guiScale().get() != this.restoreGuiScale) {
            minecraft.options.guiScale().set(this.restoreGuiScale);
            minecraft.resizeDisplay();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x66_00_00_00);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ensureLayoutInitialized();
        if (!Config.MAGO_CLIENT.showLayoutEditorButton.get() && editModeEnabled) {
            editModeEnabled = false;
            clearDragState();
        }

        List<PanelRow> rows = buildPanelRows();
        MutableRect panel = rect(LayoutElement.PANEL);
        MutableRect sidebar = rect(LayoutElement.SIDEBAR);
        MutableRect listArea = rect(LayoutElement.LIST_AREA);
        MutableRect divider = rect(LayoutElement.DIVIDER);
        MutableRect searchLabel = rect(LayoutElement.SEARCH_LABEL);
        MutableRect searchBox = rect(LayoutElement.SEARCH_BOX);
        MutableRect sortLabel = rect(LayoutElement.SORT_LABEL);
        MutableRect filterFavorites = rect(LayoutElement.FILTER_FAVORITES);
        MutableRect filterBlocked = rect(LayoutElement.FILTER_BLOCKED);
        MutableRect countLabel = rect(LayoutElement.COUNT_LABEL);
        MutableRect summaryBox = rect(LayoutElement.SUMMARY_BOX);
        MutableRect summaryTitle = rect(LayoutElement.SUMMARY_TITLE);
        MutableRect summaryContent = rect(LayoutElement.SUMMARY_CONTENT);
        MutableRect hintPrimary = rect(LayoutElement.HINT_PRIMARY);
        MutableRect hintSecondary = rect(LayoutElement.HINT_SECONDARY);
        MutableRect headerMarks = rect(LayoutElement.HEADER_MARKS);
        MutableRect headerType = rect(LayoutElement.HEADER_TYPE);
        MutableRect headerName = rect(LayoutElement.HEADER_NAME);
        MutableRect scrollbarTrack = rect(LayoutElement.SCROLLBAR_TRACK);

        drawTexturedQuad(graphics, MAGO_UI_TEXTURE, panel.ix(), panel.iy(), panel.iw(), panel.ih(), 1.0F);
        graphics.fill(panel.ix(), panel.iy(), panel.iright(), panel.ibottom(), 0x16_08_05_11);
        fillRoundedRect(graphics, sidebar.ix(), sidebar.iy(), sidebar.iright(), sidebar.ibottom(), 8, 0x8C_18_10_20);
        fillRoundedRect(graphics, listArea.ix(), listArea.iy(), listArea.iright(), listArea.ibottom(), 8, 0x72_09_08_12);
        drawOutline(graphics, sidebar, 0x28_E6_C8_EA);
        drawOutline(graphics, listArea, 0x24_E6_C8_EA);
        graphics.fill(divider.ix(), divider.iy(), divider.iright(), divider.ibottom(), 0xC0_8D_6A_87);
        fillRoundedRect(graphics, summaryBox.ix(), summaryBox.iy(), summaryBox.iright(), summaryBox.ibottom(), 7, 0x8A_11_0C_16);
        drawOutline(graphics, summaryBox, 0x24_FF_D5_F0);
        fillRoundedRect(graphics, searchBox.ix(), searchBox.iy(), searchBox.iright(), searchBox.ibottom(), 4,
                searchFocused ? 0xA8_4A_35_4C : 0x88_24_19_2B);
        fillRoundedRect(graphics, searchBox.ix() + 1, searchBox.iy() + 1, searchBox.iright() - 1, searchBox.ibottom() - 1, 3,
                0xC0_06_06_0A);

        drawFittedText(graphics, "检索", searchLabel, 0xD8_FF_F5_FF, Align.LEFT);
        drawFittedText(graphics, searchQuery + (searchFocused ? "_" : ""), inset(searchBox, 6, 3), 0xEE_FF_FF_FF,
                Align.LEFT);
        drawFittedText(graphics, favoritesFirst ? "排序：收藏优先" : "排序：按 ID", sortLabel, 0xCC_FF_EE_FF,
                Align.LEFT);
        drawFilterChip(graphics, filterFavorites, "仅收藏", favoritesOnly, mouseX, mouseY);
        drawFilterChip(graphics, filterBlocked, showBlocked ? "显示屏蔽" : "隐藏屏蔽", showBlocked, mouseX, mouseY);
        drawFittedText(graphics, "共 " + getFilteredEntries().size() + " 项", countLabel, 0xB8_FF_EE_FF, Align.LEFT);

        drawSummaryBox(graphics, summaryTitle, summaryContent);

        drawButton(graphics, rect(LayoutElement.BUTTON_FAVORITE), "收藏", !selectedSoundId.isBlank(), mouseX, mouseY);
        drawButton(graphics, rect(LayoutElement.BUTTON_BLOCK), "屏蔽", !selectedSoundId.isBlank(), mouseX, mouseY);
        drawButton(graphics, rect(LayoutElement.BUTTON_SELECT), "设为术式", !selectedSoundId.isBlank(), mouseX, mouseY);
        drawButton(graphics, rect(LayoutElement.BUTTON_CLEAR), "清空", true, mouseX, mouseY);

        drawFittedText(graphics, "标记", headerMarks, 0x88_FF_DD_EE, Align.LEFT);
        drawFittedText(graphics, "类型", headerType, 0x88_FF_DD_EE, Align.LEFT);
        drawFittedText(graphics, "名称 / ID", headerName, 0x88_FF_DD_EE, Align.LEFT);

        hoveredSoundId = "";
        hoveredNameSoundId = "";
        int contentTop = computeListContentTop(listArea, hintPrimary, hintSecondary, headerMarks, headerType,
                headerName, scrollbarTrack);
        int contentBottom = listArea.ibottom() - 8;
        int listHeight = Math.max(20, contentBottom - contentTop);
        int contentHeight = rows.size() * ROW_H;
        int maxScroll = Math.max(0, contentHeight - listHeight);
        scrollPx = clamp(scrollPx, 0, maxScroll);

        int x0 = listArea.ix() + 8;
        int x1 = Math.min(scrollbarTrack.ix() - 6, listArea.iright() - 8);
        int rowHighlightLeft = computeRowHighlightLeft(listArea, headerMarks, headerType, headerName);
        int rowHighlightRight = computeRowHighlightRight(x1, headerMarks, headerType, headerName);
        int visibleStartRow = scrollPx / ROW_H;
        int yOffset = scrollPx % ROW_H;
        int y = contentTop - yOffset;

        graphics.enableScissor(listArea.ix(), contentTop, listArea.iright(), contentBottom);
        for (int row = visibleStartRow; row < rows.size(); row++) {
            if (y >= contentBottom) {
                break;
            }

            int rowTop = y;
            int rowBottom = y + ROW_H;
            if (rowBottom > contentTop) {
                PanelRow panelRow = rows.get(row);
                if (panelRow.entry() == null) {
                    fillRoundedRect(graphics, x0 + 4, rowTop + 4, x1 - 4, rowBottom - 4, 4, 0x45_2D_22_38);
                    drawScaledString(graphics, panelRow.header(), x0 + 12, rowTop + 10, 0xDE_FF_E6_F5, 1.62D);
                    y += ROW_H;
                    continue;
                }

                boolean hovered = mouseX >= x0 && mouseX <= x1 && mouseY >= rowTop && mouseY <= rowBottom;
                if (hovered) {
                    hoveredSoundId = panelRow.entry().soundId();
                }
                boolean hoveredName = mouseX >= headerName.x && mouseX <= x1 && mouseY >= rowTop && mouseY <= rowBottom;
                if (hoveredName) {
                    hoveredNameSoundId = panelRow.entry().soundId();
                }

                MagoSoundEntry entry = panelRow.entry();
                int rowFill = entry.soundId().equals(selectedSoundId) ? 0x70_4C_263E : hovered ? 0x4A_3A_2745 : 0x20_08_06_10;
                fillRoundedRect(graphics, rowHighlightLeft, rowTop + 3, rowHighlightRight, rowBottom - 3, 4, rowFill);
                graphics.fill(rowHighlightLeft + 1, rowTop + 4, rowHighlightRight - 1, rowTop + 5,
                        entry.voice() ? 0x22_FF_B0_C0 : 0x22_A0_C8_FF);
                if (entry.soundId().equals(selectedSoundId)) {
                    graphics.fill(rowHighlightLeft, rowTop + 4, rowHighlightLeft + 3, rowBottom - 4, 0xCC_C6_63_9A);
                } else if (hovered) {
                    graphics.fill(rowHighlightLeft, rowTop + 4, rowHighlightLeft + 2, rowBottom - 4, 0xAA_9F_79_BD);
                }

                String shownName = renamingSoundId.equals(entry.soundId()) ? renameBuffer + "_" : displaySoundId(entry);
                drawMarks(graphics, headerMarks.ix(), rowTop + 14, entry);
                drawScaledString(graphics, entry.voice() ? "角色" : "音效", headerType.ix(), rowTop + 12,
                        entry.voice() ? 0xFF_FF_B0_C0 : 0xFF_A0_C8_FF, 1.54D);
                drawScaledString(graphics,
                        trimToWidth(shownName, Math.max(30, (int) ((x1 - headerName.ix() - 12) / 1.54D))),
                        headerName.ix(), rowTop + 12, 0xF0_FF_FF_FF, 1.54D);
            }
            y += ROW_H;
        }
        graphics.disableScissor();

        if (rows.isEmpty()) {
            drawFittedText(graphics, "没有匹配的声音", new MutableRect(listArea.x + 24, contentTop + 18,
                    Math.max(60.0D, listArea.w - 48.0D), 18.0D), 0xAA_FF_EE_FF, Align.CENTER);
            drawFittedText(graphics, "调整搜索词或关闭筛选后再试", new MutableRect(listArea.x + 24, contentTop + 42,
                    Math.max(60.0D, listArea.w - 48.0D), 16.0D), 0x88_DD_C9_DA, Align.CENTER);
        }

        drawScrollbar(graphics, scrollbarTrack, listHeight, contentHeight, maxScroll, contentTop, contentBottom);
        if (editModeEnabled) {
            drawEditOverlays(graphics);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ensureLayoutInitialized();
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (!renamingSoundId.isBlank()) {
            commitRename();
        }

        if (editModeEnabled) {
            LayoutElement target = findTopElement(mouseX, mouseY);
            if (target != null) {
                activeElement = target;
                activeDragMode = isOnResizeHandle(rect(target), mouseX, mouseY) ? DragMode.RESIZE : DragMode.MOVE;
                dragStartMouseX = mouseX;
                dragStartMouseY = mouseY;
                dragSnapshot = snapshotLayout();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (!hoveredNameSoundId.isBlank()) {
            long now = System.currentTimeMillis();
            if (hoveredNameSoundId.equals(lastNameClickedSoundId)
                    && now - lastNameClickAtMs <= DOUBLE_CLICK_INTERVAL_MS) {
                startRename(hoveredNameSoundId);
                lastNameClickedSoundId = "";
                lastNameClickAtMs = 0L;
                return true;
            }
            lastNameClickedSoundId = hoveredNameSoundId;
            lastNameClickAtMs = now;
        }

        if (!hoveredSoundId.isBlank()) {
            selectedSoundId = hoveredSoundId;
            return true;
        }

        MutableRect searchBox = rect(LayoutElement.SEARCH_BOX);
        searchFocused = searchBox.contains(mouseX, mouseY);
        if (searchFocused) {
            return true;
        }

        if (rect(LayoutElement.FILTER_FAVORITES).contains(mouseX, mouseY)) {
            favoritesOnly = !favoritesOnly;
            scrollPx = 0;
            return true;
        }
        if (rect(LayoutElement.FILTER_BLOCKED).contains(mouseX, mouseY)) {
            showBlocked = !showBlocked;
            scrollPx = 0;
            return true;
        }

        if (!selectedSoundId.isBlank()) {
            if (rect(LayoutElement.BUTTON_FAVORITE).contains(mouseX, mouseY)) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.TOGGLE_FAVORITE, selectedSoundId));
                return true;
            }
            if (rect(LayoutElement.BUTTON_BLOCK).contains(mouseX, mouseY)) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.TOGGLE_BLOCKED, selectedSoundId));
                return true;
            }
            if (rect(LayoutElement.BUTTON_SELECT).contains(mouseX, mouseY)) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.SET_SELECTED, selectedSoundId));
                return true;
            }
        }
        if (rect(LayoutElement.BUTTON_CLEAR).contains(mouseX, mouseY)) {
            PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.CLEAR_SELECTED, ""));
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!editModeEnabled || button != 0 || activeElement == null || dragSnapshot == null) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        double dx = mouseX - dragStartMouseX;
        double dy = mouseY - dragStartMouseY;

        if (activeElement == LayoutElement.PANEL) {
            applyPanelTransform(dx, dy);
            return true;
        }

        MutableRect rect = rect(activeElement);
        MutableRect start = dragSnapshot.get(activeElement);
        if (activeDragMode == DragMode.MOVE) {
            rect.x = start.x + dx;
            rect.y = start.y + dy;
        } else if (activeDragMode == DragMode.RESIZE) {
            rect.w = Math.max(MIN_ELEMENT_SIZE, start.w + dx);
            rect.h = Math.max(MIN_ELEMENT_SIZE, start.h + dy);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (editModeEnabled && button == 0) {
            writeCurrentLayoutToDefault();
        }
        clearDragState();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (editModeEnabled) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (scrollY == 0.0D) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        scrollPx -= (int) Math.round(scrollY * 18.0D);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!renamingSoundId.isBlank()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                cancelRename();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitRename();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !renameBuffer.isEmpty()) {
                renameBuffer = renameBuffer.substring(0, renameBuffer.length() - 1);
            }
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }

        if (editModeEnabled) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
            } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
            }
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_R) {
            favoritesFirst = !favoritesFirst;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_T) {
            favoritesOnly = !favoritesOnly;
            scrollPx = 0;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_G) {
            showBlocked = !showBlocked;
            scrollPx = 0;
            return true;
        }

        if (!selectedSoundId.isBlank()) {
            if (keyCode == GLFW.GLFW_KEY_F) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.TOGGLE_FAVORITE, selectedSoundId));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_B) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.TOGGLE_BLOCKED, selectedSoundId));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                PacketDistributor.sendToServer(new MagoMarkPayload(MagoMarkAction.SET_SELECTED, selectedSoundId));
                return true;
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!renamingSoundId.isBlank()) {
            if (!Character.isISOControl(codePoint) && renameBuffer.length() < 96) {
                renameBuffer += codePoint;
            }
            return true;
        }
        if (!editModeEnabled && searchFocused && !Character.isISOControl(codePoint)) {
            searchQuery += codePoint;
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void drawSummaryBox(GuiGraphics graphics, MutableRect titleRect, MutableRect contentRect) {
        drawFittedText(graphics, "当前选择", titleRect, 0xE8_FF_F1_FF, Align.LEFT);
        String summary = selectedSoundId.isBlank() ? "未选择" : displaySelectionSummary(selectedSoundId);
        drawWrappedText(graphics, summary, contentRect, 0xFF_FF_FF_FF);
    }

    private void drawButton(GuiGraphics graphics, MutableRect rect, String text, boolean enabled, double mouseX,
            double mouseY) {
        boolean hovered = rect.contains(mouseX, mouseY);
        int fill = !enabled ? 0x66_2A_24_2B : hovered ? 0xC0_7A_45_61 : 0xA4_38_20_32;
        fillRoundedRect(graphics, rect.ix(), rect.iy(), rect.iright(), rect.ibottom(), 4, fill);
        fillRoundedRect(graphics, rect.ix() + 1, rect.iy() + 1, rect.iright() - 1, rect.ibottom() - 1, 3,
                enabled ? 0xC0_12_09_13 : 0xA0_10_0D_12);
        graphics.fill(rect.ix() + 2, rect.iy() + 2, rect.iright() - 2, rect.iy() + 3,
                enabled ? 0x24_FF_D5_F0 : 0x10_FF_D5_F0);
        drawFittedText(graphics, text, rect, enabled ? 0xFF_FF_FF_FF : 0x88_D0_C9_D0, Align.CENTER);
    }

    private void drawFilterChip(GuiGraphics graphics, MutableRect rect, String text, boolean active, double mouseX,
            double mouseY) {
        boolean hovered = rect.contains(mouseX, mouseY);
        int outer = active ? 0xC0_7F_4D_6B : hovered ? 0x9A_4B_34_4B : 0x74_24_1A_28;
        int inner = active ? 0xD0_1F_14_22 : 0xA8_0B_0A_10;
        fillRoundedRect(graphics, rect.ix(), rect.iy(), rect.iright(), rect.ibottom(), 4, outer);
        fillRoundedRect(graphics, rect.ix() + 1, rect.iy() + 1, rect.iright() - 1, rect.ibottom() - 1, 3, inner);
        drawFittedText(graphics, text, rect, active ? 0xFF_FF_F7_FF : 0xCC_E8_DD_E8, Align.CENTER);
    }

    private void drawMarks(GuiGraphics graphics, int x, int y, MagoSoundEntry entry) {
        drawMarkDot(graphics, x, y, entry.favorite(), 0xFF_F0_C8_78);
        drawMarkDot(graphics, x + 18, y, entry.selected(), 0xFF_DD_86_C0);
        drawMarkDot(graphics, x + 36, y, entry.blocked(), 0xFF_8B_7A_94);
    }

    private void drawMarkDot(GuiGraphics graphics, int x, int y, boolean active, int color) {
        int outer = active ? color : 0x70_7D_6B_82;
        int inner = active ? 0xEE_14_0B_14 : 0x88_0A_08_0F;
        drawDisc(graphics, x + 5, y + 5, 5, outer);
        drawDisc(graphics, x + 5, y + 5, 3, inner);
        if (active) {
            graphics.fill(x + 4, y + 4, x + 6, y + 6, outer);
        }
    }

    private void drawScrollbar(GuiGraphics graphics, MutableRect track, int listHeight, int contentHeight,
            int maxScroll, int contentTop, int contentBottom) {
        graphics.fill(track.ix(), track.iy(), track.iright(), track.ibottom(), 0x55_12_0F_17);
        if (contentHeight <= listHeight || maxScroll <= 0) {
            graphics.fill(track.ix(), track.iy(), track.iright(), track.ibottom(), 0x88_33_2A_36);
            return;
        }

        int trackHeight = Math.max(1, contentBottom - contentTop);
        int thumbHeight = Math.max(24, (int) ((listHeight / (double) contentHeight) * trackHeight));
        int thumbTravel = Math.max(1, trackHeight - thumbHeight);
        int thumbTop = contentTop + (int) Math.round((scrollPx / (double) maxScroll) * thumbTravel);
        graphics.fill(track.ix(), thumbTop, track.iright(), thumbTop + thumbHeight, 0xB8_AA_76_A0);
    }

    private void drawOverlayButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!Config.MAGO_CLIENT.showLayoutEditorButton.get()) {
            return;
        }
        FixedRect editButton = overlayEditButton();
        drawOverlayButton(graphics, editButton, editModeEnabled ? "完成布局" : "布局编辑", mouseX, mouseY,
                0xB8_5B_3B_59);
    }

    private void drawOverlayButton(GuiGraphics graphics, FixedRect rect, String text, int mouseX, int mouseY,
            int hoverColor) {
        boolean hovered = rect.contains(mouseX, mouseY);
        int outer = hovered ? hoverColor : 0x9A_2C_1B_2B;
        graphics.fill(rect.x, rect.y, rect.right(), rect.bottom(), outer);
        graphics.fill(rect.x + 1, rect.y + 1, rect.right() - 1, rect.bottom() - 1, 0xC0_10_09_12);
        graphics.drawCenteredString(this.font, Component.literal(text), rect.x + rect.w / 2, rect.y + 7,
                0xFF_FF_FF_FF);
    }

    private void drawEditOverlays(GuiGraphics graphics) {
        for (LayoutElement element : LayoutElement.values()) {
            MutableRect rect = rect(element);
            drawOutline(graphics, rect, element == activeElement ? 0xFF_F6_CE_7A : 0xCC_9A_7A_B8);
            graphics.fill(rect.iright() - RESIZE_HANDLE, rect.ibottom() - RESIZE_HANDLE, rect.iright(), rect.ibottom(),
                    0xDD_F6_CE_7A);
            int labelY = rect.iy() - 10;
            if (labelY < 2) {
                labelY = rect.iy() + 2;
            }
            graphics.drawString(this.font, element.displayName, rect.ix() + 2, labelY, 0xFF_FF_EE_AA, false);
        }
    }

    private void drawOutline(GuiGraphics graphics, MutableRect rect, int color) {
        graphics.fill(rect.ix(), rect.iy(), rect.iright(), rect.iy() + 1, color);
        graphics.fill(rect.ix(), rect.ibottom() - 1, rect.iright(), rect.ibottom(), color);
        graphics.fill(rect.ix(), rect.iy(), rect.ix() + 1, rect.ibottom(), color);
        graphics.fill(rect.iright() - 1, rect.iy(), rect.iright(), rect.ibottom(), color);
    }

    private void drawFittedText(GuiGraphics graphics, String text, MutableRect rect, int color, Align align) {
        if (rect.w <= 2.0D || rect.h <= 2.0D || text.isEmpty()) {
            return;
        }
        int rawWidth = Math.max(1, this.font.width(text));
        double scaleX = (rect.w - 4.0D) / rawWidth;
        double scaleY = (rect.h - 2.0D) / this.font.lineHeight;
        double scale = clampDouble(Math.min(scaleX, scaleY), 0.55D, MAX_TEXT_SCALE);
        if (scaleX >= DEFAULT_TEXT_SCALE && scaleY >= DEFAULT_TEXT_SCALE) {
            scale = Math.min(MAX_TEXT_SCALE, Math.max(DEFAULT_TEXT_SCALE, scale));
        }
        int maxTextWidth = Math.max(4, (int) ((rect.w - 4.0D) / scale));
        String trimmed = trimToWidth(text, maxTextWidth);
        int textWidth = this.font.width(trimmed);
        double localX = switch (align) {
            case CENTER -> Math.max(0.0D, ((rect.w / scale) - textWidth) * 0.5D);
            case RIGHT -> Math.max(0.0D, (rect.w / scale) - textWidth - 2.0D);
            default -> 2.0D;
        };
        double localY = Math.max(0.0D, ((rect.h / scale) - this.font.lineHeight) * 0.5D);

        graphics.pose().pushPose();
        graphics.pose().translate(rect.x, rect.y, 0.0D);
        graphics.pose().scale((float) scale, (float) scale, 1.0F);
        graphics.drawString(this.font, trimmed, (int) Math.round(localX), (int) Math.round(localY), color, false);
        graphics.pose().popPose();
    }

    private void drawScaledString(GuiGraphics graphics, String text, int x, int y, int color, double scale) {
        if (text == null || text.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0D);
        graphics.pose().scale((float) scale, (float) scale, 1.0F);
        graphics.drawString(this.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void fillRoundedRect(GuiGraphics graphics, int left, int top, int right, int bottom, int radius,
            int color) {
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (r <= 0) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        graphics.fill(left + r, top, right - r, bottom, color);
        graphics.fill(left, top + r, right, bottom - r, color);
        for (int dy = 0; dy < r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            graphics.fill(left + r - dx, top + dy, right - r + dx, top + dy + 1, color);
            graphics.fill(left + r - dx, bottom - dy - 1, right - r + dx, bottom - dy, color);
        }
    }

    private static void drawDisc(GuiGraphics graphics, int centerX, int centerY, int radius, int color) {
        int radiusSq = radius * radius;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx * dx + dy * dy <= radiusSq) {
                    graphics.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, color);
                }
            }
        }
    }

    private void drawWrappedText(GuiGraphics graphics, String text, MutableRect rect, int color) {
        if (rect.w <= 4.0D || rect.h <= 4.0D) {
            return;
        }
        double availableWidth = rect.w - 4.0D;
        double availableHeight = rect.h - 4.0D;
        double scale = clampDouble(availableHeight / (this.font.lineHeight * 3.0D), 1.0D, MAX_WRAPPED_TEXT_SCALE);
        int wrapWidth = Math.max(12, (int) (availableWidth / scale));
        List<FormattedCharSequence> lines = this.font.split(Component.literal(text), wrapWidth);

        while (!lines.isEmpty() && lines.size() * this.font.lineHeight * scale > availableHeight && scale > 0.72D) {
            scale = Math.max(0.72D, scale - 0.08D);
            wrapWidth = Math.max(12, (int) (availableWidth / scale));
            lines = this.font.split(Component.literal(text), wrapWidth);
        }

        graphics.pose().pushPose();
        graphics.pose().translate(rect.x + 2.0D, rect.y + 2.0D, 0.0D);
        graphics.pose().scale((float) scale, (float) scale, 1.0F);
        int maxLines = Math.max(1, (int) ((rect.h - 4.0D) / (this.font.lineHeight * scale)));
        int y = 0;
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            graphics.drawString(this.font, lines.get(i), 0, y, color, false);
            y += this.font.lineHeight;
        }
        graphics.pose().popPose();
    }

    private LayoutElement findTopElement(double mouseX, double mouseY) {
        LayoutElement[] values = LayoutElement.values();
        for (int index = values.length - 1; index >= 0; index--) {
            LayoutElement candidate = values[index];
            double expand = candidate == LayoutElement.DIVIDER ? 8.0D : 3.0D;
            if (expandedRect(rect(candidate), expand).contains(mouseX, mouseY)) {
                return candidate;
            }
        }
        return null;
    }

    private int computeListContentTop(MutableRect listArea, MutableRect hintPrimary, MutableRect hintSecondary,
            MutableRect headerMarks, MutableRect headerType, MutableRect headerName, MutableRect scrollbarTrack) {
        double top = listArea.y + 8.0D;
        top = reserveTopSpace(listArea, hintPrimary, top);
        top = reserveTopSpace(listArea, hintSecondary, top);
        top = reserveTopSpace(listArea, headerMarks, top);
        top = reserveTopSpace(listArea, headerType, top);
        top = reserveTopSpace(listArea, headerName, top);
        if (scrollbarTrack != null) {
            top = Math.min(top, scrollbarTrack.y);
        }
        return (int) Math.round(top + 6.0D);
    }

    private double reserveTopSpace(MutableRect listArea, MutableRect candidate, double currentTop) {
        if (candidate == null) {
            return currentTop;
        }
        boolean intersectsHorizontally = candidate.right() >= listArea.x && candidate.x <= listArea.right();
        boolean staysNearTop = candidate.y <= listArea.y + 120.0D;
        if (!intersectsHorizontally || !staysNearTop) {
            return currentTop;
        }
        return Math.max(currentTop, candidate.bottom());
    }

    private int computeRowHighlightLeft(MutableRect listArea, MutableRect headerMarks, MutableRect headerType,
            MutableRect headerName) {
        double left = Math.min(headerMarks.x, Math.min(headerType.x, headerName.x)) - 8.0D;
        return (int) Math.round(Math.max(listArea.x + 4.0D, left));
    }

    private int computeRowHighlightRight(int contentRight, MutableRect headerMarks, MutableRect headerType,
            MutableRect headerName) {
        double right = Math.max(headerMarks.right(), Math.max(headerType.right(), headerName.right())) + 8.0D;
        return (int) Math.round(Math.min(contentRight - 4.0D, right));
    }

    private boolean isOnResizeHandle(MutableRect rect, double mouseX, double mouseY) {
        return mouseX >= rect.right() - RESIZE_HANDLE - 3
                && mouseX <= rect.right() + 3
                && mouseY >= rect.bottom() - RESIZE_HANDLE - 3
                && mouseY <= rect.bottom() + 3;
    }

    private void applyPanelTransform(double dx, double dy) {
        MutableRect startPanel = dragSnapshot.get(LayoutElement.PANEL);
        if (startPanel == null) {
            return;
        }

        if (activeDragMode == DragMode.MOVE) {
            for (LayoutElement element : LayoutElement.values()) {
                MutableRect current = rect(element);
                MutableRect start = dragSnapshot.get(element);
                current.x = start.x + dx;
                current.y = start.y + dy;
            }
            return;
        }

        double scaleX = Math.max(MIN_ELEMENT_SIZE, startPanel.w + dx) / Math.max(1.0D, startPanel.w);
        double scaleY = Math.max(MIN_ELEMENT_SIZE, startPanel.h + dy) / Math.max(1.0D, startPanel.h);
        for (LayoutElement element : LayoutElement.values()) {
            MutableRect current = rect(element);
            MutableRect start = dragSnapshot.get(element);
            current.x = startPanel.x + (start.x - startPanel.x) * scaleX;
            current.y = startPanel.y + (start.y - startPanel.y) * scaleY;
            current.w = Math.max(MIN_ELEMENT_SIZE, start.w * scaleX);
            current.h = Math.max(MIN_ELEMENT_SIZE, start.h * scaleY);
        }
    }

    private FixedRect overlayEditButton() {
        return new FixedRect(this.width - OVERLAY_BUTTON_W - 10, 10, OVERLAY_BUTTON_W, OVERLAY_BUTTON_H);
    }

    private void ensureLayoutInitialized() {
        if (!layoutLoadedFromDisk) {
            loadLayoutFromConfig();
            layoutLoadedFromDisk = true;
            aliasesLoadedFromDisk = true;
        }

        EnumMap<LayoutElement, MutableRect> defaults = createBuiltinDefaultLayout();
        CUSTOM_LAYOUT.clear();
        CUSTOM_LAYOUT.putAll(defaults);
        recoverDetachedElements(defaults);
    }

    private void writeCurrentLayoutToDefault() {
        DEFAULT_LAYOUT.clear();
        for (LayoutElement element : LayoutElement.values()) {
            MutableRect current = rect(element);
            if (current != null) {
                DEFAULT_LAYOUT.put(element, current.copy());
            }
        }
        saveLayoutToConfig();
    }

    private void loadLayoutFromConfig() {
        DEFAULT_LAYOUT.clear();
        SOUND_ALIASES.clear();
        EnumMap<LayoutElement, MutableRect> builtinDefaults = createBuiltinDefaultLayout();
        Path configPath = getLayoutConfigPath();
        if (!Files.exists(configPath)) {
            DEFAULT_LAYOUT.putAll(copyLayoutMap(builtinDefaults));
            return;
        }

        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            JsonElement rootElement = JsonParser.parseReader(reader);
            if (!rootElement.isJsonObject()) {
                DEFAULT_LAYOUT.putAll(copyLayoutMap(builtinDefaults));
                return;
            }

            JsonObject root = rootElement.getAsJsonObject();
            JsonObject layoutObject = root.has("layout") && root.get("layout").isJsonObject()
                    ? root.getAsJsonObject("layout")
                    : root;
            for (LayoutElement element : LayoutElement.values()) {
                JsonObject rectObject = layoutObject.has(element.name())
                        && layoutObject.get(element.name()).isJsonObject()
                                ? layoutObject.getAsJsonObject(element.name())
                                : null;
                if (rectObject == null) {
                    MutableRect fallback = builtinDefaults.get(element);
                    if (fallback != null) {
                        DEFAULT_LAYOUT.put(element, fallback.copy());
                    }
                    continue;
                }

                double x = getDouble(rectObject, "x", builtinDefaults.get(element).x);
                double y = getDouble(rectObject, "y", builtinDefaults.get(element).y);
                double w = Math.max(MIN_ELEMENT_SIZE, getDouble(rectObject, "w", builtinDefaults.get(element).w));
                double h = Math.max(MIN_ELEMENT_SIZE, getDouble(rectObject, "h", builtinDefaults.get(element).h));
                DEFAULT_LAYOUT.put(element, new MutableRect(x, y, w, h));
            }

            if (root.has("aliases") && root.get("aliases").isJsonObject()) {
                JsonObject aliasesObject = root.getAsJsonObject("aliases");
                for (Map.Entry<String, JsonElement> aliasEntry : aliasesObject.entrySet()) {
                    if (!aliasEntry.getValue().isJsonPrimitive()) {
                        continue;
                    }
                    String alias = aliasEntry.getValue().getAsString().trim();
                    if (!alias.isBlank()) {
                        SOUND_ALIASES.put(aliasEntry.getKey(), alias);
                    }
                }
            }
        } catch (IOException | IllegalStateException ex) {
            ManosabaMagic.LOGGER.warn("Failed to load Mago layout config from {}", configPath, ex);
            DEFAULT_LAYOUT.clear();
            SOUND_ALIASES.clear();
            DEFAULT_LAYOUT.putAll(copyLayoutMap(builtinDefaults));
        }
    }

    private static void saveLayoutToConfig() {
        Path configPath = getLayoutConfigPath();
        try {
            Files.createDirectories(configPath.getParent());
            JsonObject root = new JsonObject();
            JsonObject layoutObject = new JsonObject();
            for (LayoutElement element : LayoutElement.values()) {
                MutableRect rect = DEFAULT_LAYOUT.get(element);
                if (rect == null) {
                    continue;
                }
                JsonObject rectObject = new JsonObject();
                rectObject.addProperty("x", rect.x);
                rectObject.addProperty("y", rect.y);
                rectObject.addProperty("w", rect.w);
                rectObject.addProperty("h", rect.h);
                layoutObject.add(element.name(), rectObject);
            }
            root.add("layout", layoutObject);

            JsonObject aliasesObject = new JsonObject();
            for (Map.Entry<String, String> entry : SOUND_ALIASES.entrySet()) {
                if (!entry.getValue().isBlank()) {
                    aliasesObject.addProperty(entry.getKey(), entry.getValue());
                }
            }
            root.add("aliases", aliasesObject);
            try (Writer writer = Files.newBufferedWriter(configPath, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (IOException ex) {
            ManosabaMagic.LOGGER.warn("Failed to save Mago layout config to {}", configPath, ex);
        }
    }

    private static Path getLayoutConfigPath() {
        return FMLPaths.CONFIGDIR.get().resolve(LAYOUT_CONFIG_FILE_NAME);
    }

    private static EnumMap<LayoutElement, MutableRect> copyLayoutMap(EnumMap<LayoutElement, MutableRect> source) {
        EnumMap<LayoutElement, MutableRect> copy = new EnumMap<>(LayoutElement.class);
        for (LayoutElement element : LayoutElement.values()) {
            MutableRect rect = source.get(element);
            if (rect != null) {
                copy.put(element, rect.copy());
            }
        }
        return copy;
    }

    private static double getDouble(JsonObject object, String key, double fallback) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return object.get(key).getAsDouble();
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return fallback;
        }
    }

    private void recoverDetachedElements(EnumMap<LayoutElement, MutableRect> defaults) {
        double screenMargin = 18.0D;
        for (LayoutElement element : LayoutElement.values()) {
            MutableRect current = rect(element);
            if (current == null) {
                continue;
            }
            boolean horizontallyDetached = current.right() < screenMargin || current.x > this.width - screenMargin;
            boolean verticallyDetached = current.bottom() < screenMargin || current.y > this.height - screenMargin;
            if (horizontallyDetached || verticallyDetached) {
                MutableRect fallback = defaults.get(element);
                if (fallback != null) {
                    current.x = fallback.x;
                    current.y = fallback.y;
                    current.w = fallback.w;
                    current.h = fallback.h;
                }
            }
        }

        MutableRect listArea = rect(LayoutElement.LIST_AREA);
        MutableRect headerName = rect(LayoutElement.HEADER_NAME);
        MutableRect headerType = rect(LayoutElement.HEADER_TYPE);
        MutableRect scrollbarTrack = rect(LayoutElement.SCROLLBAR_TRACK);
        if (listArea != null && headerName != null && headerType != null) {
            double minimumX = headerType.right() + 12.0D;
            double maximumRight = Math.min(listArea.right() - 18.0D,
                    scrollbarTrack != null ? scrollbarTrack.x - 8.0D : listArea.right() - 18.0D);
            if (headerName.x < minimumX || headerName.x > maximumRight - 40.0D
                    || headerName.right() > this.width + 8.0D) {
                headerName.x = minimumX;
                headerName.w = Math.max(80.0D, maximumRight - minimumX);
            }
        }
    }

    private void resetLayout() {
        CUSTOM_LAYOUT.clear();
        CUSTOM_LAYOUT.putAll(createDefaultLayout());
    }

    private EnumMap<LayoutElement, MutableRect> createDefaultLayout() {
        if (!DEFAULT_LAYOUT.isEmpty()) {
            return copyLayoutMap(DEFAULT_LAYOUT);
        }

        return createBuiltinDefaultLayout();
    }

    private EnumMap<LayoutElement, MutableRect> createBuiltinDefaultLayout() {
        EnumMap<LayoutElement, MutableRect> defaults = new EnumMap<>(LayoutElement.class);
        double panelW = Math.min(this.width - 96.0D, (this.height - 88.0D) * 1376.0D / 768.0D);
        double panelH = panelW * 768.0D / 1376.0D;
        if (panelW < 720.0D || panelH < 420.0D) {
            panelW = Math.min(1120.0D, this.width - 24.0D);
            panelH = Math.min(560.0D, this.height - 24.0D);
        }
        double s = panelW / 1120.0D;
        double panelX = (this.width - panelW) * 0.5D;
        double panelY = (this.height - panelH) * 0.5D;
        double sidebarX = panelX + 22.0D * s;
        double sidebarY = panelY + 22.0D * s;
        double sidebarW = 278.0D * s;
        double sidebarH = panelH - 44.0D * s;
        double dividerX = sidebarX + sidebarW + 14.0D * s;
        double dividerY = panelY + 28.0D * s;
        double dividerH = panelH - 56.0D * s;
        double listX = dividerX + 18.0D * s;
        double listY = panelY + 22.0D * s;
        double listW = panelX + panelW - 26.0D * s - listX;
        double listH = panelH - 44.0D * s;

        defaults.put(LayoutElement.PANEL, new MutableRect(panelX, panelY, panelW, panelH));
        defaults.put(LayoutElement.SIDEBAR, new MutableRect(sidebarX, sidebarY, sidebarW, sidebarH));
        defaults.put(LayoutElement.DIVIDER, new MutableRect(dividerX, dividerY, 2.0D, dividerH));
        defaults.put(LayoutElement.LIST_AREA, new MutableRect(listX, listY, listW, listH));

        defaults.put(LayoutElement.SEARCH_LABEL, new MutableRect(sidebarX + 16.0D * s, panelY + 34.0D * s, 78.0D * s, 18.0D));
        defaults.put(LayoutElement.SEARCH_BOX,
                new MutableRect(sidebarX + 16.0D * s, panelY + 60.0D * s, sidebarW - 32.0D * s, 34.0D * s));
        defaults.put(LayoutElement.SORT_LABEL,
                new MutableRect(sidebarX + 16.0D * s, panelY + 118.0D * s, sidebarW - 32.0D * s, 18.0D));
        defaults.put(LayoutElement.FILTER_FAVORITES,
                new MutableRect(sidebarX + 16.0D * s, panelY + 154.0D * s, (sidebarW - 42.0D * s) * 0.5D, 30.0D * s));
        defaults.put(LayoutElement.FILTER_BLOCKED,
                new MutableRect(sidebarX + 26.0D * s + (sidebarW - 42.0D * s) * 0.5D, panelY + 154.0D * s,
                        (sidebarW - 42.0D * s) * 0.5D, 30.0D * s));
        defaults.put(LayoutElement.COUNT_LABEL,
                new MutableRect(sidebarX + 16.0D * s, panelY + 202.0D * s, sidebarW - 32.0D * s, 18.0D));
        defaults.put(LayoutElement.SUMMARY_BOX,
                new MutableRect(sidebarX + 16.0D * s, panelY + 244.0D * s, sidebarW - 32.0D * s, 118.0D * s));
        defaults.put(LayoutElement.SUMMARY_TITLE,
                new MutableRect(sidebarX + 26.0D * s, panelY + 258.0D * s, 96.0D * s, 18.0D));
        defaults.put(LayoutElement.SUMMARY_CONTENT,
                new MutableRect(sidebarX + 26.0D * s, panelY + 286.0D * s, sidebarW - 52.0D * s, 64.0D * s));

        double buttonsY = panelY + 386.0D * s;
        double buttonGap = 10.0D * s;
        double buttonW = (sidebarW - 32.0D * s - buttonGap) * 0.5D;
        defaults.put(LayoutElement.BUTTON_FAVORITE,
                new MutableRect(sidebarX + 16.0D * s, buttonsY, buttonW, BUTTON_HEIGHT * s));
        defaults.put(LayoutElement.BUTTON_BLOCK,
                new MutableRect(sidebarX + 16.0D * s + buttonW + buttonGap, buttonsY, buttonW, BUTTON_HEIGHT * s));
        defaults.put(LayoutElement.BUTTON_SELECT,
                new MutableRect(sidebarX + 16.0D * s, buttonsY + (BUTTON_HEIGHT + 10.0D) * s, buttonW, BUTTON_HEIGHT * s));
        defaults.put(LayoutElement.BUTTON_CLEAR,
                new MutableRect(sidebarX + 16.0D * s + buttonW + buttonGap, buttonsY + (BUTTON_HEIGHT + 10.0D) * s, buttonW,
                        BUTTON_HEIGHT * s));

        defaults.put(LayoutElement.HINT_PRIMARY, new MutableRect(listX, listY, 0.0D, 0.0D));
        defaults.put(LayoutElement.HINT_SECONDARY, new MutableRect(listX, listY, 0.0D, 0.0D));
        defaults.put(LayoutElement.HEADER_MARKS, new MutableRect(listX + 14.0D * s, listY + 34.0D * s, 62.0D * s, 18.0D));
        defaults.put(LayoutElement.HEADER_TYPE, new MutableRect(listX + 86.0D * s, listY + 34.0D * s, 58.0D * s, 18.0D));
        defaults.put(LayoutElement.HEADER_NAME,
                new MutableRect(listX + 162.0D * s, listY + 34.0D * s, listW - 218.0D * s, 18.0D));
        defaults.put(LayoutElement.SCROLLBAR_TRACK,
                new MutableRect(listX + listW - 16.0D * s, listY + 70.0D * s, SCROLLBAR_WIDTH, listH - 84.0D * s));
        return defaults;
    }

    private EnumMap<LayoutElement, MutableRect> snapshotLayout() {
        EnumMap<LayoutElement, MutableRect> snapshot = new EnumMap<>(LayoutElement.class);
        for (LayoutElement element : LayoutElement.values()) {
            snapshot.put(element, rect(element).copy());
        }
        return snapshot;
    }

    private void clearDragState() {
        activeElement = null;
        activeDragMode = DragMode.NONE;
        dragSnapshot = null;
    }

    private MutableRect rect(LayoutElement element) {
        return CUSTOM_LAYOUT.get(element);
    }

    private MutableRect inset(MutableRect rect, double insetX, double insetY) {
        return new MutableRect(rect.x + insetX, rect.y + insetY, Math.max(1.0D, rect.w - insetX * 2.0D),
                Math.max(1.0D, rect.h - insetY * 2.0D));
    }

    private MutableRect expandedRect(MutableRect rect, double expand) {
        return new MutableRect(rect.x - expand, rect.y - expand, rect.w + expand * 2.0D, rect.h + expand * 2.0D);
    }

    private List<MagoSoundEntry> getFilteredEntries() {
        List<MagoSoundEntry> entries = MagoClientState.getEntries();
        String q = searchQuery.toLowerCase(Locale.ROOT).trim();
        if (!q.isEmpty()) {
            entries = entries.stream()
                    .filter(entry -> entry.soundId().toLowerCase(Locale.ROOT).contains(q)
                            || displaySoundId(entry).toLowerCase(Locale.ROOT).contains(q))
                    .toList();
        }
        if (favoritesOnly) {
            entries = entries.stream().filter(MagoSoundEntry::favorite).toList();
        }
        if (!showBlocked) {
            entries = entries.stream().filter(entry -> !entry.blocked()).toList();
        }
        return entries;
    }

    private List<PanelRow> buildPanelRows() {
        List<MagoSoundEntry> entries = getFilteredEntries();
        List<MagoSoundEntry> voices = entries.stream().filter(MagoSoundEntry::voice).toList();
        List<MagoSoundEntry> sounds = entries.stream().filter(entry -> !entry.voice()).toList();
        List<PanelRow> rows = new ArrayList<>();
        if (!voices.isEmpty()) {
            rows.add(new PanelRow(null, VOICE_HEADER));
            rows.addAll(sortEntries(voices).stream().map(entry -> new PanelRow(entry, "")).toList());
        }
        if (!sounds.isEmpty()) {
            rows.add(new PanelRow(null, SOUND_HEADER));
            rows.addAll(sortEntries(sounds).stream().map(entry -> new PanelRow(entry, "")).toList());
        }
        return rows;
    }

    private List<MagoSoundEntry> sortEntries(List<MagoSoundEntry> source) {
        if (favoritesFirst) {
            return source.stream()
                    .sorted((a, b) -> {
                        if (a.favorite() != b.favorite()) {
                            return a.favorite() ? -1 : 1;
                        }
                        return a.soundId().compareToIgnoreCase(b.soundId());
                    })
                    .toList();
        }
        return source.stream()
                .sorted((a, b) -> a.soundId().compareToIgnoreCase(b.soundId()))
                .toList();
    }

    private void startRename(String soundId) {
        renamingSoundId = soundId;
        selectedSoundId = soundId;
        renameBuffer = SOUND_ALIASES.getOrDefault(soundId, resolveBaseDisplayName(soundId));
        searchFocused = false;
    }

    private void commitRename() {
        if (renamingSoundId.isBlank()) {
            return;
        }
        String trimmed = renameBuffer.trim();
        if (trimmed.isBlank() || trimmed.equals(resolveBaseDisplayName(renamingSoundId))) {
            SOUND_ALIASES.remove(renamingSoundId);
        } else {
            SOUND_ALIASES.put(renamingSoundId, trimmed);
        }
        renamingSoundId = "";
        renameBuffer = "";
        saveLayoutToConfig();
    }

    private void cancelRename() {
        renamingSoundId = "";
        renameBuffer = "";
    }

    public static String resolveDisplayName(String soundId) {
        ensureAliasCacheLoaded();
        String alias = SOUND_ALIASES.get(soundId);
        if (alias != null && !alias.isBlank()) {
            return alias;
        }
        return resolveBaseDisplayName(soundId, soundId.startsWith("voice:"));
    }

    private static void ensureAliasCacheLoaded() {
        if (aliasesLoadedFromDisk) {
            return;
        }
        loadAliasesFromConfig();
        aliasesLoadedFromDisk = true;
    }

    private static void loadAliasesFromConfig() {
        SOUND_ALIASES.clear();
        Path configPath = getLayoutConfigPath();
        if (!Files.exists(configPath)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            JsonElement rootElement = JsonParser.parseReader(reader);
            if (!rootElement.isJsonObject()) {
                return;
            }
            JsonObject root = rootElement.getAsJsonObject();
            if (!root.has("aliases") || !root.get("aliases").isJsonObject()) {
                return;
            }
            JsonObject aliasesObject = root.getAsJsonObject("aliases");
            for (Map.Entry<String, JsonElement> aliasEntry : aliasesObject.entrySet()) {
                if (!aliasEntry.getValue().isJsonPrimitive()) {
                    continue;
                }
                String alias = aliasEntry.getValue().getAsString().trim();
                if (!alias.isBlank()) {
                    SOUND_ALIASES.put(aliasEntry.getKey(), alias);
                }
            }
        } catch (IOException | IllegalStateException ex) {
            ManosabaMagic.LOGGER.warn("Failed to load Mago aliases from {}", configPath, ex);
            SOUND_ALIASES.clear();
        }
    }

    private static String displaySoundId(MagoSoundEntry entry) {
        String alias = resolveDisplayName(entry.soundId());
        if (!alias.equals(entry.soundId()) || entry.voice()) {
            return alias;
        }
        return resolveBaseDisplayName(entry.soundId(), false);
    }

    private String resolveBaseDisplayName(String soundId) {
        for (MagoSoundEntry entry : MagoClientState.getEntries()) {
            if (entry.soundId().equals(soundId)) {
                return resolveBaseDisplayName(entry.soundId(), entry.voice());
            }
        }
        return soundId;
    }

    private static String resolveBaseDisplayName(String soundId, boolean voice) {
        if (!voice) {
            return soundId;
        }
        String raw = soundId;
        if (!raw.startsWith("voice:")) {
            return raw;
        }
        String tagRaw = raw.substring("voice:".length());
        RegisterService.CharacterTag tag;
        try {
            tag = RegisterService.CharacterTag.valueOf(tagRaw);
        } catch (IllegalArgumentException ex) {
            return raw;
        }
        return CharacterRoleDisplayService.resolveRoleName(tag)
                .map(Component::getString)
                .orElse(raw);
    }

    private String displaySelectionSummary(String soundId) {
        for (MagoSoundEntry entry : MagoClientState.getEntries()) {
            if (!entry.soundId().equals(soundId)) {
                continue;
            }
            String type = entry.voice() ? "角色声音" : "游戏声音";
            String status = (entry.favorite() ? "收藏" : "未收藏") + " / " + (entry.blocked() ? "已屏蔽" : "可播放");
            return type + "\n" + displaySoundId(entry) + "\n" + status;
        }
        return resolveDisplayName(soundId);
    }

    private String trimToWidth(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisWidth = this.font.width(ellipsis);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (this.font.width(builder.toString() + ch) + ellipsisWidth > maxWidth) {
                break;
            }
            builder.append(ch);
        }
        return builder.isEmpty() ? ellipsis : builder + ellipsis;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private void drawTexturedQuad(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h,
            float alpha) {
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        var mat = graphics.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.addVertex(mat, (float) x, (float) (y + h), 0.0F).setUv(0.0F, 1.0F);
        bb.addVertex(mat, (float) (x + w), (float) (y + h), 0.0F).setUv(1.0F, 1.0F);
        bb.addVertex(mat, (float) (x + w), (float) y, 0.0F).setUv(1.0F, 0.0F);
        bb.addVertex(mat, (float) x, (float) y, 0.0F).setUv(0.0F, 0.0F);
        BufferUploader.drawWithShader(bb.buildOrThrow());

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private enum Align {
        LEFT,
        CENTER,
        RIGHT
    }

    private enum DragMode {
        NONE,
        MOVE,
        RESIZE
    }

    private enum LayoutElement {
        PANEL("主面板"),
        SIDEBAR("左侧栏"),
        DIVIDER("中间分隔线"),
        LIST_AREA("右侧列表区"),
        SEARCH_LABEL("搜索标签"),
        SEARCH_BOX("搜索框"),
        SORT_LABEL("排序文字"),
        FILTER_FAVORITES("仅收藏开关"),
        FILTER_BLOCKED("屏蔽显示开关"),
        COUNT_LABEL("数量文字"),
        SUMMARY_BOX("当前选择框"),
        SUMMARY_TITLE("当前选择标题"),
        SUMMARY_CONTENT("当前选择内容"),
        BUTTON_FAVORITE("收藏按钮"),
        BUTTON_BLOCK("屏蔽按钮"),
        BUTTON_SELECT("选中按钮"),
        BUTTON_CLEAR("清除选中按钮"),
        HINT_PRIMARY("快捷键提示一"),
        HINT_SECONDARY("快捷键提示二"),
        HEADER_MARKS("标记列标题"),
        HEADER_TYPE("类型列标题"),
        HEADER_NAME("名称列标题"),
        SCROLLBAR_TRACK("滚动条轨道");

        private final String displayName;

        LayoutElement(String displayName) {
            this.displayName = displayName;
        }
    }

    private static final class MutableRect {
        private double x;
        private double y;
        private double w;
        private double h;

        private MutableRect(double x, double y, double w, double h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        private MutableRect copy() {
            return new MutableRect(x, y, w, h);
        }

        private double right() {
            return x + w;
        }

        private double bottom() {
            return y + h;
        }

        private int ix() {
            return (int) Math.round(x);
        }

        private int iy() {
            return (int) Math.round(y);
        }

        private int iw() {
            return (int) Math.round(w);
        }

        private int ih() {
            return (int) Math.round(h);
        }

        private int iright() {
            return (int) Math.round(right());
        }

        private int ibottom() {
            return (int) Math.round(bottom());
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= right() && mouseY >= y && mouseY <= bottom();
        }
    }

    private record FixedRect(int x, int y, int w, int h) {
        private int right() {
            return x + w;
        }

        private int bottom() {
            return y + h;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= right() && mouseY >= y && mouseY <= bottom();
        }
    }

    private record PanelRow(MagoSoundEntry entry, String header) {
    }
}
