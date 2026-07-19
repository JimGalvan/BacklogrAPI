package com.backlogr.connections.providers.github;

public class GitHubProviderException extends RuntimeException {
    private final int status;
    public GitHubProviderException(int status, String message) {
        super(message);
        this.status = status;
    }
    public int status() { return status; }
}
