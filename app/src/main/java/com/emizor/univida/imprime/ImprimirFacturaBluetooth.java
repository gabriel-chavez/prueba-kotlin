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
            conectarYPreparar(impresora);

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
                        "No hay contenido imprimible para la impresora portátil.");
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

    /**
     * Conecta y prepara la impresora. Si el primer envío falla (algunos equipos
     * Android cierran el enlace recién establecido), reintenta una vez antes de
     * empezar a enviar el documento.
     */
    private void conectarYPreparar(EscPosBluetooth impresora) throws IOException {
        try {
            impresora.conectar();
            impresora.despertar();
            impresora.inicializar();
        } catch (IOException ex) {
            impresora.cerrar();
            Log.w(TAG, "Reintentando conexión Bluetooth", ex);
            try {
                Thread.sleep(600);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IOException("Impresión interrumpida.", ie);
            }
            impresora.conectar();
            impresora.despertar();
            impresora.inicializar();
        }
    }
}
