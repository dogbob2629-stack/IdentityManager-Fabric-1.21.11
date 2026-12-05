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
    private static boolean checking;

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
                if (checking) return;
                checking = true;
                try {
                    // Сначала проверяем и подготавливаем окружение. Основное окно
                    // открывается только после успешного завершения всех проверок.
                    String result = runPreflight(client.runDirectory.toPath());
                    if (result == null) {
                        client.setScreen(new IdentityManagerScreen());
                        System.out.println("[IdentityManager] Проверка завершена: проблем не найдено.");
                    } else {
                        writeDiagnostic(client.runDirectory.toPath(), result, null);
                        System.err.println("[IdentityManager] Окно не открыто: " + result);
                    }
                } catch (Throwable error) {
                    writeDiagnostic(client.runDirectory.toPath(),
                            "Неожиданная ошибка во время предварительной проверки.", error);
                    System.err.println("[IdentityManager] Проверка завершилась ошибкой: " + error);
                } finally {
                    checking = false;
                }
            }
        });
    }

    /**
     * Возвращает null при успехе или описание неисправимой автоматически
     * проблемы. Исправляет только безопасные вещи, принадлежащие этому моду.
     */
    private static String runPreflight(Path gameDir) throws Exception {
        if (Runtime.version().feature() < 21) {
            return "Требуется Java 21 или новее. Установи Java 21 и выбери её в профиле Fabric.";
        }

        if (!Files.exists(gameDir)) {
            return "Папка Minecraft не найдена: " + gameDir;
        }
        if (!Files.isDirectory(gameDir)) {
            return "Путь Minecraft не является папкой: " + gameDir;
        }

        // Безопасное автоисправление: создаём каталог настроек/диагностики
        // Identity Manager, если его ещё нет.
        Path configDir = gameDir.resolve("config");
        if (!Files.exists(configDir)) {
            Files.createDirectories(configDir);
        }
        if (!Files.isDirectory(configDir)) {
            return "Путь config существует, но не является папкой.";
        }

        Path ownDir = configDir.resolve("identitymanager");
        Files.createDirectories(ownDir);
        if (!Files.isDirectory(ownDir) || !Files.isWritable(ownDir)) {
            return "Нет доступа на запись в " + ownDir;
        }

        // Проверяем реальную возможность записи и удаления файла.
        Path probe = Files.createTempFile(ownDir, "preflight-", ".tmp");
        Files.delete(probe);

        // Проверяем, что классы экрана и базовые компоненты Fabric доступны.
        Class.forName("ru.dogbob2629.identitymanager.IdentityManagerScreen");
        Class.forName("net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents");

        return null;
    }

    private static void writeDiagnostic(Path gameDir, String message, Throwable error) {
        try {
            Path report = gameDir.resolve("identitymanager-error.log");
            StringBuilder out = new StringBuilder();
            out.append("\n[IdentityManager] ").append(java.time.Instant.now()).append("\n");
            out.append(message).append("\n");
            if (error != null) {
                out.append(error).append("\n");
                for (StackTraceElement line : error.getStackTrace()) {
                    out.append("  at ").append(line).append("\n");
                }
            }
            Files.writeString(report, out.toString(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Throwable ignored) {
            System.err.println("[IdentityManager] Не удалось сохранить отчёт: " + message);
        }
    }
}
