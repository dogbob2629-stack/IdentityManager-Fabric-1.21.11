package ru.dogbob2629.identitymanager;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class IdentityManagerClient implements ClientModInitializer {
    private static KeyBinding openMenu;

    @Override
    public void onInitializeClient() {
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.identitymanager.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_O,
                KeyBinding.Category.MISC
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                try {
                    client.setScreen(new IdentityManagerScreen());
                } catch (Throwable error) {
                    writeCrashReport(client.runDirectory.toPath(), error);
                    try { client.setScreen(null); } catch (Throwable ignored) {}
                    System.err.println("[IdentityManager] Не удалось открыть окно. Отчёт записан.");
                }
            }
        });
    }

    private static void writeCrashReport(Path gameDir, Throwable error) {
        try {
            Path report = gameDir.resolve("identitymanager-error.log");
            StringBuilder out = new StringBuilder();
            out.append("\n[IdentityManager] ").append(java.time.Instant.now()).append("\n");
            out.append(error).append("\n");
            for (StackTraceElement line : error.getStackTrace()) out.append("  at ").append(line).append("\n");
            Files.writeString(report, out.toString(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Throwable ignored) {
            System.err.println("[IdentityManager] Не удалось сохранить отчёт: " + error);
        }
    }
}