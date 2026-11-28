package com.emizor.univida.imprime;

import android.content.Context;

import com.emizor.univida.excepcion.ImpresoraErrorException;

/**
 * Se usa cuando el dispositivo no tiene impresora integrada y todavía no se
 * configuró una impresora portátil. Falla con un mensaje que guía al usuario
 * a Configuración → Impresora.
 */
public class ImprimirFacturaSinConfigurar extends ImprimirFactura {

    public ImprimirFacturaSinConfigurar(Context context) {
        super(context);
    }

    @Override
    public synchronized void imprimirFactura2() throws ImpresoraErrorException {
        throw new ImpresoraErrorException(
                "No hay impresora configurada. Vaya a Configuración > Impresora y seleccione una impresora Bluetooth.");
    }
}
