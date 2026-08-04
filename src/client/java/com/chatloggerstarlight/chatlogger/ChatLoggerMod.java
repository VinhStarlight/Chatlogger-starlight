package com.chatloggerstarlight.chatlogger;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class ChatLoggerMod implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger(ChatLoggerMod.class);

    private static final DateTimeFormatter TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter FILE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    // Keep the writer open for the whole session
    private static BufferedWriter writer;

    // Remember when the current session started
    private static LocalDateTime sessionStart;

    private static String timestamp() {
        return LocalDateTime.now().format(TIMESTAMP_FMT);
    }

    private static String formatDuration(Duration duration) {
        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();

        StringBuilder result = new StringBuilder();

        if  (hours > 0) {
            result.append(hours).append("h ");
        }
        if  (minutes > 0) {
            result.append(minutes).append("m ");
        }
        if   (seconds > 0 || result.isEmpty()) {
            result.append(seconds).append("s");
        }

        return result.toString().trim() ;
    }

    private static void openLogFile() {

        Minecraft mc = Minecraft.getInstance();

        File gameDir = mc.gameDirectory;
        ServerData serverData = mc.getCurrentServer();

        String serverFolder;

        if (serverData != null) {
            serverFolder = serverData.ip.replaceAll("[^a-zA-Z0-9._\\-]", "_");
        } else {
            serverFolder = "singleplayer";
        }

        File logDir = new File(gameDir, "chat_logs" + File.separator + serverFolder);

        if (!logDir.exists() && !logDir.mkdirs()) {
            LOGGER.error("[ChatLogger] Could not create log directory: {}", logDir.getAbsolutePath());
            return;
        }

        String sessionName = LocalDateTime.now().format(FILE_FMT);
        File logFile = new File(logDir, "chat_" + sessionName + ".txt");

        try {
            writer = new BufferedWriter(new FileWriter(logFile, true));
            sessionStart = LocalDateTime.now();

            LOGGER.info("[ChatLogger] Logging to: {}", logFile.getAbsolutePath());

        } catch (IOException e) {
            LOGGER.error("[ChatLogger] Could not open log file.", e);
        }
    }

    private static void closeLogFile() {

        if (writer == null) {
            return;
        }

        try {
            String username = Minecraft.getInstance().getUser().getName();

            writer.write(String.format(
                    "[%s] [SESSION] %s left the server%n",
                    timestamp(),
                    username
            ));

            if (sessionStart != null) {
                Duration duration = Duration.between(sessionStart, LocalDateTime.now());

                writer.write(String.format(
                        "[%s] [SESSION] Session duration: %s%n",
                        timestamp(),
                        formatDuration(duration)
                ));
            }

            writer.write("=".repeat(50));
            writer.newLine();

            writer.close();

        } catch (IOException e) {
            LOGGER.error("[ChatLogger] Could not close log file.", e);
        } finally {
            writer = null;
            sessionStart = null;
        }
    }

    @Override
    public void onInitializeClient() {

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                openLogFile());

        ClientReceiveMessageEvents.CHAT.register(
                (message, signedMessage, sender, params, receptionTimestamp) ->
                        logMessage("CHAT", message)
        );

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                logMessage("SYSTEM", message);
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                closeLogFile());
    }

    private static synchronized void logMessage(String type, Component message) {

        if (writer == null) {
            return;
        }

        try {
            String plain = message.getString();

            writer.write(String.format(
                    "[%s] [%s] %s%n",
                    timestamp(),
                    type,
                    plain
            ));

            writer.flush();

        } catch (IOException e) {
            LOGGER.error("[ChatLogger] Could not write to log file.", e);
        }
    }
}