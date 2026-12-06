package ru.dogbob2629.identitymanager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class IdentityManagerScreen extends Screen {
    private String status = "Готово. Укажи адрес сервера и выбери действие.";
    private String testUuid = "не создан";
    private TextFieldWidget serverField;
    private TextFieldWidget nicknameField;

    public IdentityManagerScreen() {
        super(Text.literal("Identity Manager"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int buttonX = cx - 105;

        serverField = new TextFieldWidget(textRenderer, cx - 110, 39, 220, 20, Text.literal("Адрес сервера"));
        serverField.setMaxLength(255);
        serverField.setPlaceholder(Text.literal("example.org:25565"));
        addDrawableChild(serverField);

        nicknameField = new TextFieldWidget(textRenderer, cx - 110, 70, 220, 20, Text.literal("Тестовый ник"));
        nicknameField.setMaxLength(16);
        nicknameField.setText("Player_Test");
        addDrawableChild(nicknameField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Показать мой профиль"), b -> showProfile())
                .dimensions(buttonX, 99, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Создать тестовый UUID"), b -> {
            testUuid = UUID.randomUUID().toString();
            status = "Создан отдельный тестовый UUID. Аккаунт не изменён.";
        }).dimensions(buttonX, 123, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Скопировать тестовый UUID"), b -> {
            if (!"не создан".equals(testUuid)) {
                MinecraftClient.getInstance().keyboard.setClipboard(testUuid);
                status = "Тестовый UUID скопирован.";
            } else {
                status = "Сначала создай тестовый UUID.";
            }
        }).dimensions(buttonX, 147, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Скопировать тестовый ник"), b -> copyTestNickname())
                .dimensions(buttonX, 171, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Проверить доступность сервера"), b -> checkServer())
                .dimensions(buttonX, 195, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Скопировать запрос на разбан"), b -> copyAppeal())
                .dimensions(buttonX, 219, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Читы: предметы / креатив / полёт"), b ->
                MinecraftClient.getInstance().setScreen(new IdentityManagerCheatsScreen(this))
        ).dimensions(buttonX, 243, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b ->
                MinecraftClient.getInstance().setScreen(null)
        ).dimensions(buttonX, 269, 210, 20).build());
    }

    private void showProfile() {
        var session = MinecraftClient.getInstance().getSession();
        status = "Профиль: " + session.getUsername() + " | UUID: " + session.getUuidOrNull();
    }

    private void copyTestNickname() {
        String nickname = nicknameField.getText().trim();
        if (!nickname.matches("[A-Za-z0-9_]{3,16}")) {
            status = "Ник должен содержать 3–16 символов: латиница, цифры или _.";
            return;
        }
        MinecraftClient.getInstance().keyboard.setClipboard(nickname);
        status = "Тестовый ник скопирован. Ник аккаунта не менялся.";
    }

    private void checkServer() {
        String input = serverField.getText().trim();
        if (input.isEmpty()) {
            status = "Сначала введи адрес сервера.";
            return;
        }

        String host = input;
        int port = 25565;
        int colon = input.lastIndexOf(':');
        if (colon > 0 && input.indexOf(':') == colon) {
            host = input.substring(0, colon).trim();
            try {
                port = Integer.parseInt(input.substring(colon + 1).trim());
            } catch (NumberFormatException ex) {
                status = "Неверный порт. Пример: example.org:25565";
                return;
            }
        }
        if (host.isBlank() || port < 1 || port > 65535) {
            status = "Проверь адрес и порт сервера.";
            return;
        }

        final String checkedHost = host;
        final int checkedPort = port;
        status = "Проверяю TCP-подключение к " + checkedHost + ":" + checkedPort + "...";
        CompletableFuture.supplyAsync(() -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(checkedHost, checkedPort), 3000);
                return "Порт доступен: " + checkedHost + ":" + checkedPort;
            } catch (Exception ex) {
                return "Не удалось подключиться: " + ex.getClass().getSimpleName();
            }
        }).thenAccept(result -> MinecraftClient.getInstance().execute(() -> status = result));
    }

    private void copyAppeal() {
        String username = MinecraftClient.getInstance().getSession().getUsername();
        String server = serverField.getText().trim();
        String appeal = "Здравствуйте! Прошу проверить блокировку моего аккаунта.\n"
                + "Ник: " + username + "\n"
                + "Сервер: " + (server.isBlank() ? "не указан" : server) + "\n"
                + "Я хотел(а) бы узнать причину блокировки и возможность пересмотра решения. Спасибо.";
        MinecraftClient.getInstance().keyboard.setClipboard(appeal);
        status = "Текст обращения скопирован. Отправь его администрации сервера.";
    }

    private void showHelp() {
        status = "Бан проверяет администрация. Geyser = Java/Bedrock мост; Floodgate = Bedrock-авторизация.";
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Identity Manager", width / 2, 12, 0x55D6FF);
        context.drawTextWithShadow(textRenderer, "Адрес Java-сервера:", width / 2 - 110, 28, 0xFFFFFF);
        context.drawTextWithShadow(textRenderer, "Тестовый ник (не меняет аккаунт):", width / 2 - 110, 59, 0xFFFFFF);

        String shownStatus = status.length() > 92 ? status.substring(0, 89) + "..." : status;
        context.drawCenteredTextWithShadow(textRenderer, shownStatus, width / 2, height - 43, 0xFFFFFF);
        String shownUuid = "Тестовый UUID: " + testUuid;
        if (shownUuid.length() > 70) shownUuid = shownUuid.substring(0, 67) + "...";
        context.drawCenteredTextWithShadow(textRenderer, shownUuid, width / 2, height - 29, 0xAAAAAA);
        context.drawCenteredTextWithShadow(textRenderer,
                "Мод не меняет IP/аккаунт, не обходит авторизацию и не снимает баны.",
                width / 2, height - 15, 0xFFCC66);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
