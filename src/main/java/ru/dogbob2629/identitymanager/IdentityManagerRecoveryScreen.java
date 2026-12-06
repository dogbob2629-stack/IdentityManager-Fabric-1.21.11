package ru.dogbob2629.identitymanager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * Best-effort crash diagnostics and safe fallback for Identity Manager screens.
 * It deliberately does not swallow fatal Minecraft errors or alter world saves.
 */
public final class IdentityManagerRecoveryScreen extends Screen {
    private final Screen parent;
    private final String details;

    public IdentityManagerRecoveryScreen(Screen parent, Throwable error) {
        super(Text.literal("Identity Manager — восстановление"));
        this.parent = parent;
        this.details = error == null ? "Неизвестная ошибка" :
                error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage());
        CrashRecovery.write(client == null ? null : client.runDirectory.toPath(),
                "Ошибка интерфейса мода. Открыт безопасный экран.", error);
    }

    @Override
    protected void init() {
        int cx = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Вернуться в игру"), b ->
                MinecraftClient.getInstance().setScreen(null))
                .dimensions(cx - 100, height / 2 + 28, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Повторить открытие меню"), b -> {
            try {
                MinecraftClient.getInstance().setScreen(parent);
            } catch (Throwable error) {
                CrashRecovery.write(MinecraftClient.getInstance().runDirectory.toPath(),
                        "Повторное открытие меню завершилось ошибкой.", error);
            }
        }).dimensions(cx - 100, height / 2 + 52, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        try {
            renderBackground(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer,
                    "Обнаружена ошибка интерфейса", width / 2, height / 2 - 35, 0xFFFF55);
            context.drawCenteredTextWithShadow(textRenderer,
                    details.length() > 90 ? details.substring(0, 87) + "..." : details,
                    width / 2, height / 2 - 15, 0xFFFFFF);
            context.drawCenteredTextWithShadow(textRenderer,
                    "Отчёт: .minecraft/identitymanager-error.log",
                    width / 2, height / 2 + 5, 0xAAAAAA);
            super.render(context, mouseX, mouseY, delta);
        } catch (Throwable ignored) {
            // Keep the fallback screen minimal; do not recurse into another screen.
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    public static final class CrashRecovery {
        private CrashRecovery() {}

        public static synchronized void write(Path gameDir, String message, Throwable error) {
            if (gameDir == null) return;
            try {
                Path report = gameDir.resolve("identitymanager-error.log");
                StringBuilder out = new StringBuilder("\n[")
                        .append(Instant.now()).append("] ").append(message).append('\n');
                if (error != null) {
                    out.append(error).append('\n');
                    for (StackTraceElement line : error.getStackTrace()) {
                        out.append("  at ").append(line).append('\n');
                    }
                    Throwable cause = error.getCause();
                    if (cause != null) out.append("Причина: ").append(cause).append('\n');
                }
                Files.writeString(report, out.toString(),
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (Throwable ignored) {
                // Diagnostics must never cause another crash.
            }
        }
    }
}
