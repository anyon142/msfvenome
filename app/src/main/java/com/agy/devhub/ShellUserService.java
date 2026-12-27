package com.agy.devhub;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Privileged Shizuku UserService running under uid=2000 (shell) or uid=0 (root).
 * Includes strict timeout & output caps to prevent Binder TransactionTooLargeException or hangs.
 */
public class ShellUserService extends IShellService.Stub {

    private static final int MAX_OUTPUT_CHARS = 384 * 1024;
    private static final long CMD_TIMEOUT_SEC = 15L;

    public ShellUserService() {
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String command) {
        if (command == null || command.trim().isEmpty()) {
            return "1\nEmpty command";
        }
        StringBuilder out = new StringBuilder();
        Process p = null;
        try {
            p = new ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (out.length() > MAX_OUTPUT_CHARS) {
                        out.append("\n[TRUNCATED]");
                        break;
                    }
                    if (out.length() > 0) out.append('\n');
                    out.append(line);
                }
            }
            boolean finished = p.waitFor(CMD_TIMEOUT_SEC, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return "124\nCommand timed out (" + CMD_TIMEOUT_SEC + "s)\n" + out;
            }
            int code = p.exitValue();
            return code + "\n" + out;
        } catch (Throwable t) {
            if (p != null) {
                try {
                    p.destroyForcibly();
                } catch (Throwable ignored) {
                }
            }
            String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            return "1\n" + msg;
        }
    }
}
