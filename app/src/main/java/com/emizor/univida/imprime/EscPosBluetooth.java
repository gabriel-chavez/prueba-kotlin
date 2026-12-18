package com.emizor.univida.imprime;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Bitmap;
import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

/**
 * Impresión ESC/POS sobre Bluetooth SPP (RFCOMM) para impresoras portátiles
 * como la HPRT/iDPRT E3 Plus.
 *
 * La imagen se envía con el comando de mapa de bits raster GS v 0, en bandas
 * verticales, para no desbordar el buffer Bluetooth de la impresora.
 */
public class EscPosBluetooth {

    private static final String TAG = "ESCPOS_BLUETOOTH";
    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private static final int FILAS_POR_BLOQUE = 64;
    /** Pausa entre comandos raster: 64 filas se consumen en ~133 ms a 60 mm/s. */
    private static final int PAUSA_ENTRE_BANDAS_MS = 200;
    private static final int UMBRAL_NEGRO = 160;

    private final String mac;
    private final int offsetX;

    private BluetoothSocket socket;
    private OutputStream salida;

    public EscPosBluetooth(String mac, int offsetX) {
        this.mac = mac;
        this.offsetX = Math.max(0, offsetX);
    }

    public void conectar() throws IOException {
        BluetoothAdapter adaptador = BluetoothAdapter.getDefaultAdapter();

        if (adaptador == null) {
            throw new IOException("El dispositivo no tiene Bluetooth.");
        }

        boolean habilitado;
        try {
            habilitado = adaptador.isEnabled();
        } catch (SecurityException ex) {
            throw errorPermiso(ex);
        }
        if (!habilitado) {
            throw new IOException("El Bluetooth está desactivado.");
        }
        if (mac == null || mac.trim().isEmpty()) {
            throw new IOException("No hay una impresora Bluetooth configurada.");
        }

        String direccion = mac.trim().toUpperCase(Locale.US);
        if (!BluetoothAdapter.checkBluetoothAddress(direccion)) {
            throw new IOException("La dirección Bluetooth configurada no es válida: " + mac);
        }

        // Igual que el SDK de HPRT: cancelar el descubrimiento y esperar a que
        // realmente termine antes de abrir el socket RFCOMM.
        esperarFinDescubrimiento(adaptador);

        BluetoothDevice dispositivo;
        try {
            dispositivo = adaptador.getRemoteDevice(direccion);
        } catch (IllegalArgumentException ex) {
            throw new IOException("La dirección Bluetooth configurada no es válida: " + mac, ex);
        } catch (SecurityException ex) {
            throw errorPermiso(ex);
        }

        IOException ultimoError = null;

        // 1) SPP seguro por UUID.
        try {
            intentarConectar(dispositivo.createRfcommSocketToServiceRecord(SPP_UUID));
            return;
        } catch (SecurityException ex) {
            throw errorPermiso(ex);
        } catch (IOException ex) {
            ultimoError = ex;
            Log.w(TAG, "Fallo SPP seguro: " + ex.getMessage());
        }

        // 2) SPP inseguro por UUID.
        try {
            intentarConectar(dispositivo.createInsecureRfcommSocketToServiceRecord(SPP_UUID));
            return;
        } catch (SecurityException ex) {
            throw errorPermiso(ex);
        } catch (IOException ex) {
            ultimoError = ex;
            Log.w(TAG, "Fallo SPP inseguro: " + ex.getMessage());
        }

        // 3) Fallback del SDK de HPRT: abrir directamente el canal RFCOMM 1.
        //    Algunos equipos Android fallan en la búsqueda SDP del UUID aunque la
        //    impresora esté emparejada y encendida.
        BluetoothSocket socketCanal = crearSocketPorCanal(dispositivo, "createRfcommSocket");
        if (socketCanal != null) {
            try {
                intentarConectar(socketCanal);
                return;
            } catch (SecurityException ex) {
                throw errorPermiso(ex);
            } catch (IOException ex) {
                ultimoError = ex;
                Log.w(TAG, "Fallo canal RFCOMM seguro 1: " + ex.getMessage());
            }
        }

        // 4) Canal RFCOMM 1 inseguro, si el fabricante expone el método.
        socketCanal = crearSocketPorCanal(dispositivo, "createInsecureRfcommSocket");
        if (socketCanal != null) {
            try {
                intentarConectar(socketCanal);
                return;
            } catch (SecurityException ex) {
                throw errorPermiso(ex);
            } catch (IOException ex) {
                ultimoError = ex;
                Log.w(TAG, "Fallo canal RFCOMM inseguro 1: " + ex.getMessage());
            }
        }

        String detalle = ultimoError != null && ultimoError.getMessage() != null
                ? " (" + ultimoError.getMessage() + ")"
                : "";
        throw new IOException("No se pudo conectar con la impresora " + mac
                + ". Verifique que esté encendida y emparejada." + detalle, ultimoError);
    }

    private void esperarFinDescubrimiento(BluetoothAdapter adaptador) throws IOException {
        try {
            adaptador.cancelDiscovery();
            int esperas = 0;
            while (adaptador.isDiscovering() && esperas < 10) {
                Thread.sleep(300);
                adaptador.cancelDiscovery();
                esperas++;
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Conexión Bluetooth interrumpida.", ex);
        } catch (SecurityException ex) {
            throw errorPermiso(ex);
        }
    }

    private void intentarConectar(BluetoothSocket candidato) throws IOException {
        if (candidato == null) {
            throw new IOException("No se pudo crear el socket Bluetooth.");
        }
        try {
            candidato.connect();
            OutputStream flujo = candidato.getOutputStream();
            socket = candidato;
            salida = flujo;
            Log.i(TAG, "Conectado a " + mac);
        } catch (IOException ex) {
            cerrarCandidato(candidato);
            throw ex;
        } catch (RuntimeException ex) {
            cerrarCandidato(candidato);
            throw new IOException("No se pudo conectar con la impresora: " + ex.getMessage(), ex);
        }
    }

    private BluetoothSocket crearSocketPorCanal(BluetoothDevice dispositivo, String nombreMetodo) {
        try {
            Method metodo = dispositivo.getClass().getMethod(nombreMetodo, int.class);
            Object resultado = metodo.invoke(dispositivo, 1);
            return resultado instanceof BluetoothSocket ? (BluetoothSocket) resultado : null;
        } catch (Exception ex) {
            Log.w(TAG, "Método " + nombreMetodo + " no disponible: " + ex.getMessage());
            return null;
        }
    }

    private void cerrarCandidato(BluetoothSocket candidato) {
        if (candidato != null) {
            try {
                candidato.close();
            } catch (IOException ignored) {
            }
        }
    }

    private IOException errorPermiso(SecurityException ex) {
        return new IOException("La aplicación no tiene permiso para usar Bluetooth. "
                + "Actívelo en Ajustes de la aplicación.", ex);
    }

    public boolean estaConectada() {
        return socket != null && socket.isConnected() && salida != null;
    }

    public void inicializar() throws IOException {
        enviar(new byte[]{0x1B, 0x40});          // ESC @
        alinearIzquierda();
    }

    /**
     * Despierta la impresora (entra en reposo a los 60 s) y espera a que esté lista.
     */
    public void despertar() throws IOException {
        esperar(400);                            // deja estabilizar el enlace Bluetooth
        enviar(new byte[]{0x1B, 0x40});          // ESC @
        esperar(700);
        enviar(new byte[]{0x1B, 0x40});          // segundo ESC @ tras el wake-up
        esperar(300);
    }

    public void alinearIzquierda() throws IOException {
        enviar(new byte[]{0x1B, 0x61, 0x00});    // ESC a 0
    }

    public void avanzar(int lineas) throws IOException {
        if (lineas <= 0) {
            return;
        }
        enviar(new byte[]{0x1B, 0x64, (byte) lineas}); // ESC d n
    }

    /**
     * Envía un Bitmap completo como mapa de bits raster (GS v 0).
     */
    public void imprimirBitmap(Bitmap bitmap) throws IOException {
        if (salida == null) {
            throw new IOException("La impresora no está conectada.");
        }

        int anchoImagen = bitmap.getWidth();
        int anchoTotal = anchoImagen + offsetX;
        int anchoBytes = (anchoTotal + 7) / 8;
        int alto = bitmap.getHeight();

        int[] fila = new int[anchoImagen];

        for (int inicio = 0; inicio < alto; inicio += FILAS_POR_BLOQUE) {
            int filas = Math.min(FILAS_POR_BLOQUE, alto - inicio);
            byte[] datos = new byte[anchoBytes * filas];

            for (int f = 0; f < filas; f++) {
                bitmap.getPixels(fila, 0, anchoImagen, 0, inicio + f, anchoImagen, 1);
                int base = f * anchoBytes;

                for (int x = 0; x < anchoImagen; x++) {
                    int pixel = fila[x];
                    int alfa = (pixel >>> 24);

                    if (alfa < 64) {
                        continue;
                    }

                    int rojo = (pixel >> 16) & 0xFF;
                    int verde = (pixel >> 8) & 0xFF;
                    int azul = pixel & 0xFF;
                    int luminancia = (rojo * 30 + verde * 59 + azul * 11) / 100;

                    if (luminancia < UMBRAL_NEGRO) {
                        int posicion = offsetX + x;
                        datos[base + (posicion >> 3)] |= (byte) (0x80 >> (posicion & 7));
                    }
                }
            }

            byte[] cabecera = new byte[]{
                    0x1D, 0x76, 0x30, 0x00,
                    (byte) (anchoBytes & 0xFF),
                    (byte) ((anchoBytes >> 8) & 0xFF),
                    (byte) (filas & 0xFF),
                    (byte) ((filas >> 8) & 0xFF)
            };

            // Cabecera + datos en una sola escritura para que la impresora reciba
            // el comando raster completo y no lo interprete como texto.
            byte[] comando = new byte[cabecera.length + datos.length];
            System.arraycopy(cabecera, 0, comando, 0, cabecera.length);
            System.arraycopy(datos, 0, comando, cabecera.length, datos.length);

            enviar(comando);
            esperar(PAUSA_ENTRE_BANDAS_MS);
        }
    }

    public void enviarTexto(String texto) throws IOException {
        if (texto == null) {
            return;
        }
        enviar((texto + "\n").getBytes("ISO-8859-1"));
    }

    private void esperar(int milisegundos) throws IOException {
        try {
            Thread.sleep(milisegundos);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Impresión interrumpida.", ex);
        }
    }

    private void enviar(byte[] datos) throws IOException {
        if (salida == null) {
            throw new IOException("La impresora no está conectada.");
        }
        salida.write(datos);
        salida.flush();
    }

    public void cerrar() {
        if (salida != null) {
            try {
                salida.close();
            } catch (IOException ex) {
                Log.w(TAG, "Error cerrando salida", ex);
            }
            salida = null;
        }
        cerrarSilencioso();
    }

    private void cerrarSilencioso() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ex) {
                Log.w(TAG, "Error cerrando socket", ex);
            }
            socket = null;
        }
    }
}
