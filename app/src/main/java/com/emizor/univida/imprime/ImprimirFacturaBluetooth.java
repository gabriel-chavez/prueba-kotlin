package com.emizor.univida.imprime;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.emizor.univida.excepcion.ImpresoraErrorException;

import java.io.IOException;

/**
 * Implementación para impresoras portátiles Bluetooth (ESC/POS).
 * <p>
 * Reutiliza la misma plantilla de 56 mm que el POS: el documento ya viene
 * armado como una secuencia de Bitmaps, solo cambia el transporte.
 */
public class ImprimirFacturaBluetooth extends ImprimirFactura {

    private static final String TAG = "IMPRIMIR_BLUETOOTH";

    private final String mac;
    private final int offset;

    public ImprimirFacturaBluetooth(Context context, String mac, int offset) {
        super(context);
        this.mac = mac;
        this.offset = offset;
    }

    @Override
    public synchronized void imprimirFactura2() throws ImpresoraErrorException {
        EscPosBluetooth impresora = new EscPosBluetooth(mac, offset);
        int imagenes = 0;

        try {
            impresora.conectar();
            impresora.despertar();
            impresora.inicializar();

            for (Object objeto : pImp) {
                if (objeto instanceof Bitmap) {
                    impresora.imprimirBitmap((Bitmap) objeto);
                    imagenes++;

                    // Sin avance ni pausa extra entre bloques: el envío ya va
                    // regulado por banda y un avance insertaría líneas en blanco.
                }
            }

            if (imagenes == 0) {
                throw new ImpresoraErrorException(
                        "La impresora portátil solo admite los documentos SOAT y SOATC.");
            }

            impresora.avanzar(3);
            Thread.sleep(1000); // espera a que el último bloque salga antes de cerrar el socket

        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ImpresoraErrorException("Impresión interrumpida.");
        } catch (IOException ex) {
            Log.e(TAG, "Error imprimiendo por Bluetooth", ex);
            throw new ImpresoraErrorException(
                    "No se pudo imprimir en la impresora Bluetooth: " + ex.getMessage());
        } finally {
            impresora.cerrar();
        }

        if (avisoListener != null) {
            avisoListener.terminoDeImprimir();
        }
    }
}
