package dev.spring.rpm;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Asks for the name of a new category. */
public class NameScreen extends Screen {
    private final Config config;
    private final Screen parent;

    NameScreen(Config config, Screen parent) {
        super(Component.literal(Lang.t("Новая категория")));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        EditBox name = new EditBox(font, width / 2 - 100, height / 2 - 24, 200, 20, Component.literal(Lang.t("Название")));
        name.setMaxLength(14);
        addRenderableWidget(name);
        setInitialFocus(name);
        addRenderableWidget(Button.builder(Component.literal(Lang.t("Создать")), b -> {
            String value = name.getValue().trim();
            if (value.isEmpty()) return;
            config.categories.add(value);
            config.save();
            onClose();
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
