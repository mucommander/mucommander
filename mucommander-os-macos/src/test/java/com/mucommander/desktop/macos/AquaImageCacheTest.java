/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package com.mucommander.desktop.macos;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Proxy;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.swing.SwingUtilities;

import org.slf4j.LoggerFactory;
import org.testng.SkipException;
import org.testng.annotations.Test;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mucommander.commons.runtime.OsFamily;

public class AquaImageCacheTest {
    @Test
    public void clearsActualJdkImageCache() throws Exception {
        if (!OsFamily.MAC_OS.isCurrent()) {
            throw new SkipException("Aqua image cache is used on macOS");
        }
        SwingUtilities.invokeAndWait(() -> {
            try {
                Class<?> cacheClass = Class.forName("sun.awt.image.ImageCache");
                Class<?> keyClass = Class.forName("sun.awt.image.ImageCache$PixelsKey");
                Object cache = cacheClass.getMethod("getInstance").invoke(null);
                Object key = Proxy.newProxyInstance(keyClass.getClassLoader(), new Class<?>[] { keyClass },
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "getPixelCount": return 1;
                                case "hashCode": return System.identityHashCode(proxy);
                                case "equals": return proxy == args[0];
                                default: throw new UnsupportedOperationException(method.getName());
                            }
                        });
                Image image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
                cacheClass.getMethod("setImage", keyClass, Image.class).invoke(cache, key, image);
                assertSame(cacheClass.getMethod("getImage", keyClass).invoke(cache, key), image);
                AquaImageCache.flush();
                assertNull(cacheClass.getMethod("getImage", keyClass).invoke(cache, key));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    public void missingCacheIsLoggedWithoutThrowing() {
        Logger logger = (Logger) LoggerFactory.getLogger(AquaImageCache.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            AquaImageCache.flush("missing.AquaImageCache");
            AquaImageCache.flush(FailingCache.class.getName());
            assertEquals(appender.list.size(), 2);
            assertEquals(appender.list.get(0).getLevel(), Level.WARN);
            assertTrue(appender.list.get(0).getFormattedMessage().contains("Aqua image cache"));
            assertEquals(appender.list.get(1).getLevel(), Level.WARN);
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    public void missingExportIsLoggedWithoutStoppingApplication() throws Exception {
        String classpath = Stream.of(AccessProbe.class, AquaImageCache.class, LoggerFactory.class,
                        Logger.class, ch.qos.logback.core.Appender.class)
                .map(type -> {
                    try {
                        return Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
                    } catch (URISyntaxException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .distinct()
                .collect(Collectors.joining(File.pathSeparator));
        ProcessBuilder builder = new ProcessBuilder(
                Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
                "-Djava.awt.headless=true", "-cp", classpath, AccessProbe.class.getName())
                .redirectErrorStream(true);
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        builder.environment().remove("JDK_JAVA_OPTIONS");
        builder.environment().remove("_JAVA_OPTIONS");
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "access probe did not exit");
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(process.exitValue(), 0, output);
            assertTrue(output.contains("WARN") && output.contains("Aqua image cache"), output);
            assertTrue(output.contains("probe completed"), output);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    public static final class FailingCache {
        public static Object getInstance() {
            throw new IllegalStateException("test failure");
        }
    }

    public static final class AccessProbe {
        public static void main(String[] args) throws Exception {
            SwingUtilities.invokeAndWait(AquaImageCache::flush);
            System.out.println("probe completed");
        }
    }
}
