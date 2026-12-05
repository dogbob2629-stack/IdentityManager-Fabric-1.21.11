package ru.dogbob2629.identitymanager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.UUID;

public final class IdentityManagerScreen extends Screen {
    private String status = "Готово. Выбери действие.";
    private String testUuid = "не создан";

    public IdentityManagerScreen() {
        super(Text.literal("Identity Manager"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 2 - 72;
        addDrawableChild(ButtonWidget.builder(Text.literal("Показать мой профиль"), b -> {
            var session = MinecraftClient.getInstance().getSession();
            status = "Ник: " + session.getUsername() + " | UUID: " + session.getUuidOrNull();
        }).dimensions(cx - 105, y, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Создать тестовый UUID"), b -> {
            testUuid = UUID.randomUUID().toString();
            status = "Создан отдельный тестовый UUID.";
        }).dimensions(cx - 105, y + 26, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Скопировать тестовый UUID"), b -> {
            if (!"не создан".equals(testUuid)) {
                MinecraftClient.getInstance().keyboard.setClipboard(testUuid);
                status = "Тестовый UUID скопирован.";
            } else {
                status = "Сначала создай тестовый UUID.";
            }
        }).dimensions(cx - 105, y + 52, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Как проверить бан / Geyser"), b -> {
            status = "Проверь бан в консоли сервера; для Bedrock проверь Floodgate.";
        }).dimensions(cx - 105, y + 78, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b ->
                MinecraftClient.getInstance().setScreen(null)
        ).dimensions(cx - 105, y + 108, 210, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Identity Manager", width / 2, height / 2 - 105, 0x55D6FF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height / 2 + 65, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Тестовый UUID: " + testUuid, width / 2, height / 2 + 80, 0xAAAAAA);
        context.drawCenteredTextWithShadow(textRenderer, "Мод не обходит авторизацию и не снимает серверные баны.", width / 2, height - 24, 0xFFCC66);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}