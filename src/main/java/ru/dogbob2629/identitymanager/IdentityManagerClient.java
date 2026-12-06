package ru.dogbob2629.identitymanager;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class IdentityManagerClient implements ClientModInitializer {
    private static KeyBinding openMenu;
    private static boolean opening;

    @Override
    public void onInitializeClient() {
        installCrashLogger();
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.identitymanager.open", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_O, KeyBinding.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (opening) continue;
                opening = true;
                try {
                    String issue = runPreflight(client.runDirectory.toPath());
                    if (issue != null) {
                        IdentityManagerRecoveryScreen.CrashRecovery.write(
                                client.runDirectory.toPath(), issue, null);
                        client.setScreen(new IdentityManagerRecoveryScreen(client.currentScreen,
                                new IllegalStateException(issue)));
                    } else {
                        try {
                            client.setScreen(new IdentityManagerScreen());
                        } catch (Throwable error) {
                            IdentityManagerRecoveryScreen.CrashRecovery.write(
                                    client.runDirectory.toPath(), "Не удалось открыть главное меню.", error);
                            client.setScreen(new IdentityManagerRecoveryScreen(client.currentScreen, error));
                        }
                    }
                } catch (Throwable error) {
                    IdentityManagerRecoveryScreen.CrashRecovery.write(
                            client.runDirectory.toPath(), "Ошибка при нажатии клавиши O.", error);
                    try {
                        client.setScreen(new IdentityManagerRecoveryScreen(client.currentScreen, error));
                    } catch (Throwable fallbackError) {
                        IdentityManagerRecoveryScreen.CrashRecovery.write(
                                client.runDirectory.toPath(), "Не удалось открыть экран восстановления.", fallbackError);
                        client.setScreen(null);
                    }
                } finally {
                    opening = false;
                }
            }
        });
    }

    private static void installCrashLogger() {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                Path gameDir = MinecraftClient.getInstance().runDirectory.toPath();
                IdentityManagerRecoveryScreen.CrashRecovery.write(
                        gameDir, "Необработанная ошибка потока " + thread.getName(), error);
            } catch (Throwable ignored) {
                // Logging must not replace the original crash.
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Проверяет только безопасные условия и папки самого мода. */
    private static String runPreflight(Path gameDir) throws Exception {
        if (Runtime.version().feature() < 21)
            return "Требуется Java 21 или новее.";
        if (!Files.isDirectory(gameDir))
            return "Папка Minecraft не найдена или недоступна.";

        Path configDir = gameDir.resolve("config");
        Files.createDirectories(configDir);
        if (!Files.isDirectory(configDir))
            return "Папка config недоступна.";

        Path ownDir = configDir.resolve("identitymanager");
        Files.createDirectories(ownDir);
        if (!Files.isDirectory(ownDir) || !Files.isWritable(ownDir))
            return "Нет доступа к папке настроек Identity Manager.";

        Path probe = Files.createTempFile(ownDir, "check-", ".tmp");
        Files.delete(probe);
        Class.forName("ru.dogbob2629.identitymanager.IdentityManagerScreen");
        Class.forName("ru.dogbob2629.identitymanager.IdentityManagerRecoveryScreen");
        return null;
    }
}
