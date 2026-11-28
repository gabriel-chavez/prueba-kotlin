package com.emizor.univida.imprime;

import android.content.Context;
import android.os.Build;

import com.emizor.univida.utils.AidlUtil;
import com.pax.neptunelite.api.NeptuneLiteUser;

import java.util.Locale;

/**
 * Determina si el equipo actual tiene una impresora integrada de POS
 * (Sunmi vía AIDL, PAX vía Neptune u otra que exponga AIDL).
 */
public final class ImpresoraIntegrada {

    private static boolean cachePositivo = false;

    private ImpresoraIntegrada() {
    }

    public static boolean disponible(Context context) {
        if (cachePositivo) {
            return true;
        }

        try {
            if (AidlUtil.getInstance().isConnect()) {
                cachePositivo = true;
                return true;
            }
        } catch (Throwable ignored) {
        }

        String marca = (Build.MANUFACTURER + " " + Build.BRAND + " " + Build.MODEL)
                .toLowerCase(Locale.US);

        if (marca.contains("sunmi") || marca.contains("pax")) {
            cachePositivo = true;
            return true;
        }

        try {
            if (NeptuneLiteUser.getInstance().getDal(context.getApplicationContext()) != null) {
                cachePositivo = true;
                return true;
            }
        } catch (Throwable ignored) {
        }

        return false;
    }
}
