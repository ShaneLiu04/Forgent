package com.simon.agentcraft.plugin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginManagerSecurityTest {

    @TempDir
    Path tempDir;

    private PluginManager manager(String allowList) {
        PluginManager manager = new PluginManager(new PluginRegistry());
        ReflectionTestUtils.setField(manager, "pluginDirectory", tempDir.toString());
        ReflectionTestUtils.setField(manager, "maxSizeMb", 1L);
        ReflectionTestUtils.setField(manager, "allowedSha256", allowList);
        return manager;
    }

    private static byte[] fakeJar() {
        return new byte[]{0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4};
    }

    @Test
    void rejectsEverythingWhenAllowListEmpty() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "../../evil.jar", "application/java-archive", fakeJar());
        assertThrows(SecurityException.class, () -> manager("").installUploadedJar(file));
        try (var files = Files.list(tempDir)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void rejectsNonJarContent() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jar", "application/java-archive", "<?php".getBytes());
        assertThrows(IllegalArgumentException.class, () -> manager("").installUploadedJar(file));
    }

    @Test
    void allowListedDigestIsWrittenUnderContentAddressedName() {
        byte[] jar = fakeJar();
        String digest = PluginManager.sha256Hex(jar);
        MockMultipartFile file = new MockMultipartFile("file", "../../evil.jar", "application/java-archive", jar);

        // 伪造 jar 无法真正加载，但必须先通过白名单并落盘到 <sha256>.jar，而不是使用原始文件名
        assertThrows(RuntimeException.class, () -> manager(" " + digest.toUpperCase() + " ").installUploadedJar(file));
        assertTrue(Files.exists(tempDir.resolve(digest + ".jar")));
        assertFalse(Files.exists(tempDir.resolve("evil.jar")));
    }
}
