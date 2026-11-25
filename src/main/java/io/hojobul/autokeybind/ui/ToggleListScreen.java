package io.hojobul.autokeybind.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A scrollable list of buttons and non-interactive text lines, shared by the list-style screens. */
abstract class ToggleListScreen extends Screen {
    /** A small button at the right end of a row. */
    protected record Extra(Supplier<Component> label, int width, Runnable onPress) {}

    /** An item with a null {@code onPress} is a text line (heading or note), not a button. */
    protected record Item(Supplier<Component> label, Runnable onPress, List<Extra> extras, int color) {
        Item(Supplier<Component> label, Runnable onPress) {
            this(label, onPress, List.of(), UiText.YELLOW);
        }

        static Item heading(Component text) { return new Item(() -> text, null, List.of(), UiText.YELLOW); }

        static Item note(Component text) { return new Item(() -> text, null, List.of(), UiText.GRAY); }

        Item withExtras(Extra... more) { return new Item(label, onPress, List.of(more), color); }
    }

    private static final int EXTRA_GAP = 4;

    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private ItemList list;

    protected ToggleListScreen(Screen parent, Component title) {
        super(title);
        this.parent = parent;
    }

    protected abstract List<Item> items();

    protected abstract Component emptyHint();

    protected abstract void addFooterButtons(LinearLayout row);

    protected int rowWidth() { return 400; }

    @Override
    protected void init() {
        this.layout.addTitleHeader(this.title, this.font);
        this.list = this.layout.addToContents(new ItemList());
        this.fillList();

        LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(4));
        this.addFooterButtons(footer);
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(100).build());

        this.layout.visitWidgets(w -> this.addRenderableWidget(w));
        this.repositionElements();
    }

    /** Rebuilds the rows from {@link #items()} (after something structural changed). */
    protected void fillList() {
        List<Entry> entries = new ArrayList<>();
        for (Item item : this.items()) entries.add(new Entry(item));
        this.list.replaceEntries(entries);
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        this.list.updateSize(this.width, this.layout);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        if (this.list.children().isEmpty()) {
            graphics.centeredText(this.font, this.emptyHint(), this.width / 2, this.layout.getHeaderHeight() + 20, UiText.GRAY);
        }
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    private final class ItemList extends ContainerObjectSelectionList<Entry> {
        ItemList() {
            super(ToggleListScreen.this.minecraft, ToggleListScreen.this.width,
                    ToggleListScreen.this.layout.getContentHeight(), ToggleListScreen.this.layout.getHeaderHeight(), 24);
        }

        @Override
        public int getRowWidth() {
            return Math.min(ToggleListScreen.this.width - 30, ToggleListScreen.this.rowWidth());
        }
    }

    private final class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        private final Item item;
        private final Button button;
        private final List<Button> extraButtons = new ArrayList<>();

        Entry(Item item) {
            this.item = item;
            this.button = item.onPress() == null ? null
                    : Button.builder(item.label().get(), b -> item.onPress().run()).bounds(0, 0, 100, 20).build();
            if (this.button != null) {
                for (Extra extra : item.extras()) {
                    this.extraButtons.add(Button.builder(extra.label().get(), b -> extra.onPress().run())
                            .bounds(0, 0, extra.width(), 20).build());
                }
            }
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            if (this.button == null) {
                graphics.text(ToggleListScreen.this.font,
                        UiText.fit(ToggleListScreen.this.font, this.item.label().get().getString(), this.getContentWidth()),
                        this.getContentX(), this.getContentYMiddle() - 4, this.item.color());
                return;
            }
            int extrasWidth = 0;
            for (Extra extra : this.item.extras()) extrasWidth += extra.width() + EXTRA_GAP;

            this.button.setMessage(this.item.label().get());
            this.button.setWidth(this.getContentWidth() - extrasWidth);
            this.button.setPosition(this.getContentX(), this.getContentY());
            this.button.extractRenderState(graphics, mouseX, mouseY, a);

            int px = this.getContentX() + this.getContentWidth() - extrasWidth;
            for (int i = 0; i < this.extraButtons.size(); i++) {
                Extra extra = this.item.extras().get(i);
                Button b = this.extraButtons.get(i);
                px += EXTRA_GAP;
                b.setMessage(extra.label().get());
                b.setPosition(px, this.getContentY());
                b.extractRenderState(graphics, mouseX, mouseY, a);
                px += extra.width();
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.allButtons();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.allButtons();
        }

        private List<Button> allButtons() {
            if (this.button == null) return List.of();
            List<Button> all = new ArrayList<>();
            all.add(this.button);
            all.addAll(this.extraButtons);
            return all;
        }
    }
}
