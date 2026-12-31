package com.rubbishpicker.manosabamagic.hiro.client.gui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.lwjgl.glfw.GLFW;
import org.joml.Vector2f;
import org.joml.Vector4f;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib2.math.Size;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineNode;
import com.rubbishpicker.manosabamagic.hiro.client.HiroClientState;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineCreateSnapshotPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineExecuteRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineQueryPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRenamePayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSetNextPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffQueryPayload;

import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HiroTimelinePanelScreen extends ModularUIScreen {
    static final String NEXT_PREVIEW_ID = "__next_preview__";

    private static final int INPUT_MAX_LENGTH = 80;
    private static final int PANEL_PADDING = 22;
    private static final int HUD_HEIGHT = 72;
    private static final int HUD_SIGIL_SIZE = 52;
    private static final int ACTION_BUTTON_HEIGHT = 50;
    private static final int ACTION_BUTTON_WIDTH = 132;
    private static final int ACTION_BUTTON_SMALL_WIDTH = 104;
    private static final int ACTIONS_WIDTH = ACTION_BUTTON_WIDTH + ACTION_BUTTON_SMALL_WIDTH + 8;
    private static final int MIN_GRAPH_WIDTH = 112;
    private static final float PANEL_INSET_TOP = 0.088F;
    private static final float PANEL_INSET_LEFT = 0.053F;
    private static final float PANEL_INSET_RIGHT = 0.059F;
    private static final float PANEL_INSET_BOTTOM = 0.054F;
    private static final ResourceLocation HIRO_STAGE_TEXTURE = ResourceLocation
            .fromNamespaceAndPath("manosabamagic", "texture/hiro/hiro_ui.png");
    private static final ResourceLocation COCO_STAGE_TEXTURE = ResourceLocation
            .fromNamespaceAndPath("manosabamagic", "texture/coco/coco_timeline_ui.png");
    private static final int HIRO_STAGE_TEXTURE_WIDTH = 1376;
    private static final int HIRO_STAGE_TEXTURE_HEIGHT = 768;
    private final TimelineController controller;
    private final int restoreGuiScale;
    private final boolean readOnly;

    public HiroTimelinePanelScreen() {
        this(new TimelineController(), Minecraft.getInstance() == null ? 0 : Minecraft.getInstance().options.guiScale().get(),
                false);
    }

    private HiroTimelinePanelScreen(TimelineController controller, int restoreGuiScale, boolean readOnly) {
        super(createModularUi(configureController(controller, readOnly)),
                Component.translatable("manosabamagic.hiro.timeline.panel.title"));
        this.controller = controller;
        this.restoreGuiScale = restoreGuiScale;
        this.readOnly = readOnly;
        this.controller.screen = this;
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
        minecraft.setScreen(new HiroTimelinePanelScreen(new TimelineController(), guiScale, false));
    }

    public static void openReadOnlyCoco(Minecraft minecraft) {
        if (minecraft == null) {
            return;
        }
        int guiScale = minecraft.options.guiScale().get();
        if (guiScale != 1) {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        }
        minecraft.setScreen(new HiroTimelinePanelScreen(new TimelineController(), guiScale, true));
    }

    public boolean isReadOnlyView() {
        return this.readOnly;
    }

    private static TimelineController configureController(TimelineController controller, boolean readOnly) {
        controller.readOnly = readOnly;
        return controller;
    }

    @Override
    public void init() {
        super.init();
        this.controller.onInit();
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
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF080203);
        guiGraphics.fillGradient(0, 0, this.width, this.height, 0x6614070A, 0x00000000);
        int stageWidth = Math.min(this.width, (int) Math.floor(this.height * (16.0 / 9.0)));
        int stageHeight = Math.min(this.height, (int) Math.floor(stageWidth * (9.0 / 16.0)));
        int stageX = (this.width - stageWidth) / 2;
        int stageY = (this.height - stageHeight) / 2;
        float stageScaleX = stageWidth / (float) HIRO_STAGE_TEXTURE_WIDTH;
        float stageScaleY = stageHeight / (float) HIRO_STAGE_TEXTURE_HEIGHT;
        ResourceLocation stageTexture = this.readOnly ? COCO_STAGE_TEXTURE : HIRO_STAGE_TEXTURE;
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(stageX, stageY, 0);
        guiGraphics.pose().scale(stageScaleX, stageScaleY, 1.0F);
        guiGraphics.blit(stageTexture, 0, 0, 0, 0,
                HIRO_STAGE_TEXTURE_WIDTH, HIRO_STAGE_TEXTURE_HEIGHT,
                HIRO_STAGE_TEXTURE_WIDTH, HIRO_STAGE_TEXTURE_HEIGHT);
        guiGraphics.pose().popPose();
        guiGraphics.fillGradient(stageX, stageY, stageX + stageWidth, stageY + stageHeight, 0x18000000, 0x42000000);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.controller.beforeRender();
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_F5) {
            this.controller.requestRefresh();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (this.controller.submitFocusedEditor()) {
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && this.controller.cancelRename()) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.controller.handleActionMouseClicked(mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && this.controller.handleGraphMouseClicked(mouseX, mouseY)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.controller.handleGraphMouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    String bridgeBuildUiStateJson() {
        return "";
    }

    void bridgeSelectSnapshot(String snapshotId) {
        this.controller.selectSnapshot(snapshotId);
    }

    void bridgeBeginRenameSnapshot(String snapshotId) {
        this.controller.beginRenameSnapshot(snapshotId);
    }

    void bridgeToggleRollbackSelection(String snapshotId) {
        this.controller.toggleRollbackSelection(snapshotId);
    }

    void bridgeSyncDraft(String snapshotId, String value) {
        if (NEXT_PREVIEW_ID.equals(snapshotId)) {
            this.controller.previewDraft = limitInput(value);
            return;
        }
        if (snapshotId != null && snapshotId.equals(this.controller.editingSnapshotId)) {
            this.controller.renameDraft = limitInput(value);
        }
    }

    void bridgeConsumePendingCenter() {
    }

    public boolean previewSmokeInteractions() {
        if (!HiroClientState.isMockTimelineModeEnabled()) {
            return false;
        }
        this.controller.beforeRender();
        boolean selectedTarget = this.controller.previewClickSnapshotNode("mock_old_future");
        selectedTarget = this.controller.previewClickSnapshotNode("mock_old_future") || selectedTarget;
        boolean targetChanged = "mock_old_future".equals(HiroClientState.getSelectedRollbackSnapshotId());
        boolean executeClicked = this.controller.previewClickActionButton(this.controller.clearTargetButton);
        int beforeCreate = HiroClientState.getTimelineNodes().size();
        boolean createClicked = this.controller.previewClickActionButton(this.controller.focusPreviewButton);
        boolean nodeCreated = createClicked && HiroClientState.getTimelineNodes().size() == beforeCreate + 1;
        HiroClientState.resetMockTimelinePreview();
        this.controller.focusedSnapshotId = this.controller.resolveViewState().currentId();
        return selectedTarget && targetChanged && executeClicked && nodeCreated;
    }

    public boolean previewBranchScenario() {
        if (!HiroClientState.isMockTimelineModeEnabled()) {
            return false;
        }
        this.controller.beforeRender();
        boolean selectedTarget = "mock_branch_day23".equals(HiroClientState.getSelectedRollbackSnapshotId());
        boolean executeClicked = this.controller.previewClickActionButton(this.controller.clearTargetButton);
        boolean createClicked = this.controller.previewClickActionButton(this.controller.focusPreviewButton);
        this.controller.beforeRender();
        return selectedTarget && executeClicked && createClicked;
    }

    private static ModularUI createModularUi(TimelineController controller) {
        UIElement root = new UIElement()
                .layout(layout -> layout
                        .widthPercent(100)
                        .heightPercent(100)
                        .alignItems(AlignItems.CENTER)
                        .justifyContent(AlignContent.CENTER))
                .style(style -> style.backgroundTexture(new ColorRectTexture(0x00000000)));

        controller.panel = new UIElement()
                .layout(layout -> layout
                        .positionType(TaffyPosition.ABSOLUTE)
                        .left(0)
                        .top(0)
                        .width(1120)
                        .height(640)
                        .paddingAll(PANEL_PADDING)
                        .gapAll(16)
                        .flexDirection(FlexDirection.COLUMN))
                .style(style -> style.backgroundTexture(GuiTextureGroup.of(
                        RectTexture.of(0x94080103).setRadius(new Vector4f(0, 0, 0, 0)),
                        new ColorBorderTexture(-1, 0x14FFFFFF))));

        UIElement hud = new UIElement()
                .layout(layout -> layout
                        .widthPercent(100)
                        .height(HUD_HEIGHT)
                        .paddingTop(8)
                        .paddingBottom(8)
                        .paddingLeft(10)
                        .paddingRight(10)
                        .gapAll(12)
                        .flexDirection(FlexDirection.ROW)
                        .alignItems(AlignItems.CENTER))
                .style(style -> style.backgroundTexture(GuiTextureGroup.of(
                        RectTexture.of(0x4D000000).setRadius(new Vector4f(8, 8, 8, 8)),
                        new ColorBorderTexture(-1, 0x20FFD2D2))));

        UIElement sigil = new SigilElement()
                .layout(layout -> layout.width(HUD_SIGIL_SIZE).height(HUD_SIGIL_SIZE));

        controller.statusText = new FittedStatusElement();
        controller.statusText.layout(layout -> layout.flex(1).height(36));

        UIElement actions = new UIElement()
                .layout(layout -> layout
                        .width(ACTIONS_WIDTH)
                        .heightPercent(100)
                        .gapAll(8)
                        .flexDirection(FlexDirection.ROW)
                        .alignItems(AlignItems.CENTER));

        controller.focusPreviewButton = actionButton(
                Component.literal("下一节点"),
                false,
                false,
                event -> controller.beginRenameSnapshot(NEXT_PREVIEW_ID));
        controller.clearTargetButton = actionButton(
                Component.literal("清除目标"),
                true,
                true,
                event -> controller.executeRollback());
        controller.refreshButton = actionButton(
                Component.literal("刷新"),
                false,
                false,
                event -> controller.requestRefresh());
        controller.refreshButton.setDisplay(false);
        actions.addChildren(controller.focusPreviewButton, controller.clearTargetButton);

        hud.addChildren(sigil, controller.statusText, actions);

        UIElement shell = new UIElement()
                .layout(layout -> layout.widthPercent(100).flex(1))
                .style(style -> style.backgroundTexture(GuiTextureGroup.of(
                        RectTexture.of(0x6B000000).setRadius(new Vector4f(10, 10, 10, 10)),
                        new ColorBorderTexture(-1, 0x12FFE9E9))));

        controller.graphElement = new TimelineGraphElement(controller);
        controller.graphElement.layout(layout -> layout.widthPercent(100).heightPercent(100));
        shell.addChild(controller.graphElement);

        controller.panel.addChildren(hud, shell);
        root.addChild(controller.panel);

        return ModularUI.of(UI.of(root, screenSize -> Size.of(screenSize.getWidth(), screenSize.getHeight())))
                .shouldCloseOnEsc(true);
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

    private static TextField editorField() {
        TextField field = new TextField();
        field.setAnyString();
        field.layout(layout -> layout.width(180).height(22));
        field.style(style -> style.backgroundTexture(GuiTextureGroup.of(
                RectTexture.of(0x61000000).setRadius(new Vector4f(0, 0, 0, 0)),
                new ColorBorderTexture(-1, 0x7FFFD2D2))));
        field.textFieldStyle(style -> style
                .placeholder(Component.empty())
                .fontSize(18)
                .textColor(0xFFFFF0EC)
                .cursorColor(0xFFFFE1DA)
                .textShadow(false)
                .focusOverlay(Sprites.RECT_RD_T_SOLID));
        return field;
    }

    private static Button actionButton(Component label, boolean primary, boolean wide,
            java.util.function.Consumer<UIEvent> onClick) {
        Button button = new Button();
        button.setText(label);
        button.setOnClick(event -> onClick.accept(event));
        button.layout(layout -> layout.height(ACTION_BUTTON_HEIGHT).width(wide ? ACTION_BUTTON_WIDTH : ACTION_BUTTON_SMALL_WIDTH));
        button.text.layout(layout -> layout.widthPercent(100).heightPercent(100).marginHorizontal(0));
        button.buttonStyle(style -> style
                .baseTexture(GuiTextureGroup.of(
                        RectTexture.of(primary ? 0xFFF1C66F : 0x09FFFFFF).setRadius(new Vector4f(0, 0, 0, 0)),
                        new ColorBorderTexture(-1, primary ? 0x00FFFFFF : 0x2EFFD2D2)))
                .hoverTexture(GuiTextureGroup.of(
                        RectTexture.of(primary ? 0xFFF7D483 : 0x80481218).setRadius(new Vector4f(0, 0, 0, 0)),
                        new ColorBorderTexture(-1, primary ? 0x00FFFFFF : 0x8EFFF0F0)))
                .pressedTexture(GuiTextureGroup.of(
                        RectTexture.of(primary ? 0xFFD7AF62 : 0x9C401014).setRadius(new Vector4f(0, 0, 0, 0)),
                        new ColorBorderTexture(-1, primary ? 0x00FFFFFF : 0x60FFBABA))));
        button.textStyle(style -> style
                .fontSize(13)
                .textColor(primary ? 0xFF230B0D : 0xFFFFF0EC)
                .textShadow(false)
                .textWrap(TextWrap.HIDE)
                .adaptiveWidth(false)
                .textAlignHorizontal(Horizontal.CENTER)
                .textAlignVertical(Vertical.CENTER));
        button.text.setOverflowVisible(false);
        return button;
    }

    private static String translated(Component component) {
        return component == null ? "" : component.getString();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String limitInput(String value) {
        String safeValue = safe(value);
        return safeValue.length() > INPUT_MAX_LENGTH ? safeValue.substring(0, INPUT_MAX_LENGTH) : safeValue;
    }

    private static void drawCircleLine(GuiGraphics graphics, int centerX, int centerY, int radius, int thickness, int color) {
        List<Vector2f> points = new ArrayList<>(25);
        for (int i = 0; i <= 24; i++) {
            double angle = Math.PI * 2.0D * i / 24.0D;
            points.add(new Vector2f(
                    (float) (centerX + Math.cos(angle) * radius),
                    (float) (centerY + Math.sin(angle) * radius)));
        }
        DrawerHelper.drawLines(graphics, points, color, color, Math.max(1.0F, thickness));
    }

    private static final class SigilElement extends UIElement {
        @Override
        public void drawBackgroundAdditional(GUIContext context) {
            int centerX = Math.round(getContentX() + getContentWidth() / 2.0F);
            int centerY = Math.round(getContentY() + getContentHeight() / 2.0F);
            int radius = Math.round(Math.min(getContentWidth(), getContentHeight()) / 2.0F) - 2;
            drawDisc(context.graphics, centerX, centerY, radius + 7, 0x10FF7080);
            drawDisc(context.graphics, centerX, centerY, radius, 0x1FFF7080);
            drawRing(context.graphics, centerX, centerY, radius, 2, 0x9EFF7080);
        }

        private static void drawDisc(GuiGraphics graphics, int centerX, int centerY, int radius, int color) {
            int radiusSq = radius * radius;
            for (int dy = -radius; dy <= radius; dy++) {
                int dx = (int) Math.floor(Math.sqrt(radiusSq - dy * dy));
                graphics.fill(centerX - dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, color);
            }
        }

        private static void drawRing(GuiGraphics graphics, int centerX, int centerY, int radius, int thickness, int color) {
            drawCircleLine(graphics, centerX, centerY, radius, thickness, color);
        }
    }

    private static final class FittedStatusElement extends TextElement {
        private Component displayText = Component.empty();

        @Override
        public TextElement setText(Component text) {
            this.displayText = text == null ? Component.empty() : text;
            return super.setText(Component.empty());
        }

        @Override
        public void drawBackgroundAdditional(GUIContext context) {
            String text = translated(this.displayText);
            if (text.isBlank()) {
                return;
            }
            int left = Math.round(getContentX());
            int top = Math.round(getContentY());
            int width = Math.round(getContentWidth());
            int height = Math.round(getContentHeight());
            if (width <= 4 || height <= 4) {
                return;
            }

            var font = Minecraft.getInstance().font;
            float scale = Math.min(1.45F, Math.max(0.72F, (height - 2.0F) / font.lineHeight));
            int maxTextWidth = Math.max(8, (int) ((width - 8.0F) / scale));
            String clipped = font.plainSubstrByWidth(safe(text), maxTextWidth);
            int y = top + Math.max(0, Math.round((height - font.lineHeight * scale) * 0.5F));
            context.graphics.pose().pushPose();
            context.graphics.pose().translate(left + 4, y, 0);
            context.graphics.pose().scale(scale, scale, 1.0F);
            context.graphics.drawString(font, clipped, 0, 0, 0xFFF8ECEC, false);
            context.graphics.pose().popPose();
        }
    }

    private static final class TimelineController {
        private HiroTimelinePanelScreen screen;
        private UIElement panel;
        private TextElement statusText;
        private Button focusPreviewButton;
        private Button clearTargetButton;
        private Button refreshButton;
        private TimelineGraphElement graphElement;
        private boolean canFocusPreview;
        private boolean canClearTarget;
        private boolean readOnly;

        private String focusedSnapshotId = "";
        private String editingSnapshotId = "";
        private String previewDraft = "";
        private String renameDraft = "";
        private boolean initialized = false;
        private boolean lastMockTimelineMode = false;

        private void onInit() {
            if (!this.initialized) {
                this.initialized = true;
                this.lastMockTimelineMode = HiroClientState.isMockTimelineModeEnabled();
                requestRefresh();
            }
        }

        private void beforeRender() {
            syncStageLayout();
            syncMockModeWithConfig();
            TimelineViewState viewState = resolveViewState();
            updateControls(viewState);
            this.graphElement.setViewState(viewState);
        }

        private void syncStageLayout() {
            if (this.panel == null || this.screen == null) {
                return;
            }
            int screenWidth = this.screen.width;
            int screenHeight = this.screen.height;
            int stageWidth = Math.min(screenWidth, (int) Math.floor(screenHeight * (16.0 / 9.0)));
            int stageHeight = Math.min(screenHeight, (int) Math.floor(stageWidth * (9.0 / 16.0)));
            int stageX = (screenWidth - stageWidth) / 2;
            int stageY = (screenHeight - stageHeight) / 2;
            int panelX = stageX + Math.round(stageWidth * PANEL_INSET_LEFT);
            int panelY = stageY + Math.round(stageHeight * PANEL_INSET_TOP);
            int panelWidth = stageWidth - Math.round(stageWidth * (PANEL_INSET_LEFT + PANEL_INSET_RIGHT));
            int panelHeight = stageHeight - Math.round(stageHeight * (PANEL_INSET_TOP + PANEL_INSET_BOTTOM));
            this.panel.layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(panelX)
                    .top(panelY)
                    .width(Math.max(320, panelWidth))
                    .height(Math.max(220, panelHeight)));
        }

        private void updateControls(TimelineViewState viewState) {
            String message = safe(HiroClientState.getTimelineStatusMessage());
            if (message.isBlank()) {
                message = this.readOnly
                        ? "时间的视差正在浮现。"
                        : viewState.mockMode()
                        ? "单击选中。双击名称重命名节点；双击圆形节点切换死亡回溯目标。"
                        : translated(Component.translatable("manosabamagic.hiro.timeline.panel.guide"));
            }
            this.statusText.setText(Component.literal(message));
            this.canClearTarget = !this.readOnly && viewState.canRewindAny() && !viewState.rollbackId().isBlank();
            this.canFocusPreview = !this.readOnly;
            if (this.clearTargetButton != null) {
                this.clearTargetButton.setDisplay(!this.readOnly);
                this.clearTargetButton.setActive(this.canClearTarget);
                this.clearTargetButton.setText(Component.literal("回溯分支"));
            }
            if (this.focusPreviewButton != null) {
                this.focusPreviewButton.setDisplay(!this.readOnly);
                this.focusPreviewButton.setActive(this.canFocusPreview);
                this.focusPreviewButton.setText(Component.literal("新增节点"));
            }
        }

        private boolean submitFocusedEditor() {
            if (this.editingSnapshotId.isBlank()) {
                return false;
            }
            if (NEXT_PREVIEW_ID.equals(this.editingSnapshotId)) {
                return submitNextEditor();
            }
            return submitRenameEditor();
        }

        private boolean submitNextEditor() {
            this.previewDraft = limitInput(this.graphElement.inlineEditorValue());
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.setMockNextSnapshotMessage(this.previewDraft);
            } else {
                PacketDistributor.sendToServer(new HiroTimelineSetNextPayload(this.previewDraft));
            }
            this.focusedSnapshotId = NEXT_PREVIEW_ID;
            this.editingSnapshotId = "";
            this.graphElement.clearInlineFocus();
            return true;
        }

        private void createSnapshotFromPanel() {
            if (this.readOnly) {
                return;
            }
            String message = safe(resolveViewState().nextMessage());
            if (NEXT_PREVIEW_ID.equals(this.editingSnapshotId)) {
                message = limitInput(this.graphElement.inlineEditorValue());
            }
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.createMockSnapshot(message);
            } else {
                PacketDistributor.sendToServer(new HiroTimelineCreateSnapshotPayload(message));
            }
            this.focusedSnapshotId = "";
            this.editingSnapshotId = "";
            this.graphElement.clearInlineFocus();
            this.graphElement.pendingCenterCurrent = true;
        }

        private boolean submitRenameEditor() {
            if (this.readOnly) {
                return false;
            }
            TimelineViewState viewState = resolveViewState();
            TimelineNodeState focused = viewState.nodeById(this.focusedSnapshotId);
            if (focused == null) {
                return false;
            }
            this.renameDraft = limitInput(this.graphElement.inlineEditorValue());
            if (!HiroClientState.isMockTimelineModeEnabled()) {
                PacketDistributor.sendToServer(new HiroTimelineRenamePayload(focused.id(), this.renameDraft));
            }
            this.editingSnapshotId = "";
            this.graphElement.clearInlineFocus();
            return true;
        }

        private void selectSnapshot(String snapshotId) {
            if (snapshotId == null || snapshotId.isBlank()) {
                return;
            }
            if (!this.editingSnapshotId.isBlank() && !snapshotId.equals(this.editingSnapshotId)) {
                submitFocusedEditor();
            }
            this.focusedSnapshotId = snapshotId;
            if (this.readOnly && !NEXT_PREVIEW_ID.equals(snapshotId)) {
                PacketDistributor.sendToServer(new CocoTimelineDiffQueryPayload(snapshotId));
            }
        }

        private void beginRenameSnapshot(String snapshotId) {
            if (this.readOnly) {
                selectSnapshot(snapshotId);
                return;
            }
            if (snapshotId == null || snapshotId.isBlank() || NEXT_PREVIEW_ID.equals(snapshotId)) {
                this.focusedSnapshotId = NEXT_PREVIEW_ID;
                this.editingSnapshotId = NEXT_PREVIEW_ID;
                this.previewDraft = safe(HiroClientState.getNextSnapshotMessage());
                return;
            }
            this.focusedSnapshotId = snapshotId;
            this.editingSnapshotId = snapshotId;
            this.renameDraft = rowMessage(snapshotId);
        }

        private boolean cancelRename() {
            if (this.editingSnapshotId.isBlank()) {
                return false;
            }
            this.previewDraft = safe(HiroClientState.getNextSnapshotMessage());
            this.renameDraft = "";
            this.editingSnapshotId = "";
            this.graphElement.clearInlineFocus();
            return true;
        }

        private void toggleRollbackSelection(String snapshotId) {
            if (snapshotId == null || snapshotId.isBlank() || NEXT_PREVIEW_ID.equals(snapshotId)
                    || !resolveViewState().canRewindAny()) {
                return;
            }
            String current = safe(HiroClientState.getSelectedRollbackSnapshotId());
            String next = snapshotId.equals(current) ? "" : snapshotId;
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.setMockSelectedRollbackSnapshotId(next);
            } else {
                PacketDistributor.sendToServer(new HiroTimelineRewindPayload(next));
            }
        }

        private void clearRollbackSelection() {
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.setMockSelectedRollbackSnapshotId("");
            } else {
                PacketDistributor.sendToServer(new HiroTimelineRewindPayload(""));
            }
        }

        private void executeRollback() {
            TimelineViewState viewState = resolveViewState();
            if (!viewState.canRewindAny() || viewState.rollbackId().isBlank()) {
                return;
            }
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.executeMockRollback();
                this.focusedSnapshotId = viewState.rollbackId();
                this.graphElement.pendingCenterCurrent = true;
                return;
            }
            PacketDistributor.sendToServer(new HiroTimelineExecuteRewindPayload());
        }

        private boolean handleGraphMouseClicked(double mouseX, double mouseY) {
            return this.graphElement != null && this.graphElement.handleMouseClicked(mouseX, mouseY);
        }

        private boolean handleActionMouseClicked(double mouseX, double mouseY) {
            if (hit(this.focusPreviewButton, mouseX, mouseY)) {
                createSnapshotFromPanel();
                return true;
            }
            if (this.canClearTarget && hit(this.clearTargetButton, mouseX, mouseY)) {
                executeRollback();
                return true;
            }
            if (hit(this.refreshButton, mouseX, mouseY)) {
                requestRefresh();
                return true;
            }
            return false;
        }

        private static boolean hit(UIElement element, double mouseX, double mouseY) {
            return element != null
                    && element.isVisible()
                    && element.isActive()
                    && mouseX >= element.getPositionX()
                    && mouseX <= element.getPositionX() + element.getSizeWidth()
                    && mouseY >= element.getPositionY()
                    && mouseY <= element.getPositionY() + element.getSizeHeight();
        }

        private boolean handleGraphMouseScrolled(double mouseX, double mouseY, double scrollY) {
            return this.graphElement != null && this.graphElement.handleMouseScrolled(mouseX, mouseY, scrollY);
        }

        private boolean previewClickSnapshotNode(String snapshotId) {
            return this.graphElement != null && this.graphElement.previewClickSnapshotNode(snapshotId);
        }

        private boolean previewClickActionButton(UIElement element) {
            if (this.screen == null || element == null || !element.isVisible() || !element.isActive()) {
                return false;
            }
            double x = element.getPositionX() + element.getSizeWidth() * 0.5D;
            double y = element.getPositionY() + element.getSizeHeight() * 0.5D;
            return this.screen.mouseClicked(x, y, 0);
        }

        private void requestRefresh() {
            if (HiroClientState.isMockTimelineModeEnabled()) {
                HiroClientState.applyMockTimelinePreview();
                return;
            }
            HiroClientState.clearTimeline();
            PacketDistributor.sendToServer(new HiroTimelineQueryPayload());
        }

        private void syncMockModeWithConfig() {
            boolean mockTimelineMode = HiroClientState.isMockTimelineModeEnabled();
            if (mockTimelineMode == this.lastMockTimelineMode) {
                return;
            }
            this.lastMockTimelineMode = mockTimelineMode;
            requestRefresh();
        }

        private TimelineViewState resolveViewState() {
            List<TimelineNodeState> nodes = HiroClientState.getTimelineNodes().stream()
                    .sorted(Comparator.comparingLong(HiroTimelineNode::createdAtMillis).reversed()
                            .thenComparing(HiroTimelineNode::id))
                    .map(TimelineNodeState::of)
                    .toList();
            Map<String, TimelineNodeState> byId = new HashMap<>();
            for (TimelineNodeState node : nodes) {
                byId.put(node.id(), node);
            }

            String currentId = safe(HiroClientState.getCurrentSnapshotId());
            String rollbackId = safe(HiroClientState.getSelectedRollbackSnapshotId());
            String nextMessage = safe(HiroClientState.getNextSnapshotMessage());

            if (!this.focusedSnapshotId.isBlank()
                    && !NEXT_PREVIEW_ID.equals(this.focusedSnapshotId)
                    && !byId.containsKey(this.focusedSnapshotId)) {
                this.focusedSnapshotId = "";
            }
            if (this.focusedSnapshotId.isBlank()) {
                this.focusedSnapshotId = !rollbackId.isBlank() && byId.containsKey(rollbackId) ? rollbackId : currentId;
                if (this.focusedSnapshotId.isBlank()) {
                    this.focusedSnapshotId = NEXT_PREVIEW_ID;
                }
            }
            if (!this.editingSnapshotId.isBlank()
                    && !NEXT_PREVIEW_ID.equals(this.editingSnapshotId)
                    && !byId.containsKey(this.editingSnapshotId)) {
                this.editingSnapshotId = "";
                this.renameDraft = "";
            }

            Set<String> currentSet = new HashSet<>();
            String cursor = currentId;
            while (!cursor.isBlank()) {
                TimelineNodeState node = byId.get(cursor);
                if (node == null || !currentSet.add(node.id())) {
                    break;
                }
                cursor = node.parentId();
            }

            return new TimelineViewState(
                    nodes,
                    byId,
                    currentId,
                    rollbackId,
                    this.focusedSnapshotId,
                    this.editingSnapshotId,
                    nextMessage,
                    safe(HiroClientState.getTimelineStatusMessage()),
                    HiroClientState.canRewindAny(),
                    HiroClientState.isMockTimelineModeEnabled(),
                    currentSet);
        }

        private String rowMessage(String snapshotId) {
            for (HiroTimelineNode node : HiroClientState.getTimelineNodes()) {
                if (node.id().equals(snapshotId)) {
                    return safe(node.message());
                }
            }
            return "";
        }
    }

    private static final class TimelineGraphElement extends UIElement {
        private static final int BASE_GRAPH_WIDTH = 318;
        private static final int ROW_HEIGHT = 78;
        private static final int ROW_GAP = 14;
        private static final int TOP_PAD = 116;
        private static final int BOTTOM_PAD = 92;
        private static final int LANE_GAP = 52;
        private static final int NODE_RADIUS = 12;
        private static final int ROW_GRAPH_GAP = 14;
        private static final int ROW_RIGHT_PAD = 46;
        private static final int LINK_SAMPLES = 18;
        private static final int LINK_GLOW_RADIUS = 4;
        private static final int LINK_CORE_RADIUS = 2;
        private static final DateTimeFormatter ROW_TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
                .withZone(ZoneId.systemDefault());
        private static final int[] BRANCH_COLORS = {
                0xFFBD5363,
                0xFFA9474F,
                0xFFC06446,
                0xFF8F3F58,
                0xFFB45A78,
                0xFFD06F55,
                0xFF93485F
        };

        private final TimelineController controller;
        private final TextField inlineEditor;
        private TimelineViewState viewState = TimelineViewState.empty();
        private LayoutModel lastModel = LayoutModel.empty();
        private float scrollOffset = 0;
        private String lastEditingId = "";
        private String lastCurrentId = "";
        private boolean didInitialScroll = false;
        private boolean syncingEditor = false;
        private boolean pendingCenterCurrent = false;
        private long lastManualClickAtMs = 0L;
        private String lastManualClickRowId = "";

        private TimelineGraphElement(TimelineController controller) {
            this.controller = controller;
            setOverflowVisible(false);
            addEventListener(UIEvents.CLICK, this::onClick);
            addEventListener(UIEvents.DOUBLE_CLICK, this::onDoubleClick);
            addEventListener(UIEvents.MOUSE_WHEEL, this::onMouseWheel);

            this.inlineEditor = editorField();
            this.inlineEditor.layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(0)
                    .top(0)
                    .width(160)
                    .height(22));
            this.inlineEditor.setVisible(false);
            this.inlineEditor.setActive(false);
            this.inlineEditor.setTextResponder(value -> {
                if (this.syncingEditor) {
                    return;
                }
                if (NEXT_PREVIEW_ID.equals(this.controller.editingSnapshotId)) {
                    this.controller.previewDraft = limitInput(value);
                } else if (!this.controller.editingSnapshotId.isBlank()) {
                    this.controller.renameDraft = limitInput(value);
                }
            });
            addChild(this.inlineEditor);
        }

        private TimelineGraphElement setViewState(TimelineViewState viewState) {
            TimelineViewState next = viewState == null ? TimelineViewState.empty() : viewState;
            if (!safe(next.currentId()).equals(this.lastCurrentId)) {
                if (!this.lastCurrentId.isBlank()) {
                    this.pendingCenterCurrent = true;
                }
                this.lastCurrentId = safe(next.currentId());
            }
            this.viewState = next;
            return this;
        }

        private String inlineEditorValue() {
            return this.inlineEditor.getValue();
        }

        private void clearInlineFocus() {
            this.inlineEditor.setVisible(false);
            this.inlineEditor.setActive(false);
            this.controller.screen.modularUI.clearFocus();
        }

        @Override
        public void drawBackgroundAdditional(GUIContext context) {
            float width = getContentWidth();
            float height = getContentHeight();
            drawPanelBackdrop(context.graphics, getContentX(), getContentY(), width, height);
            context.enableScissor(getContentX(), getContentY(), width, height);
            try {
                this.lastModel = buildModel(width);
                clampScroll(height);
                applyAutoScroll(height);
                drawGraph(context.graphics, this.lastModel);
                drawRows(context, this.lastModel, width);
                drawScrollbar(context.graphics, height);
                syncInlineEditor();
            } finally {
                context.disableScissor();
            }
        }

        private LayoutModel buildModel(float width) {
            List<RowVisual> rows = buildRows();
            Map<String, Integer> laneMap = assignLanes(this.viewState.nodes(), this.viewState.currentSet());
            laneMap.put(NEXT_PREVIEW_ID, laneMap.getOrDefault(this.viewState.currentId(), 0));
            int maxLane = Math.max(0, laneMap.values().stream().mapToInt(Integer::intValue).max().orElse(0));
            int graphWidth = graphWidthFor(width, maxLane);
            float laneStep = laneStepFor(graphWidth, maxLane);

            Map<String, Anchor> anchors = new HashMap<>();
            for (int index = 0; index < rows.size(); index++) {
                RowVisual row = rows.get(index);
                int lane = laneMap.getOrDefault(row.id(), 0);
                float centerX = laneX(graphWidth, lane, laneStep);
                float centerY = rowCenterY(index);
                float rowTop = centerY - rowHeight() / 2.0F;
                float rowLeft = graphWidth + ROW_GRAPH_GAP;
                anchors.put(row.id(), new Anchor(row.id(), row.parentId(), lane, centerX, centerY, rowTop, rowLeft));
            }
            int contentHeight = Math.max((int) (topPad() + rows.size() * rowStride() + bottomPad()), 1);
            return new LayoutModel(rows, anchors, graphWidth, laneStep, maxLane, contentHeight);
        }

        private List<RowVisual> buildRows() {
            List<RowVisual> rows = new ArrayList<>();
            int currentIndex = -1;
            for (int index = 0; index < this.viewState.nodes().size(); index++) {
                if (this.viewState.nodes().get(index).id().equals(this.viewState.currentId())) {
                    currentIndex = index;
                    break;
                }
            }

            int rowIndex = 0;
            for (TimelineNodeState node : this.viewState.nodes()) {
                if (rowIndex == currentIndex) {
                    rows.add(RowVisual.preview(
                            NEXT_PREVIEW_ID,
                            this.viewState.currentId(),
                            fallbackMessage(this.viewState.nextMessage()),
                            "NEXT / " + branchLabel(true),
                            NEXT_PREVIEW_ID.equals(this.viewState.focusedId())));
                }
                rows.add(RowVisual.snapshot(
                        node.id(),
                        node.parentId(),
                        fallbackMessage(node.message()),
                        formatInstant(node.createdAtMillis()) + " / " + branchLabel(this.viewState.currentSet().contains(node.id())),
                        node.id().equals(this.viewState.focusedId()),
                        node.id().equals(this.viewState.currentId()),
                        node.id().equals(this.viewState.rollbackId())));
                rowIndex++;
            }
            if (currentIndex < 0 && !this.viewState.currentId().isBlank()) {
                rows.add(0, RowVisual.preview(
                        NEXT_PREVIEW_ID,
                        this.viewState.currentId(),
                        fallbackMessage(this.viewState.nextMessage()),
                        "NEXT / " + branchLabel(true),
                        NEXT_PREVIEW_ID.equals(this.viewState.focusedId())));
            }
            return rows;
        }

        private String branchLabel(boolean currentBranch) {
            return currentBranch ? "当前分支" : "旁支";
        }

        private Map<String, Integer> assignLanes(List<TimelineNodeState> nodes, Set<String> currentSet) {
            Map<String, TimelineNodeState> byId = new HashMap<>();
            Map<String, List<TimelineNodeState>> children = new HashMap<>();
            for (TimelineNodeState node : nodes) {
                byId.put(node.id(), node);
                children.computeIfAbsent(node.parentId(), key -> new ArrayList<>()).add(node);
            }
            children.values().forEach(list -> list.sort(Comparator
                    .comparingLong(TimelineNodeState::createdAtMillis)
                    .thenComparing(TimelineNodeState::id)));
            Map<String, Integer> lanes = new HashMap<>();
            int[] nextLane = new int[] { 1 };
            List<TimelineNodeState> roots = nodes.stream()
                    .filter(node -> node.parentId().isBlank() || !byId.containsKey(node.parentId()))
                    .sorted(Comparator.comparingLong(TimelineNodeState::createdAtMillis)
                            .thenComparing(TimelineNodeState::id))
                    .toList();
            if (roots.isEmpty()) {
                return lanes;
            }

            for (TimelineNodeState node : nodes) {
                if (currentSet.contains(node.id())) {
                    lanes.put(node.id(), 0);
                }
            }
            if (lanes.isEmpty()) {
                TimelineNodeState primaryRoot = roots.getFirst();
                assignSideLane(primaryRoot, children, lanes, nextLane[0]++, nextLane);
            }

            for (TimelineNodeState node : nodes) {
                if (!currentSet.contains(node.id())) {
                    continue;
                }
                List<TimelineNodeState> childList = children.getOrDefault(node.id(), List.of());
                for (TimelineNodeState child : childList) {
                    if (currentSet.contains(child.id()) || lanes.containsKey(child.id())) {
                        continue;
                    }
                    assignSideLane(child, children, lanes, nextLane[0]++, nextLane);
                }
            }

            for (TimelineNodeState root : roots) {
                if (lanes.containsKey(root.id())) {
                    continue;
                }
                assignSideLane(root, children, lanes, nextLane[0]++, nextLane);
            }
            return lanes;
        }

        private void assignSideLane(TimelineNodeState node,
                Map<String, List<TimelineNodeState>> children,
                Map<String, Integer> lanes,
                int lane,
                int[] nextLane) {
            if (node == null || lanes.containsKey(node.id())) {
                return;
            }
            lanes.put(node.id(), lane);

            List<TimelineNodeState> childList = children.getOrDefault(node.id(), List.of());
            if (childList.isEmpty()) {
                return;
            }

            TimelineNodeState primaryChild = childList.getLast();

            if (primaryChild != null) {
                assignSideLane(primaryChild, children, lanes, lane, nextLane);
            }
            for (TimelineNodeState child : childList) {
                if (primaryChild != null && child.id().equals(primaryChild.id())) {
                    continue;
                }
                assignSideLane(child, children, lanes, nextLane[0]++, nextLane);
            }
        }

        private void drawGraph(GuiGraphics graphics, LayoutModel model) {
            for (RowVisual row : model.rows()) {
                Anchor child = model.anchors().get(row.id());
                Anchor parent = model.anchors().get(row.parentId());
                if (child == null || parent == null) {
                    continue;
                }
                drawBezierLink(graphics, child, parent, row);
            }
            for (RowVisual row : model.rows()) {
                Anchor anchor = model.anchors().get(row.id());
                if (anchor != null) {
                    drawNode(graphics, row, anchor);
                }
            }
        }

        private void drawRows(GUIContext context, LayoutModel model, float width) {
            for (RowVisual row : model.rows()) {
                Anchor anchor = model.anchors().get(row.id());
                if (anchor == null) {
                    continue;
                }
                drawRow(context, row, anchor, width);
            }
        }

        private void drawRow(GUIContext context, RowVisual row, Anchor anchor, float width) {
            GuiGraphics graphics = context.graphics;
            int y = Math.round(getContentY() + anchor.rowTop() - this.scrollOffset);
            int centerY = Math.round(getContentY() + anchor.centerY() - this.scrollOffset);
            int rowHeight = rowHeight();
            if (centerY < getContentY() - rowHeight || centerY > getContentY() + getContentHeight() + rowHeight) {
                return;
            }

            int left = Math.round(getContentX() + anchor.rowLeft());
            int right = Math.round(getContentX() + width - ROW_RIGHT_PAD);
            int top = y;
            int bottom = y + rowHeight;
            int radius = 10;
            fillRoundedRect(graphics, left + 2, top + 4, right + 2, bottom + 4, radius, 0x32000000);
            fillRoundedRect(graphics, left, top, right, bottom, radius, rowFillColor(row));
            fillRoundedRect(graphics, left + 1, top + 1, right - 1, Math.min(bottom - 1, top + 18), radius - 1, rowTopSheenColor(row));
            drawRoundedOutline(graphics, left, top, right, bottom, radius, rowOutlineColor(row));
            fillRoundedRect(graphics, left, top, Math.min(right, left + 3), bottom, Math.min(radius, 3), rowLineColor(row));
            if (row.focused()) {
                fillRoundedRect(graphics, left, top, right, bottom, radius, 0x14FF7080);
            }

            int textX = left + Math.max(9, Math.round(18 * densityScale()));
            int maxTextWidth = Math.max(36, right - textX - rowTagWidth(row) - 16);
            float titleScale = titleScale();
            float metaScale = metaScale();
            String title = trimToWidth(row.message(), Math.round(maxTextWidth / titleScale));
            String meta = trimToWidth(row.meta(), Math.round(maxTextWidth / metaScale));
            if (row.id().equals(this.viewState.editingId())) {
                // The actual TextField is rendered by LDLib2 as a child; keep the row shell otherwise quiet.
            } else {
                drawScaledString(graphics, title, textX, top + titleY(),
                        titleColor(row), titleScale);
            }
            drawScaledString(graphics, meta, textX, top + metaY(),
                    metaColor(row), metaScale);

            int tagX = right - 14;
            int tagHeight = tagHeight();
            int tagY = top + Math.max(8, Math.round((rowHeight - tagHeight) * 0.5F));
            if (row.current()) {
                tagX = drawTag(graphics, tagX, tagY, tagScale(),
                        translated(Component.translatable("manosabamagic.hiro.timeline.panel.head_tag")),
                        0xFFF1C66F, 0xFF211111);
            }
            if (row.target()) {
                tagX = drawTag(graphics, tagX, tagY, tagScale(),
                        translated(Component.translatable("manosabamagic.hiro.timeline.panel.target_tag")),
                        0xFFFF2B2B, 0xFF211111);
            }
            if (row.preview()) {
                drawTag(graphics, right - 14, tagY, tagScale(),
                        translated(Component.translatable("manosabamagic.hiro.timeline.panel.next_tag")),
                        0xFFB5BCC7, 0xFF211111);
            }
        }

        private void syncInlineEditor() {
            String editingId = safe(this.viewState.editingId());
            if (editingId.isBlank()) {
                if (!this.lastEditingId.isBlank()) {
                    this.inlineEditor.setVisible(false);
                    this.inlineEditor.setActive(false);
                }
                this.lastEditingId = "";
                return;
            }

            Anchor anchor = this.lastModel.anchors().get(editingId);
            RowVisual row = this.lastModel.rowById(editingId);
            if (anchor == null || row == null) {
                this.inlineEditor.setVisible(false);
                this.inlineEditor.setActive(false);
                this.lastEditingId = editingId;
                return;
            }

            float rowLeft = anchor.rowLeft() + Math.max(8, Math.round(14 * densityScale()));
            float rowTop = anchor.rowTop() - this.scrollOffset + Math.max(5, Math.round(8 * densityScale()));
            float rowWidth = getContentWidth() - anchor.rowLeft() - ROW_RIGHT_PAD;
            float editorWidth = Math.max(70, rowWidth - rowTagWidth(row) - 28);
            this.inlineEditor.layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(rowLeft)
                    .top(rowTop)
                    .width(editorWidth)
                    .height(Math.max(24, Math.round(28 * densityScale()))));
            this.inlineEditor.setVisible(true);
            this.inlineEditor.setActive(true);

            String desired = NEXT_PREVIEW_ID.equals(editingId)
                    ? limitInput(this.controller.previewDraft)
                    : limitInput(this.controller.renameDraft);
            if (!editingId.equals(this.lastEditingId) || !desired.equals(this.inlineEditor.getValue())) {
                this.syncingEditor = true;
                this.inlineEditor.setText(desired, false);
                int length = desired.length();
                this.inlineEditor.setCursor(length);
                this.inlineEditor.setSelection(length, length);
                this.syncingEditor = false;
            }
            if (!editingId.equals(this.lastEditingId)) {
                this.controller.screen.modularUI.requestFocus(this.inlineEditor);
            }
            this.lastEditingId = editingId;
        }

        private void drawBezierLink(GuiGraphics graphics, Anchor child, Anchor parent, RowVisual row) {
            int coreColor = row.preview() ? 0x7FB5BCC7 : (linkIsCurrent(row) ? 0xE6F1C66F : laneColor(child.lane()));
            int glowColor = row.preview() ? 0x22B5BCC7 : (linkIsCurrent(row) ? 0x33F1C66F : applyAlpha(coreColor, 0.16F));
            float x0 = getContentX() + child.centerX();
            float y0 = getContentY() + child.centerY() - this.scrollOffset;
            float x3 = getContentX() + parent.centerX();
            float y3 = getContentY() + parent.centerY() - this.scrollOffset;

            if (Math.abs(x0 - x3) < 0.1F) {
                drawLine(graphics, x0, y0, x3, y3, glowColor, LINK_GLOW_RADIUS * 2.0F);
                drawLine(graphics, x0, y0, x3, y3, coreColor, LINK_CORE_RADIUS * 2.0F);
                return;
            }

            float midY = y0 + (y3 - y0) * 0.5F;
            float c1x;
            float c2x;
            if (parent.lane() == 0 || child.lane() == parent.lane()) {
                c1x = x0;
                c2x = x0;
            } else if (child.lane() == 0) {
                c1x = x3;
                c2x = x3;
            } else {
                float bend = Math.max(18.0F, Math.abs(x0 - x3) * 0.35F);
                c1x = x0 > x3 ? x0 - bend : x0 + bend;
                c2x = x0 > x3 ? x3 + bend : x3 - bend;
            }

            List<Vector2f> points = new ArrayList<>(LINK_SAMPLES + 1);
            points.add(new Vector2f(x0, y0));
            for (int step = 1; step <= LINK_SAMPLES; step++) {
                float t = step / (float) LINK_SAMPLES;
                float px = cubicBezier(t, x0, c1x, c2x, x3);
                float py = cubicBezier(t, y0, midY, midY, y3);
                points.add(new Vector2f(px, py));
            }
            DrawerHelper.drawLines(graphics, points, glowColor, glowColor, LINK_GLOW_RADIUS * 2.0F);
            DrawerHelper.drawLines(graphics, points, coreColor, coreColor, LINK_CORE_RADIUS * 2.0F);
        }

        private void drawNode(GuiGraphics graphics, RowVisual row, Anchor anchor) {
            int centerX = Math.round(getContentX() + anchor.centerX());
            int centerY = Math.round(getContentY() + anchor.centerY() - this.scrollOffset);
            int nodeRadius = nodeRadius();
            if (centerY < getContentY() - nodeRadius * 3 || centerY > getContentY() + getContentHeight() + nodeRadius * 3) {
                return;
            }
            int color = row.preview() ? 0xFFB5BCC7 : row.target() ? 0xFFFF2B2B : row.current() ? 0xFFF1C66F : laneColor(anchor.lane());
            boolean glow = row.focused() || row.current() || row.target() || this.viewState.currentSet().contains(row.id());
            if (glow) {
                drawDisc(graphics, centerX, centerY, nodeRadius + 5, applyAlpha(color, 0.15F));
            }
            if (row.target()) {
                drawRing(graphics, centerX, centerY, nodeRadius + 2, 2, color);
                drawRing(graphics, centerX, centerY, nodeRadius - 1, 2, color);
                drawDisc(graphics, centerX, centerY, 2, color);
            } else if (row.current()) {
                drawDisc(graphics, centerX, centerY, nodeRadius + 1, 0xFF070102);
                drawRing(graphics, centerX, centerY, nodeRadius + 1, 2, color);
                drawDisc(graphics, centerX, centerY, Math.max(3, nodeRadius - 2), color);
            } else {
                drawDisc(graphics, centerX, centerY, row.preview() ? nodeRadius - 1 : nodeRadius, 0xEE070102);
                drawRing(graphics, centerX, centerY, row.preview() ? nodeRadius - 1 : nodeRadius, 2, color);
                if (!row.preview()) {
                    drawDisc(graphics, centerX, centerY, Math.max(2, nodeRadius - 3), color);
                }
            }
        }

        private boolean linkIsCurrent(RowVisual row) {
            return this.viewState.currentSet().contains(row.id()) && this.viewState.currentSet().contains(row.parentId());
        }

        private void onClick(UIEvent event) {
            if (isInsideInlineEditor(event)) {
                return;
            }
            RowVisual row = hitRow(event);
            if (row != null) {
                this.controller.selectSnapshot(row.id());
                event.stopPropagation();
            }
        }

        private void onDoubleClick(UIEvent event) {
            if (isInsideInlineEditor(event)) {
                return;
            }
            RowVisual row = hitRow(event);
            if (row == null) {
                return;
            }
            Anchor anchor = this.lastModel.anchors().get(row.id());
            if (anchor == null) {
                return;
            }
            float dx = event.x - (getContentX() + anchor.centerX());
            float dy = event.y - (getContentY() + anchor.centerY() - this.scrollOffset);
            int hitRadius = Math.round(nodeRadius() * 3.2F);
            if ((dx * dx + dy * dy) <= hitRadius * hitRadius && !row.preview()) {
                this.controller.toggleRollbackSelection(row.id());
            } else {
                this.controller.beginRenameSnapshot(row.id());
            }
            event.stopPropagation();
        }

        private void onMouseWheel(UIEvent event) {
            this.scrollOffset -= event.deltaY * 24;
            this.scrollOffset = Math.max(0, this.scrollOffset);
            event.stopPropagation();
        }

        private boolean handleMouseClicked(double mouseX, double mouseY) {
            if (isInsideInlineEditor(mouseX, mouseY) || !isInsideContent(mouseX, mouseY)) {
                return false;
            }
            RowVisual row = hitRow(mouseX, mouseY);
            if (row == null) {
                return false;
            }
            Anchor anchor = this.lastModel.anchors().get(row.id());
            if (anchor == null) {
                return false;
            }

            float dx = (float) mouseX - (getContentX() + anchor.centerX());
            float dy = (float) mouseY - (getContentY() + anchor.centerY() - this.scrollOffset);
            int hitRadius = Math.round(nodeRadius() * 3.4F);
            boolean nodeHit = (dx * dx + dy * dy) <= hitRadius * hitRadius;
            long now = System.currentTimeMillis();
            boolean doubleClick = row.id().equals(this.lastManualClickRowId) && now - this.lastManualClickAtMs <= 300L;
            this.lastManualClickRowId = row.id();
            this.lastManualClickAtMs = now;
            if (doubleClick && nodeHit && !row.preview()) {
                this.controller.toggleRollbackSelection(row.id());
            } else if (doubleClick) {
                this.controller.beginRenameSnapshot(row.id());
            } else {
                this.controller.selectSnapshot(row.id());
            }
            return true;
        }

        private boolean handleMouseScrolled(double mouseX, double mouseY, double scrollY) {
            if (!isInsideContent(mouseX, mouseY) || scrollY == 0.0D) {
                return false;
            }
            this.scrollOffset -= scrollY * 36.0F;
            this.scrollOffset = Math.max(0, this.scrollOffset);
            return true;
        }

        private boolean previewClickSnapshotNode(String snapshotId) {
            Anchor anchor = this.lastModel.anchors().get(snapshotId);
            if (anchor == null) {
                this.lastModel = buildModel(getContentWidth());
                anchor = this.lastModel.anchors().get(snapshotId);
            }
            if (anchor == null) {
                return false;
            }
            previewScrollToAnchor(anchor);
            double x = getContentX() + anchor.centerX();
            double y = getContentY() + anchor.centerY() - this.scrollOffset;
            return this.controller.screen.mouseClicked(x, y, 0);
        }

        private void previewScrollToAnchor(Anchor anchor) {
            float height = getContentHeight();
            float padding = Math.max(8.0F, 12.0F * densityScale());
            float top = anchor.rowTop() - this.scrollOffset;
            float bottom = top + rowHeight();
            if (top < padding) {
                this.scrollOffset = Math.max(0.0F, anchor.rowTop() - padding);
            } else if (bottom > height - padding) {
                this.scrollOffset = Math.max(0.0F, anchor.rowTop() + rowHeight() - height + padding);
            }
            clampScroll(height);
        }

        private RowVisual hitRow(UIEvent event) {
            for (RowVisual row : this.lastModel.rows()) {
                Anchor anchor = this.lastModel.anchors().get(row.id());
                if (anchor == null) {
                    continue;
                }
                float top = getContentY() + anchor.rowTop() - this.scrollOffset;
                float bottom = top + rowHeight();
                if (event.y >= top && event.y <= bottom && event.x >= getContentX()
                        && event.x <= getContentX() + getContentWidth()) {
                    return row;
                }
            }
            return null;
        }

        private RowVisual hitRow(double mouseX, double mouseY) {
            for (RowVisual row : this.lastModel.rows()) {
                Anchor anchor = this.lastModel.anchors().get(row.id());
                if (anchor == null) {
                    continue;
                }
                float top = getContentY() + anchor.rowTop() - this.scrollOffset;
                float bottom = top + rowHeight();
                if (mouseY >= top && mouseY <= bottom && mouseX >= getContentX()
                        && mouseX <= getContentX() + getContentWidth()) {
                    return row;
                }
            }
            return null;
        }

        private boolean isInsideInlineEditor(UIEvent event) {
            return isInsideInlineEditor(event.x, event.y);
        }

        private boolean isInsideInlineEditor(double mouseX, double mouseY) {
            return this.inlineEditor.isVisible()
                    && mouseX >= this.inlineEditor.getPositionX()
                    && mouseX <= this.inlineEditor.getPositionX() + this.inlineEditor.getSizeWidth()
                    && mouseY >= this.inlineEditor.getPositionY()
                    && mouseY <= this.inlineEditor.getPositionY() + this.inlineEditor.getSizeHeight();
        }

        private boolean isInsideContent(double mouseX, double mouseY) {
            return mouseX >= getContentX()
                    && mouseX <= getContentX() + getContentWidth()
                    && mouseY >= getContentY()
                    && mouseY <= getContentY() + getContentHeight();
        }

        private void applyAutoScroll(float height) {
            if (this.pendingCenterCurrent && !this.viewState.currentId().isBlank()) {
                Anchor current = this.lastModel.anchors().get(this.viewState.currentId());
                if (current != null) {
                    this.scrollOffset = Math.max(0, current.centerY() - height * 0.36F);
                }
                this.pendingCenterCurrent = false;
                this.didInitialScroll = true;
                return;
            }
            if (!this.didInitialScroll) {
                Anchor current = this.lastModel.anchors().get(this.viewState.currentId());
                if (current != null) {
                    this.scrollOffset = Math.max(0, current.centerY() - height * 0.7F);
                }
                this.didInitialScroll = true;
            }
        }

        private void clampScroll(float height) {
            float maxScroll = Math.max(0, this.lastModel.contentHeight() - height);
            this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, maxScroll));
        }

        private int graphWidthFor(float width, int maxLane) {
            int adaptiveBase = Math.max(MIN_GRAPH_WIDTH, Math.min(BASE_GRAPH_WIDTH, Math.round(width * 0.34F)));
            int desired = Math.max(adaptiveBase, 42 + maxLane * LANE_GAP);
            int max = Math.max(MIN_GRAPH_WIDTH, (int) Math.floor(width * 0.48F));
            return Math.min(desired, max);
        }

        private float laneStepFor(int graphWidth, int maxLane) {
            if (maxLane <= 0) {
                return LANE_GAP;
            }
            int expanded = 42 + maxLane * LANE_GAP;
            if (expanded <= graphWidth) {
                return LANE_GAP;
            }
            return Math.max(22.0F, Math.min(LANE_GAP, (graphWidth - 42.0F) / maxLane));
        }

        private float laneX(int graphWidth, int lane, float laneStep) {
            return Math.max(18.0F, graphWidth - 25.0F - lane * laneStep);
        }

        private float rowCenterY(int index) {
            return topPad() + index * rowStride() + rowHeight() / 2.0F;
        }

        private float densityScale() {
            float height = getContentHeight();
            float width = getContentWidth();
            float heightScale;
            if (height <= 260.0F) {
                heightScale = 0.48F;
            } else if (height <= 500.0F) {
                heightScale = 0.48F + (height - 260.0F) / 240.0F * 0.20F;
            } else if (height >= 680.0F) {
                heightScale = 1.0F;
            } else {
                heightScale = 0.68F + (height - 500.0F) / 180.0F * 0.32F;
            }
            float widthScale = width <= 520.0F ? 0.58F : width >= 900.0F ? 1.0F : 0.58F + (width - 520.0F) / 380.0F * 0.42F;
            return Math.max(0.46F, Math.min(1.0F, Math.min(heightScale, widthScale)));
        }

        private int rowHeight() {
            return Math.round(ROW_HEIGHT * densityScale());
        }

        private int rowStride() {
            return rowHeight() + Math.round(ROW_GAP * densityScale());
        }

        private int topPad() {
            return Math.round(TOP_PAD * densityScale());
        }

        private int bottomPad() {
            return Math.round(BOTTOM_PAD * densityScale());
        }

        private int nodeRadius() {
            return Math.max(5, Math.round(NODE_RADIUS * densityScale()));
        }

        private float titleScale() {
            return 1.18F + scaleUnit() * 1.07F;
        }

        private float metaScale() {
            return 0.82F + scaleUnit() * 0.83F;
        }

        private float tagScale() {
            return 0.78F + scaleUnit() * 1.0F;
        }

        private float scaleUnit() {
            return Math.max(0.0F, Math.min(1.0F, (densityScale() - 0.46F) / 0.54F));
        }

        private int titleY() {
            return Math.max(5, Math.round(9 * densityScale()));
        }

        private int metaY() {
            return Math.max(20, Math.round(rowHeight() - 20 * densityScale()));
        }

        private int tagHeight() {
            return Math.max(15, Math.round(24 * densityScale()));
        }

        private String fallbackCurrent() {
            return this.viewState.currentId().isBlank() ? "--" : this.viewState.currentId();
        }

        private static void drawPanelBackdrop(GuiGraphics graphics, float x, float y, float width, float height) {
            int left = Math.round(x);
            int top = Math.round(y);
            int right = Math.round(x + width);
            int bottom = Math.round(y + height);
            graphics.fill(left, top, right, bottom, 0x6B000000);
            graphics.fill(left, top, right, top + 1, 0x10FFFFFF);
            graphics.fill(left, top, left + 1, bottom, 0x10FFFFFF);
            graphics.fill(right - 1, top, right, bottom, 0x0D000000);
            graphics.fill(left, bottom - 1, right, bottom, 0x12000000);
            graphics.fillGradient(left, top, right, Math.min(bottom, top + 84), 0x12FF7E7E, 0x00000000);
            for (int gridX = left + 18; gridX < right - 18; gridX += 34) {
                graphics.fill(gridX, top, gridX + 1, bottom, 0x08FF7E7E);
            }
        }

        private void drawScrollbar(GuiGraphics graphics, float height) {
            float maxScroll = Math.max(0, this.lastModel.contentHeight() - height);
            if (maxScroll <= 0.5F) {
                return;
            }
            int right = Math.round(getContentX() + getContentWidth());
            int top = Math.round(getContentY());
            int bottom = Math.round(getContentY() + height);
            int trackX = right - 14;
            int trackTop = top + 18;
            int trackBottom = bottom - 18;
            int trackHeight = Math.max(1, trackBottom - trackTop);
            int thumbHeight = Math.max(34, Math.round(trackHeight * Math.min(1.0F, height / this.lastModel.contentHeight())));
            int thumbTop = trackTop + Math.round((trackHeight - thumbHeight) * (this.scrollOffset / maxScroll));

            graphics.fill(trackX + 5, trackTop, trackX + 6, trackBottom, 0x1AFF7E7E);
            graphics.fill(trackX + 2, thumbTop, trackX + 9, thumbTop + thumbHeight, 0x9A7E383A);
            graphics.fill(trackX + 2, thumbTop, trackX + 9, thumbTop + 1, 0x55FFC2C2);
            graphics.fill(trackX + 3, top + 9, trackX + 8, top + 10, 0x8A7E383A);
            graphics.fill(trackX + 4, top + 8, trackX + 7, top + 9, 0x8A7E383A);
            graphics.fill(trackX + 3, bottom - 10, trackX + 8, bottom - 9, 0x8A7E383A);
            graphics.fill(trackX + 4, bottom - 9, trackX + 7, bottom - 8, 0x8A7E383A);
        }

        private static int rowFillColor(RowVisual row) {
            if (row.preview()) {
                return 0xD8151B20;
            }
            if (row.current()) {
                return 0xD7341716;
            }
            if (row.target()) {
                return 0xDC2B0711;
            }
            return row.focused() ? 0x76231118 : 0x42140A0D;
        }

        private static int rowTopSheenColor(RowVisual row) {
            if (row.preview()) {
                return 0x2A26313A;
            }
            if (row.current()) {
                return 0x323C1E1A;
            }
            if (row.target()) {
                return 0x342F0B16;
            }
            return 0x161F1012;
        }

        private static int rowOutlineColor(RowVisual row) {
            if (row.preview()) {
                return 0x786B7280;
            }
            if (row.current()) {
                return 0xB87D4B38;
            }
            if (row.target()) {
                return 0xC45F2C3C;
            }
            return row.focused() ? 0x80542A32 : 0x58342127;
        }

        private static int rowLineColor(RowVisual row) {
            if (row.preview()) {
                return 0xC3B5BCC7;
            }
            if (row.current()) {
                return 0xE6F1C66F;
            }
            if (row.target()) {
                return 0xF2FF2B2B;
            }
            return 0x66332A2C;
        }

        private static int titleColor(RowVisual row) {
            if (row.preview()) {
                return 0xFFD7DCE6;
            }
            return 0xFFFFF0EC;
        }

        private static int metaColor(RowVisual row) {
            return row.preview() ? 0xFF929CA8 : 0xFF8A676B;
        }

        private static int laneColor(int lane) {
            return BRANCH_COLORS[Math.floorMod(lane, BRANCH_COLORS.length)];
        }

        private int rowTagWidth(RowVisual row) {
            int width = 0;
            if (row.current()) {
                width += tagWidth(translated(Component.translatable("manosabamagic.hiro.timeline.panel.head_tag")), tagScale()) + 6;
            }
            if (row.target()) {
                width += tagWidth(translated(Component.translatable("manosabamagic.hiro.timeline.panel.target_tag")), tagScale()) + 6;
            }
            if (row.preview()) {
                width += tagWidth(translated(Component.translatable("manosabamagic.hiro.timeline.panel.next_tag")), tagScale()) + 6;
            }
            return width;
        }

        private int tagWidth(String text, float scale) {
            return Math.round(Minecraft.getInstance().font.width(text) * scale) + Math.max(8, Math.round(14 * densityScale()));
        }

        private static String trimToWidth(String text, int width) {
            var font = Minecraft.getInstance().font;
            return font.plainSubstrByWidth(safe(text), Math.max(1, width));
        }

        private int drawTag(GuiGraphics graphics, int rightX, int y, float scale, String text, int fill, int color) {
            int width = tagWidth(text, scale);
            int left = rightX - width;
            int height = tagHeight();
            fillRoundedRect(graphics, left, y, rightX, y + height, Math.max(2, Math.round(4 * densityScale())), fill);
            drawScaledString(graphics, text, left + Math.max(4, Math.round(7 * densityScale())),
                    y + Math.max(3, Math.round((height - Minecraft.getInstance().font.lineHeight * scale) * 0.5F)),
                    color, scale);
            return left - 6;
        }

        private static void drawScaledString(GuiGraphics graphics, String text, int x, int y, int color, float scale) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(Minecraft.getInstance().font, text, 0, 0, color, false);
            graphics.pose().popPose();
        }

        private static void drawLine(GuiGraphics graphics, float x1, float y1, float x2, float y2, int color, float width) {
            DrawerHelper.drawLines(graphics, List.of(new Vector2f(x1, y1), new Vector2f(x2, y2)), color, color, width);
        }

        private static void drawRoundedOutline(GuiGraphics graphics, int left, int top, int right, int bottom, int radius, int color) {
            fillRoundedRect(graphics, left, top, right, top + 1, radius, color);
            fillRoundedRect(graphics, left, bottom - 1, right, bottom, radius, color);
            fillRoundedRect(graphics, left, top, left + 1, bottom, radius, color);
            fillRoundedRect(graphics, right - 1, top, right, bottom, radius, color);
        }

        private static void fillRoundedRect(GuiGraphics graphics, int left, int top, int right, int bottom, int radius, int color) {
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
            graphics.fill(left + 1, top + 1, left + r, top + r, color);
            graphics.fill(right - r, top + 1, right - 1, top + r, color);
            graphics.fill(left + 1, bottom - r, left + r, bottom - 1, color);
            graphics.fill(right - r, bottom - r, right - 1, bottom - 1, color);
        }

        private static float cubicBezier(float t, float p0, float c0, float c1, float p1) {
            float inv = 1.0F - t;
            return inv * inv * inv * p0
                    + 3.0F * inv * inv * t * c0
                    + 3.0F * inv * t * t * c1
                    + t * t * t * p1;
        }

        private static void drawDisc(GuiGraphics graphics, int centerX, int centerY, int radius, int color) {
            int radiusSq = radius * radius;
            for (int dy = -radius; dy <= radius; dy++) {
                int dx = (int) Math.floor(Math.sqrt(radiusSq - dy * dy));
                graphics.fill(centerX - dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, color);
            }
        }

        private static void drawRing(GuiGraphics graphics, int centerX, int centerY, int radius, int thickness, int color) {
            drawCircleLine(graphics, centerX, centerY, radius, thickness, color);
        }

        private static void drawCircleLine(GuiGraphics graphics, int centerX, int centerY, int radius, int thickness, int color) {
            List<Vector2f> points = new ArrayList<>(25);
            for (int i = 0; i <= 24; i++) {
                double angle = Math.PI * 2.0D * i / 24.0D;
                points.add(new Vector2f(
                        (float) (centerX + Math.cos(angle) * radius),
                        (float) (centerY + Math.sin(angle) * radius)));
            }
            DrawerHelper.drawLines(graphics, points, color, color, Math.max(1.0F, thickness));
        }

        private static int applyAlpha(int color, float alpha) {
            int rgb = color & 0x00FFFFFF;
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
            return (a << 24) | rgb;
        }

        private static String fallbackMessage(String message) {
            return safe(message).isBlank()
                    ? translated(Component.translatable("manosabamagic.hiro.timeline.panel.unnamed"))
                    : message;
        }

        private record Anchor(
                String id,
                String parentId,
                int lane,
                float centerX,
                float centerY,
                float rowTop,
                float rowLeft) {
        }

        private record LayoutModel(
                List<RowVisual> rows,
                Map<String, Anchor> anchors,
                int graphWidth,
                float laneStep,
                int maxLane,
                int contentHeight) {
            private static LayoutModel empty() {
                return new LayoutModel(List.of(), Map.of(), BASE_GRAPH_WIDTH, LANE_GAP, 0, 1);
            }

            private RowVisual rowById(String id) {
                for (RowVisual row : this.rows) {
                    if (row.id().equals(id)) {
                        return row;
                    }
                }
                return null;
            }
        }

        private record RowVisual(
                String id,
                String parentId,
                String message,
                String meta,
                boolean preview,
                boolean focused,
                boolean current,
                boolean target) {
            private static RowVisual preview(String id, String parentId, String message, String meta, boolean focused) {
                return new RowVisual(id, parentId, message, meta, true, focused, false, false);
            }

            private static RowVisual snapshot(
                    String id,
                    String parentId,
                    String message,
                    String meta,
                    boolean focused,
                    boolean current,
                    boolean target) {
                return new RowVisual(id, parentId, message, meta, false, focused, current, target);
            }
        }
    }

    private static String formatInstant(long createdAtMillis) {
        if (createdAtMillis <= 0) {
            return "--:--:--";
        }
        return TimelineGraphElement.ROW_TIME.format(Instant.ofEpochMilli(createdAtMillis));
    }

    private record TimelineNodeState(String id, String parentId, String message, long createdAtMillis) {
        private static TimelineNodeState of(HiroTimelineNode node) {
            return new TimelineNodeState(
                    safe(node.id()),
                    safe(node.parentId()),
                    safe(node.message()),
                    node.createdAtMillis());
        }
    }

    private record TimelineViewState(
            List<TimelineNodeState> nodes,
            Map<String, TimelineNodeState> byId,
            String currentId,
            String rollbackId,
            String focusedId,
            String editingId,
            String nextMessage,
            String statusMessage,
            boolean canRewindAny,
            boolean mockMode,
            Set<String> currentSet) {
        private static TimelineViewState empty() {
            return new TimelineViewState(List.of(), Map.of(), "", "", NEXT_PREVIEW_ID, "", "", "", false, false,
                    Set.of());
        }

        private TimelineNodeState nodeById(String id) {
            return this.byId.get(id);
        }
    }
}
