package io.openclaw.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration for messaging channel adapters.
 */
public class ChannelConfig {

    private TelegramConfig telegram = new TelegramConfig();
    private WebChatConfig webchat = new WebChatConfig();

    public TelegramConfig getTelegram() { return telegram; }
    public void setTelegram(TelegramConfig telegram) { this.telegram = telegram; }

    public WebChatConfig getWebchat() { return webchat; }
    public void setWebchat(WebChatConfig webchat) { this.webchat = webchat; }

    /** Telegram Bot API channel configuration. */
    public static class TelegramConfig {
        private boolean enabled = false;

        /** Bot token from @BotFather. Overridden by TELEGRAM_BOT_TOKEN env var. */
        private String botToken = "";

        /** Peer IDs (user / chat IDs) allowed to send DMs. Empty = controlled by dmPolicy. */
        private List<String> allowlist = new ArrayList<>();

        /** DM access policy: pairing | allowlist | open | disabled */
        private String dmPolicy = "pairing";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getBotToken() { return botToken; }
        public void setBotToken(String botToken) { this.botToken = botToken; }

        public List<String> getAllowlist() { return allowlist; }
        public void setAllowlist(List<String> allowlist) { this.allowlist = allowlist; }

        public String getDmPolicy() { return dmPolicy; }
        public void setDmPolicy(String dmPolicy) { this.dmPolicy = dmPolicy; }
    }

    /** Built-in WebChat channel configuration. */
    public static class WebChatConfig {
        private boolean enabled = false;
        private int port = 8080;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public int getPort() { return port; }
        public void setPort(int port) { this.port = port; }
    }
}
