package ru.dogbob2629.identitymanager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public final class IdentityManagerCheatsScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget itemField;
    private String status = "Команды работают только при включённых читах или правах оператора.";

    public IdentityManagerCheatsScreen(Screen parent) {
        super(Text.literal("Identity Manager — Читы"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Креатив + полёт"), b ->
                runCommand("gamemode creative", "Включён творческий режим. Полёт доступен в креативе."))
                .dimensions(cx - 105, 48, 210, 22).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Режим выживания"), b ->
                runCommand("gamemode survival", "Включён режим выживания."))
                .dimensions(cx - 105, 75, 210, 22).build());

        itemField = new TextFieldWidget(textRenderer, cx - 105, 123, 210, 20, Text.literal("ID предмета"));
        itemField.setMaxLength(100);
        itemField.setText("minecraft:diamond");
        itemField.setPlaceholder(Text.literal("minecraft:diamond"));
        addDrawableChild(itemField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Получить 1 предмет"), b -> giveItem())
                .dimensions(cx - 105, 151, 210, 22).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b ->
                MinecraftClient.getInstance().setScreen(parent))
                .dimensions(cx - 105, 190, 210, 22).build());
    }

    private void runCommand(String command, String success) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getNetworkHandler() == null) {
            status = "Сначала войди в мир.";
            return;
        }
        client.getNetworkHandler().sendChatCommand(command);
        status = "Команда отправлена. Если нет прав, сервер её отклонит.";
    }

    private void giveItem() {
        String id = itemField.getText().trim().toLowerCase();
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            status = "Введи ID, например minecraft:diamond";
            return;
        }
        runCommand("give @s " + id + " 1", "Предмет выдан.");
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Читы и команды", width / 2, 20, 0x55D6FF);
        context.drawCenteredTextWithShadow(textRenderer, "Креатив включает возможность летать", width / 2, 36, 0xFFFFFF);
        context.drawTextWithShadow(textRenderer, "ID предмета:", width / 2 - 105, 109, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height - 35, 0xFFCC66);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
