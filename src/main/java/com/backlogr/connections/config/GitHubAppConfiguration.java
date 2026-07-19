package com.backlogr.connections.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "backlogr.github-app")
public interface GitHubAppConfiguration {
    String appId();
    String slug();
    String clientId();
    String clientSecret();
    String privateKey();
    String webhookSecret();
    @WithDefault("https://github.com") String webUrl();
    @WithDefault("2026-03-10") String apiVersion();
}
