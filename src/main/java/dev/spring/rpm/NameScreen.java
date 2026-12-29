package dev.spring.rpm;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Asks for a name. */
public class NameScreen extends Screen {
    private final Screen parent;
    private final String initial;
    private final Consumer<String> done;

    NameScreen(Screen parent, String title, String initial, Consumer<String> done) {
        super(Component.literal(Lang.t(title)));
        this.parent = parent;
        this.initial = initial;
        this.done = done;
    }

    @Override
    protected void init() {
        EditBox name = new EditBox(font, width / 2 - 100, height / 2 - 24, 200, 20, Component.literal(Lang.t("Название")));
        name.setMaxLength(24);
        name.setValue(initial);
        addRenderableWidget(name);
        setInitialFocus(name);
        addRenderableWidget(Button.builder(Component.literal(Lang.t("Сохранить")), b -> {
            String value = name.getValue().trim();
            if (value.isEmpty()) return;
            onClose();
            done.accept(value);
        }).bounds(width / 2 - 100, height / 2 + 4, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal(Lang.t("Назад")), b -> onClose())
                .bounds(width / 2 + 2, height / 2 + 4, 98, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
