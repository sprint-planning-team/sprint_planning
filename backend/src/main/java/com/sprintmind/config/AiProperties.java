package com.sprintmind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    private String provider = "gemini";
    private double bufferPercentage = 15.0;
    private ProviderConfig gemini = new ProviderConfig();
    private ProviderConfig openai = new ProviderConfig();

    public static class ProviderConfig {
        private String apiKey = "";
        private String model = "";
        private String baseUrl = "";

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public double getBufferPercentage() { return bufferPercentage; }
    public void setBufferPercentage(double bufferPercentage) { this.bufferPercentage = bufferPercentage; }
    public ProviderConfig getGemini() { return gemini; }
    public void setGemini(ProviderConfig gemini) { this.gemini = gemini; }
    public ProviderConfig getOpenai() { return openai; }
    public void setOpenai(ProviderConfig openai) { this.openai = openai; }
}
