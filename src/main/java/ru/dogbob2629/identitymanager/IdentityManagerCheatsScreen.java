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
    private TextFieldWidget countField;
    private String status = "Функции работают в одиночном мире с читами или при правах оператора.";

    public IdentityManagerCheatsScreen(Screen parent) {
        super(Text.literal("Identity Manager — Игровые возможности"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int left = cx - 155;
        int right = cx + 5;
        int buttonWidth = 150;

        addDrawableChild(ButtonWidget.builder(Text.literal("✦ Креатив и полёт"), b ->
                runCommand("gamemode creative", "Творческий режим включён — можно летать."))
                .dimensions(left, 58, buttonWidth, 25).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Режим выживания"), b ->
                runCommand("gamemode survival", "Режим выживания включён."))
                .dimensions(right, 58, buttonWidth, 25).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("♡ Максимальная защита"), b ->
                runCommand("effect give @s minecraft:resistance 999999 255 true",
                        "Эффект максимальной защиты включён."))
                .dimensions(left, 91, buttonWidth, 25).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("＋ Регенерация"), b ->
                runCommand("effect give @s minecraft:regeneration 999999 4 true",
                        "Усиленная регенерация включена."))
                .dimensions(right, 91, buttonWidth, 25).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Сильный удар"), b ->
                runCommand("effect give @s minecraft:strength 999999 10 true",
                        "Сила удара увеличена."))
                .dimensions(left, 124, buttonWidth, 25).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сброс усилений"), b -> {
            runCommand("effect clear @s", "Все эффекты сняты.");
        }).dimensions(right, 124, buttonWidth, 25).build());

        itemField = new TextFieldWidget(textRenderer, left, 177, 205, 20, Text.literal("ID предмета"));
        itemField.setMaxLength(100);
        itemField.setText("minecraft:diamond");
        itemField.setPlaceholder(Text.literal("minecraft:diamond"));
        addDrawableChild(itemField);

        countField = new TextFieldWidget(textRenderer, right + 110, 177, 45, 20, Text.literal("Кол-во"));
        countField.setMaxLength(3);
        countField.setText("1");
        countField.setPlaceholder(Text.literal("1"));
        addDrawableChild(countField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Получить предметы"), b -> giveItem())
                .dimensions(cx - 100, 207, 200, 25).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b ->
                MinecraftClient.getInstance().setScreen(parent))
                .dimensions(cx - 75, height - 38, 150, 22).build());
    }

    private void runCommand(String command, String success) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getNetworkHandler() == null) {
            status = "Сначала войди в мир.";
            return;
        }
        client.getNetworkHandler().sendChatCommand(command);
        status = success + " Если нет прав, сервер отклонит команду.";
    }

    private void giveItem() {
        String id = itemField.getText().trim().toLowerCase();
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            status = "Неверный ID. Пример: minecraft:diamond";
            return;
        }
        int count;
        try {
            count = Integer.parseInt(countField.getText().trim());
        } catch (NumberFormatException ex) {
            status = "Количество должно быть числом от 1 до 64.";
            return;
        }
        if (count < 1 || count > 64) {
            status = "Количество должно быть от 1 до 64.";
            return;
        }
        runCommand("give @s " + id + " " + count, "Запрос на выдачу предмета отправлен.");
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int cx = width / 2;
        context.fill(cx - 170, 12, cx + 170, height - 48, 0xD9141B2B);
        context.fill(cx - 170, 12, cx + 170, 14, 0xFF42C9FF);
        context.drawCenteredTextWithShadow(textRenderer, "IDENTITY MANAGER", cx, 22, 0xFF55DFFF);
        context.drawCenteredTextWithShadow(textRenderer, "ПАНЕЛЬ ИГРОВЫХ ВОЗМОЖНОСТЕЙ", cx, 38, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Режимы • защита • усиление • предметы", cx, 47, 0xFFB7C7DA);
        context.drawTextWithShadow(textRenderer, "ID предмета", cx - 155, 164, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "Кол-во", cx + 115, 164, 0xFFFFFFFF);
        String shown = status.length() > 100 ? status.substring(0, 97) + "..." : status;
        context.drawCenteredTextWithShadow(textRenderer, shown, cx, height - 52, 0xFFFFD479);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
