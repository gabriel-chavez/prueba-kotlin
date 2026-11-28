package com.emizor.univida.imprime;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/**
 * Guarda qué impresora debe usar la aplicación: la integrada del POS (por defecto)
 * o una impresora portátil Bluetooth en formato ESC/POS.
 */
public final class ConfiguracionImpresora {

    public static final String TIPO_POS = "pos";
    public static final String TIPO_BLUETOOTH = "bluetooth";

    private static final String KEY_TIPO = "impresora_tipo";
    private static final String KEY_MAC = "impresora_bt_mac";
    private static final String KEY_NOMBRE = "impresora_bt_nombre";
    private static final String KEY_OFFSET = "impresora_bt_offset";

    private ConfiguracionImpresora() {
    }

    private static SharedPreferences preferencias(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public static String getTipo(Context context) {
        return preferencias(context).getString(KEY_TIPO, TIPO_POS);
    }

    public static boolean esBluetooth(Context context) {
        return TIPO_BLUETOOTH.equals(getTipo(context));
    }

    public static String getMac(Context context) {
        return preferencias(context).getString(KEY_MAC, "");
    }

    public static String getNombre(Context context) {
        return preferencias(context).getString(KEY_NOMBRE, "");
    }

    /**
     * Desplazamiento horizontal en puntos para centrar la tirilla de 56 mm
     * dentro del cabezal de 72 mm de la impresora portátil.
     */
    public static int getOffset(Context context) {
        int valor = preferencias(context).getInt(KEY_OFFSET, 0);
        if (valor < 0) {
            valor = 0;
        }
        if (valor > 192) {
            valor = 192;
        }
        return valor;
    }

    public static void usarImpresoraPos(Context context) {
        preferencias(context).edit().putString(KEY_TIPO, TIPO_POS).apply();
    }

    public static void usarImpresoraBluetooth(Context context, String mac, String nombre, int offset) {
        int offsetSeguro = Math.max(0, Math.min(192, offset));
        preferenceEdit(context)
                .putString(KEY_TIPO, TIPO_BLUETOOTH)
                .putString(KEY_MAC, mac)
                .putString(KEY_NOMBRE, nombre)
                .putInt(KEY_OFFSET, offsetSeguro)
                .apply();
    }

    private static SharedPreferences.Editor preferenceEdit(Context context) {
        return preferencias(context).edit();
    }
}
