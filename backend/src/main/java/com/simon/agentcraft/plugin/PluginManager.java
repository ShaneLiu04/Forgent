package com.simon.agentcraft.plugin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 插件管理器
 * <p>支持 SPI 自动发现与动态 JAR 热加载/热卸载，每个插件独立 ClassLoader。</p>
 *
 * <p>独立 ClassLoader 不是沙箱：插件代码与后端拥有同等权限。因此上传入口只接受
 * SHA-256 位于 {@code agentcraft.plugin.allowed-sha256} 白名单中的 JAR，白名单为空时拒绝一切上传。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.plugin", name = "enabled", havingValue = "true")
public class PluginManager {

    private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};

    private final PluginRegistry pluginRegistry;

    @Value("${agentcraft.plugin.directory:plugins}")
    private String pluginDirectory;

    @Value("${agentcraft.plugin.load-on-startup:false}")
    private boolean loadOnStartup;

    @Value("${agentcraft.plugin.max-size-mb:20}")
    private long maxSizeMb;

    @Value("${agentcraft.plugin.allowed-sha256:}")
    private String allowedSha256;

    /**
     * 校验并安装上传的插件 JAR。
     *
     * @return 加载的插件名称
     */
    public String installUploadedJar(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("插件文件为空");
        }
        if (file.getSize() > maxSizeMb * 1024 * 1024) {
            throw new IllegalArgumentException("插件文件超过 " + maxSizeMb + "MB");
        }
        byte[] bytes = file.getBytes();
        if (bytes.length < ZIP_MAGIC.length || !Arrays.equals(Arrays.copyOf(bytes, ZIP_MAGIC.length), ZIP_MAGIC)) {
            throw new IllegalArgumentException("插件文件不是合法的 JAR");
        }
        String digest = sha256Hex(bytes);
        if (!allowedDigests().contains(digest)) {
            log.warn("[PluginManager] 拒绝未在白名单中的插件: sha256={}", digest);
            throw new SecurityException("插件 SHA-256 不在白名单中: " + digest);
        }

        Path dir = Paths.get(pluginDirectory).toAbsolutePath().normalize();
        Files.createDirectories(dir);
        Path target = dir.resolve(digest + ".jar").normalize();
        if (!target.startsWith(dir)) {
            throw new SecurityException("非法的插件路径");
        }
        Files.write(target, bytes);
        return loadPlugin(target.toString());
    }

    Set<String> allowedDigests() {
        if (allowedSha256 == null || allowedSha256.isBlank()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (String item : allowedSha256.split(",")) {
            String v = item.trim().toLowerCase(Locale.ROOT);
            if (!v.isEmpty()) {
                result.add(v);
            }
        }
        return result;
    }

    static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @PostConstruct
    public void init() {
        if (loadOnStartup) {
            log.info("[PluginManager] 启动时加载 SPI 插件");
            loadSpiPlugins();
        } else {
            log.info("[PluginManager] 插件系统已启用，loadOnStartup=false，暂不加载插件");
        }
    }

    /**
     * 加载 SPI 插件（Classpath 中通过 META-INF/services 注册）
     */
    public void loadSpiPlugins() {
        ServiceLoader<PluginInterface> loader = ServiceLoader.load(PluginInterface.class);
        for (PluginInterface plugin : loader) {
            try {
                registerPlugin(plugin, null, plugin.getClass().getClassLoader());
            } catch (Exception e) {
                log.error("[PluginManager] SPI 插件加载失败: name={}, error={}", plugin.getName(), e.getMessage());
            }
        }
    }

    /**
     * 动态加载 JAR 插件
     *
     * @param jarPath JAR 文件绝对路径
     * @return 加载的插件名称
     */
    public String loadPlugin(String jarPath) {
        File jarFile = new File(jarPath);
        if (!jarFile.exists()) {
            throw new IllegalArgumentException("插件 JAR 不存在: " + jarPath);
        }

        URLClassLoader classLoader = null;
        try {
            classLoader = new URLClassLoader(
                    new URL[]{jarFile.toURI().toURL()},
                    PluginManager.class.getClassLoader());

            // 读取 META-INF/services/com.simon.agentcraft.plugin.PluginInterface
            ServiceLoader<PluginInterface> loader = ServiceLoader.load(PluginInterface.class, classLoader);
            for (PluginInterface plugin : loader) {
                registerPlugin(plugin, jarPath, classLoader);
                return plugin.getName();
            }

            // 如果没有 SPI 注册，扫描 JAR 中的实现类；只加载不初始化，避免静态块在类型判断前执行
            try (JarFile jar = new JarFile(jarFile)) {
                for (JarEntry entry : jar.stream().toList()) {
                    if (entry.getName().endsWith(".class") && !entry.getName().contains("$")) {
                        String className = entry.getName().replace('/', '.').replace(".class", "");
                        try {
                            Class<?> clazz = Class.forName(className, false, classLoader);
                            if (PluginInterface.class.isAssignableFrom(clazz) && !clazz.isInterface()) {
                                PluginInterface plugin = (PluginInterface) clazz.getDeclaredConstructor().newInstance();
                                registerPlugin(plugin, jarPath, classLoader);
                                return plugin.getName();
                            }
                        } catch (ReflectiveOperationException | LinkageError e) {
                            log.debug("[PluginManager] 类扫描跳过: {}", className);
                        }
                    }
                }
            }
        } catch (Exception e) {
            closeQuietly(classLoader);
            throw new RuntimeException("插件加载失败: " + jarFile.getName(), e);
        }
        closeQuietly(classLoader);
        throw new IllegalArgumentException("JAR 中未找到有效的 PluginInterface 实现: " + jarFile.getName());
    }

    private static void closeQuietly(URLClassLoader classLoader) {
        if (classLoader == null) {
            return;
        }
        try {
            classLoader.close();
        } catch (IOException e) {
            log.debug("[PluginManager] 关闭 ClassLoader 失败: {}", e.getMessage());
        }
    }

    /**
     * 卸载插件
     *
     * @param pluginName 插件名称
     */
    public void unloadPlugin(String pluginName) {
        PluginMetadata meta = pluginRegistry.getMetadata(pluginName);
        if (meta == null) {
            throw new IllegalArgumentException("插件不存在: " + pluginName);
        }
        pluginRegistry.unregister(pluginName);
        log.info("[PluginManager] 卸载插件: name={}", pluginName);
    }

    /**
     * 列出所有插件
     */
    public java.util.List<PluginMetadata> listPlugins() {
        return pluginRegistry.listAll();
    }

    /**
     * 执行插件
     *
     * @param name    插件名称
     * @param context 执行上下文
     * @return 执行结果
     */
    public Object executePlugin(String name, Map<String, Object> context) {
        PluginInterface plugin = pluginRegistry.getInstance(name);
        if (plugin == null) {
            throw new IllegalArgumentException("插件未加载: " + name);
        }
        try {
            pluginRegistry.updateStatus(name, PluginStatus.RUNNING);
            Object result = plugin.execute(context);
            pluginRegistry.recordExecute(name, true);
            pluginRegistry.updateStatus(name, PluginStatus.LOADED);
            return result;
        } catch (Exception e) {
            pluginRegistry.recordExecute(name, false);
            PluginMetadata meta = pluginRegistry.getMetadata(name);
            if (meta != null) {
                meta.setErrorMessage(e.getMessage());
                meta.setStatus(PluginStatus.ERROR);
            }
            throw new RuntimeException("插件执行失败: " + name, e);
        }
    }

    /**
     * 重启插件
     */
    public void restartPlugin(String pluginName) {
        PluginMetadata meta = pluginRegistry.getMetadata(pluginName);
        if (meta == null || meta.getJarPath() == null) {
            throw new IllegalArgumentException("插件不存在或非 JAR 插件: " + pluginName);
        }
        String jarPath = meta.getJarPath();
        pluginRegistry.updateStatus(pluginName, PluginStatus.RESTARTING);
        try {
            unloadPlugin(pluginName);
            loadPlugin(jarPath);
            log.info("[PluginManager] 插件重启成功: name={}", pluginName);
        } catch (Exception e) {
            log.error("[PluginManager] 插件重启失败: name={}, error={}", pluginName, e.getMessage());
            throw new RuntimeException("插件重启失败", e);
        }
    }

    private void registerPlugin(PluginInterface plugin, String jarPath, ClassLoader classLoader) throws Exception {
        String name = plugin.getName();
        if (pluginRegistry.contains(name)) {
            throw new IllegalStateException("插件名称已存在: " + name);
        }

        plugin.initialize();

        PluginMetadata meta = new PluginMetadata();
        meta.setName(name);
        meta.setVersion(plugin.getVersion());
        meta.setType(plugin.getType());
        meta.setStatus(PluginStatus.LOADED);
        meta.setJarPath(jarPath);
        meta.setClassLoader(classLoader);
        meta.setLoadTime(java.time.LocalDateTime.now());
        meta.setExecuteCount(0);
        meta.setErrorCount(0);

        pluginRegistry.register(meta, plugin);
        log.info("[PluginManager] 插件加载成功: name={}, version={}, type={}, jarPath={}",
                name, plugin.getVersion(), plugin.getType(), jarPath);
    }
}
