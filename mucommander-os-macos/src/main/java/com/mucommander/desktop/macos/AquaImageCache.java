/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package com.mucommander.desktop.macos;

import java.lang.reflect.InvocationTargetException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Invalidates the JDK's Aqua painter cache after a native appearance change. Its cache key does not include the
 * application appearance, so repainting alone can reuse images painted for the previous appearance.
 *
 * <p>This relies on an internal JDK class and requires java.desktop/sun.awt.image to be exported to this module.
 * The cache is associated with an AWT AppContext, so this must run on the Swing event dispatch thread.</p>
 */
final class AquaImageCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(AquaImageCache.class);
    private static final String CACHE_CLASS = "sun.awt.image.ImageCache";

    private AquaImageCache() {
    }

    static void flush() {
        flush(CACHE_CLASS);
    }

    static void flush(String className) {
        try {
            Class<?> cacheClass = Class.forName(className);
            Object cache = cacheClass.getMethod("getInstance").invoke(null);
            cacheClass.getMethod("flush").invoke(cache);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof VirtualMachineError) {
                throw (VirtualMachineError) e.getCause();
            }
            if (e.getCause() instanceof ThreadDeath) {
                throw (ThreadDeath) e.getCause();
            }
            LOGGER.warn("Could not clear the Aqua image cache after changing appearance", e);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.warn("Could not clear the Aqua image cache after changing appearance", e);
        }
    }
}
