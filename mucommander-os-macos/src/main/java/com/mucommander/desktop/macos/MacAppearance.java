/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * muCommander is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.mucommander.desktop.macos;

import java.lang.ref.Reference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.commons.runtime.OsVersion;
import com.mucommander.conf.AppearanceMode;
import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;

/**
 * Changes the appearance (light, dark, system) of the whole application while it is running, by setting
 * <code>NSApplication.appearance</code> through the Objective-C runtime.
 *
 * <p>The <code>apple.awt.application.appearance</code> system property cannot be used for that, as the JVM reads it
 * only once, when AWT is initialized.</p>
 */
final class MacAppearance {
    private static final Logger LOGGER = LoggerFactory.getLogger(MacAppearance.class);

    private static final String AQUA = "NSAppearanceNameAqua";
    private static final String DARK_AQUA = "NSAppearanceNameDarkAqua";

    /**
     * Minimal binding of the Objective-C runtime. <code>objc_msgSend</code> is not really variadic, so it is
     * bound once per signature that is needed, rather than as a varargs function.
     */
    private interface ObjC extends Library {
        Pointer objc_getClass(String name);

        Pointer sel_registerName(String name);

        Pointer objc_msgSend(Pointer receiver, Pointer selector);

        Pointer objc_msgSend(Pointer receiver, Pointer selector, Pointer arg);

        Pointer objc_msgSend(Pointer receiver, Pointer selector, String arg);

    }

    private interface MainQueueCallback extends Callback {
        void invoke(Pointer context);
    }

    private interface Dispatch extends Library {
        void dispatch_async_f(Pointer queue, Pointer context, MainQueueCallback callback);
    }

    private MacAppearance() {
    }

    /**
     * Applies the given appearance to the whole application. AppKit may only be touched from its main thread, so the
     * change is handed over to it. This method must not be called on the Swing event dispatch thread.
     *
     * @param mode the appearance to apply
     * @return <code>true</code> if the request was applied by AppKit
     */
    static boolean apply(AppearanceMode mode) {
        if (OsVersion.MAC_OS_10_14.isCurrentLower()) {
            LOGGER.warn("Changing the application appearance requires macOS 10.14 or later");
            return false;
        }
        try {
            Dispatch dispatch = Native.load("System", Dispatch.class);
            Pointer mainQueue = NativeLibrary.getInstance("System").getGlobalVariableAddress("_dispatch_main_q");
            CountDownLatch completed = new CountDownLatch(1);
            AtomicBoolean applied = new AtomicBoolean();
            MainQueueCallback callback = context -> {
                try {
                    applied.set(applyOnMainThread(mode));
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.warn("Could not change the application appearance at runtime", e);
                } finally {
                    completed.countDown();
                }
            };
            dispatch.dispatch_async_f(mainQueue, null, callback);
            // JNA callbacks must remain reachable until the queued native call has completed.
            boolean interrupted = false;
            while (true) {
                try {
                    completed.await();
                    break;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            Reference.reachabilityFence(callback);
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            return applied.get();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not change the application appearance at runtime", e);
            return false;
        }
    }

    private static boolean applyOnMainThread(AppearanceMode mode) {
        ObjC objc = Native.load("objc", ObjC.class);

        Pointer nsApp = objc.objc_msgSend(objc.objc_getClass("NSApplication"), objc.sel_registerName("sharedApplication"));
        Pointer setAppearance = objc.sel_registerName("setAppearance:");
        if (nsApp == null || objc.objc_msgSend(nsApp, objc.sel_registerName("respondsToSelector:"), setAppearance) == null) {
            LOGGER.warn("The application does not support changing its appearance");
            return false;
        }

        // A null appearance makes the application follow the system
        Pointer appearance = null;
        if (mode != AppearanceMode.SYSTEM) {
            Pointer name = objc.objc_msgSend(objc.objc_getClass("NSString"),
                    objc.sel_registerName("stringWithUTF8String:"), mode == AppearanceMode.DARK ? DARK_AQUA : AQUA);
            appearance = objc.objc_msgSend(objc.objc_getClass("NSAppearance"),
                    objc.sel_registerName("appearanceNamed:"), name);
            if (appearance == null) {
                LOGGER.warn("Could not obtain the requested application appearance");
                return false;
            }
        }

        objc.objc_msgSend(nsApp, setAppearance, appearance);
        return true;
    }
}
