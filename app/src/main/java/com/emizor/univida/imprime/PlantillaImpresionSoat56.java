package com.emizor.univida.imprime;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import com.emizor.univida.R;
import com.emizor.univida.modelo.dominio.univida.reporte_cierre_caja.DatosRcvResp;
import com.emizor.univida.modelo.dominio.univida.reporte_cierre_caja.EfectivizarRcvUnivida;
import com.emizor.univida.modelo.dominio.univida.reporte_cierre_caja.ObtenerRcvRespUnivida;
import com.emizor.univida.modelo.dominio.univida.reporte_cierre_caja.RcvListarVentaRespUnivida;
import com.emizor.univida.modelo.dominio.univida.reporte_cierre_caja.RcvVentaDatos;
import com.emizor.univida.modelo.dominio.univida.seguridad.DatosUsuario;
import com.emizor.univida.modelo.dominio.univida.seguridad.User;
import com.emizor.univida.modelo.dominio.univida.soatc.EmiPolizaObtenerResponse;
import com.emizor.univida.modelo.dominio.univida.soatc.ListarRccResponse;
import com.emizor.univida.modelo.dominio.univida.ventas.Datos;
import com.emizor.univida.modelo.dominio.univida.ventas.EfectivizarRespUnivida;
import com.emizor.univida.modelo.dominio.univida.ventas.FacturaMaestro;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Vector;

/**
 * Plantilla única de impresión de 56 mm (212 px de diseño) para la propuesta SOAT y SOATC.
 * <p>
 * Cada sección (nota fiscal, comprobante, roseta/certificado) se compone como una imagen de
 * 384 puntos de ancho, que es el área imprimible de un rollo de 56 mm a 203 dpi. Al imprimir
 * imágenes idénticas se garantiza el mismo resultado tanto en terminales POS como en
 * teléfonos Android.
 */
public final class PlantillaImpresionSoat56 {

    /** Ancho imprimible del rollo de 56 mm (48 mm útiles a 203 dpi). */
    private static final int ANCHO = 384;
    private static final int MARGEN = 3;
    private static final int ANCHO_UTIL = ANCHO - (MARGEN * 2);

    private static final float TAM_CUERPO = 18f;
    private static final float TAM_LEYENDA = 18f;
    private static final float TAM_DIRECCION = 16f;
    private static final float TAM_TITULO = 22f;
    private static final float TAM_CORTE = 18f;
    private static final float TAM_VIGENCIA = 18f;

    private static final int LADO_QR = 220;
    private static final int ANCHO_LOGO = 200;

    /** Altura máxima de cada bloque enviado a la impresora (evita transacciones demasiado grandes). */
    private static final int ALTO_BLOQUE = 360;

    private static final String CORTE = ">>>----- CORTE AQUÍ -----<<<";

    private static final int IZQUIERDA = 0;
    private static final int CENTRO = 1;

    private PlantillaImpresionSoat56() {
    }

    /**
     * Documento de una venta SOAT: nota fiscal, comprobante SOAT y roseta digital.
     */
    public static Vector<Object> construirDocumentoSoat(Context context, EfectivizarRespUnivida respuesta) {
        Vector<Object> documento = new Vector<>();

        if (respuesta == null || respuesta.getDatos() == null) {
            throw new IllegalArgumentException("Los datos de la venta SOAT están vacíos.");
        }

        Datos datos = respuesta.getDatos();
        FacturaMaestro factura = datos.getFacturaMaestro();

        if (factura == null) {
            throw new IllegalArgumentException("La factura del SOAT está vacía.");
        }

        String gestion = datos.getSoatGestionFk() != null
                ? String.valueOf(datos.getSoatGestionFk())
                : anio(factura.getFechaEmision());

        documento.addAll(seccionNotaFiscal(context,
                primerTexto(factura.getDireccionSucursal(), factura.getDireccionEmpresa()),
                entero(factura.getNumeroFactura()),
                fecha(factura.getFechaEmision()),
                factura.getRazonSocialClient(),
                factura.getNitCiCliente(),
                cuf(factura),
                "SOAT " + gestion,
                total(factura.getImporteNumeralStr(), factura.getImporteNumeral()),
                factura.getCodigoQr()));

        documento.addAll(seccionComprobanteSoat(context, datos, gestion));
        documento.addAll(seccionRosetaSoat(context, datos, gestion));

        return documento;
    }

    /**
     * Documento de una venta SOATC: nota fiscal y comprobante SOATC.
     */
    public static Vector<Object> construirDocumentoSoatc(Context context, EmiPolizaObtenerResponse respuesta) {
        Vector<Object> documento = new Vector<>();

        if (respuesta == null || respuesta.getFacturaMaestro() == null) {
            throw new IllegalArgumentException("Los datos de la venta SOATC están vacíos.");
        }

        EmiPolizaObtenerResponse.FacturaMaestro factura = respuesta.getFacturaMaestro();

        String gestion = anio(factura.getFechaEmision());

        documento.addAll(seccionNotaFiscal(context,
                primerTexto(factura.getDireccionSucursal(), factura.getDireccionEmpresa()),
                entero(factura.getNumeroFactura()),
                fecha(factura.getFechaEmision()),
                factura.getRazonSocialCliente(),
                factura.getNitCiCliente(),
                cuf(factura),
                "SOATC " + gestion,
                total(factura.getImporteNumeralStr(), String.format(Locale.US, "%.2f", factura.getImporteNumeral())),
                factura.getCodigoQR()));

        documento.addAll(seccionComprobanteSoatc(context, respuesta, gestion));

        return documento;
    }

    /**
     * Documento del reporte de cierre de ventas (RCV) generado al efectivizar.
     */
    public static Vector<Object> construirDocumentoRcv(Context context,
                                                       User user,
                                                       EfectivizarRcvUnivida efectivizarRcvUnivida,
                                                       String secuencial,
                                                       RcvListarVentaRespUnivida rcvListarVentaRespUnivida) {
        if (efectivizarRcvUnivida == null
                || rcvListarVentaRespUnivida == null
                || rcvListarVentaRespUnivida.getDatos() == null) {
            throw new IllegalArgumentException("Los datos del RCV están vacíos.");
        }

        RcvVentaDatos datos = rcvListarVentaRespUnivida.getDatos();
        Lienzo lienzo = new Lienzo(context);

        encabezadoReporte(lienzo, "REPORTE CIERRE DE VENTAS");
        lienzo.campo("CÓDIGO RCV", codigoRcv(secuencial));
        lienzo.campo("FECHA", fechaReporte(efectivizarRcvUnivida.getVentaFecha()));
        lienzo.campo("IMPORTE", formatoImporte(efectivizarRcvUnivida.getRcvImporte()));
        lienzo.campo("CANTIDAD VALIDOS", entero(datos.getCantidadValidos()));
        lienzo.campo("CANTIDAD REVERTIDOS", entero(datos.getCantidadRevertidos()));
        lienzo.campo("CANTIDAD ANULADOS", entero(datos.getCantidadAnulados()));
        lienzo.campo("CANTIDAD TOTAL", entero(efectivizarRcvUnivida.getRcvCantidad()));
        pieReporte(lienzo, user, "", null);

        Vector<Object> documento = new Vector<>();
        documento.addAll(lienzo.render());
        return documento;
    }

    /**
     * Documento del reporte de cierre de ventas (RCV) obtenido desde la lista de reimpresión.
     */
    public static Vector<Object> construirDocumentoRcv(Context context,
                                                       User user,
                                                       ObtenerRcvRespUnivida obtenerRcvRespUnivida) {
        if (obtenerRcvRespUnivida == null || obtenerRcvRespUnivida.getDatos() == null) {
            throw new IllegalArgumentException("Los datos del RCV están vacíos.");
        }

        DatosRcvResp datos = obtenerRcvRespUnivida.getDatos();
        Lienzo lienzo = new Lienzo(context);

        encabezadoReporte(lienzo, "REPORTE CIERRE DE VENTAS");
        lienzo.campo("CÓDIGO RCV", entero(datos.getRcvSecuencial()));
        lienzo.campo("FECHA", fechaReporte(datos.getRcvFormularioFecha()));
        lienzo.campo("IMPORTE", formatoImporte(datos.getRcvFormularioImporte()));
        lienzo.campo("CANTIDAD VALIDOS", entero(datos.getRcvCantidadValidos()));
        lienzo.campo("CANTIDAD REVERTIDOS", entero(datos.getRcvCantidadRevertidos()));
        lienzo.campo("CANTIDAD ANULADOS", entero(datos.getRcvCantidadAnulados()));
        lienzo.campo("CANTIDAD TOTAL", entero(datos.getRcvCantidad()));
        pieReporte(lienzo, user, "", null);

        Vector<Object> documento = new Vector<>();
        documento.addAll(lienzo.render());
        return documento;
    }

    /**
     * Documento del reporte de cierre de cobros (RCC), usado tanto en la generación
     * como en la reimpresión.
     */
    public static Vector<Object> construirDocumentoRcc(Context context,
                                                       User user,
                                                       ListarRccResponse rccResponse) {
        if (rccResponse == null) {
            throw new IllegalArgumentException("Los datos del RCC están vacíos.");
        }

        Lienzo lienzo = new Lienzo(context);

        encabezadoReporte(lienzo, "REPORTE CIERRE DE COBROS");
        lienzo.campo("NÚMERO RCC", entero(rccResponse.RepCieCobFormularioNumero));
        lienzo.campo("FECHA", fechaReporte(primerTexto(rccResponse.RepCieCobComprobanteFechaFormato,
                rccResponse.RepCieCobTDatosGenericosFechaFormato)));
        lienzo.campo("IMPORTE", formatoImporte(rccResponse.RepCieCobFormularioImporte));
        lienzo.campo("CANTIDAD VALIDOS", entero(rccResponse.RepCieCobCantidadComprobanteValidos));
        lienzo.campo("CANTIDAD REVERTIDOS", entero(rccResponse.RepCieCobCantidadComprobanteRevertidos));
        lienzo.campo("CANTIDAD ANULADOS", entero(rccResponse.RepCieCobCantidadComprobanteAnulados));
        lienzo.campo("CANTIDAD TOTAL", entero(rccResponse.RepCieCobCantidadComprobante));
        pieReporte(lienzo, user,
                rccResponse.RepCieCobTSucursalNombre,
                primerTexto(rccResponse.RepCieCobEmpleadoNombreCompleto, rccResponse.RepCieCobUsuario));

        Vector<Object> documento = new Vector<>();
        documento.addAll(lienzo.render());
        return documento;
    }

    private static void encabezadoReporte(Lienzo lienzo, String titulo) {
        lienzo.separador();
        lienzo.espacio(2);
        lienzo.texto(titulo, TAM_TITULO, true, CENTRO, 3);
        lienzo.separador();
        lienzo.espacio(2);
    }

    private static void pieReporte(Lienzo lienzo,
                                   User user,
                                   String sucursalRespaldo,
                                   String usuarioRespaldo) {
        DatosUsuario datosUsuario = user != null ? user.getDatosUsuario() : null;
        String sucursal = datosUsuario != null ? datosUsuario.getSucursalNombre() : null;
        String usuario = datosUsuario != null ? datosUsuario.getEmpleadoNombreCompleto() : null;
        String cargo = datosUsuario != null ? datosUsuario.getEmpleadoCargo() : null;

        lienzo.espacio(2);
        lienzo.separador();
        lienzo.espacio(1);
        lienzo.campo("SUCURSAL", primerTexto(sucursal, sucursalRespaldo));
        lienzo.campo("USUARIO", primerTexto(usuario, usuarioRespaldo));
        lienzo.campo("CARGO", cargo);
        SimpleDateFormat formato = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US);
        lienzo.campo("FECHA IMPRESIÓN", formato.format(new Date()));
        lienzo.espacio(1);
        lienzo.separador();
        lienzo.espacio(2);
    }

    private static List<Bitmap> seccionNotaFiscal(Context context,
                                                  String direccion,
                                                  String numeroFactura,
                                                  String fechaEmision,
                                                  String razonSocial,
                                                  String nitCi,
                                                  String cuf,
                                                  String descripcion,
                                                  String total,
                                                  String qr) {
        Lienzo lienzo = new Lienzo(context);

        lienzo.logo();

        if (!vacio(direccion)) {
            lienzo.texto(direccion, TAM_DIRECCION, false, CENTRO, 2);
        }

        lienzo.espacio(3);
        lienzo.texto("NOTA FISCAL", TAM_TITULO, true, CENTRO, 4);

        lienzo.campo("Nro. Factura", numeroFactura);
        lienzo.campo("Fecha", fechaEmision);
        lienzo.campo("Nombre/Razón Social", razonSocial);
        lienzo.campo("NIT/CI/CEX", nitCi);
        lienzo.campo("CUF", cuf);

        lienzo.espacio(2);
        lienzo.texto(descripcion, TAM_CUERPO, false, IZQUIERDA, 1);
        lienzo.texto("Total Bs : " + safe(total), TAM_CUERPO, false, IZQUIERDA, 1);

        lienzo.espacio(4);
        lienzo.qr(qr);
        lienzo.texto("Escanea el QR para descargar la factura.", TAM_LEYENDA, false, CENTRO, 2);

        lienzo.espacio(5);
        lienzo.texto(CORTE, TAM_CORTE, false, CENTRO, 1);

        return lienzo.render();
    }

    private static List<Bitmap> seccionComprobanteSoat(Context context, Datos datos, String gestion) {
        Lienzo lienzo = new Lienzo(context);

        lienzo.texto("COMPROBANTE SOAT " + gestion, TAM_TITULO, true, CENTRO, 5);

        lienzo.campo("Fecha de emisión", fecha(datos.getFacturaMaestro().getFechaEmision()));
        lienzo.campo("N° de Comprobante", numero(datos.getSoatNumeroComprobante()));
        lienzo.campo("N° de Roseta", numero(datos.getSoatRosetaNumero()));
        lienzo.texto("Vigencia de la Cobertura SOAT:", TAM_CUERPO, false, IZQUIERDA, 0);

        lienzo.texto("Del: " + safe(datos.getSoatFechaCoberturaInicio()) + "   Hasta: "
                + safe(datos.getSoatFechaCoberturaFin()), TAM_VIGENCIA, false, IZQUIERDA, 2);

        lienzo.espacio(4);
        lienzo.qr(primerQr(datos.getSoatQrContenido(), 0));
        lienzo.texto("Escanea el QR para descargar tu Comprobante SOAT", TAM_LEYENDA, false, CENTRO, 2);

        lienzo.espacio(5);
        lienzo.texto(CORTE, TAM_CORTE, false, CENTRO, 1);

        return lienzo.render();
    }

    private static List<Bitmap> seccionRosetaSoat(Context context, Datos datos, String gestion) {
        Lienzo lienzo = new Lienzo(context);

        lienzo.texto("ROSETA DIGITAL SOAT " + gestion, TAM_TITULO, true, CENTRO, 5);

        lienzo.espacio(3);
        lienzo.qr(primerQr(datos.getSoatQrContenido(), 1));
        lienzo.texto("Escanea el QR para descargar tu roseta Digital", TAM_LEYENDA, false, CENTRO, 2);

        lienzo.espacio(8);
        lienzo.texto("ACLARACIÓN", TAM_CUERPO, true, CENTRO, 3);
        lienzo.texto("No es necesario que la Roseta Digital sea impresa ni adherida al motorizado.",
                TAM_LEYENDA, false, CENTRO, 2);

        return lienzo.render();
    }

    private static List<Bitmap> seccionComprobanteSoatc(Context context, EmiPolizaObtenerResponse respuesta, String gestion) {
        Lienzo lienzo = new Lienzo(context);

        EmiPolizaObtenerResponse.PolizaMaestro poliza = respuesta.getPolizaMaestro();
        EmiPolizaObtenerResponse.PolizaDetalle detalle = respuesta.getPolizaDetalle();

        String certificado = poliza != null ? poliza.getCodigoPoliza() : null;
        if (vacio(certificado) && detalle != null) {
            certificado = detalle.getPolDetCodigoCCI();
        }

        String asegurado = "";
        String documento = "";
        if (detalle != null && detalle.getClientePN() != null) {
            asegurado = detalle.getClientePN().getNombreCompleto();
            documento = String.valueOf(detalle.getClientePN().getDocumentoIdentidad());
            if (!vacio(detalle.getClientePN().getDocumentoExtension())) {
                documento = documento + " " + detalle.getClientePN().getDocumentoExtension();
            }
        }

        String inicio = detalle != null ? detalle.getFechaVigenciaInicio() : null;
        String fin = detalle != null ? detalle.getFechaVigenciaFin() : null;

        if (poliza != null) {
            if (vacio(inicio)) {
                inicio = poliza.getFechaVigenciaInicio();
            }
            if (vacio(fin)) {
                fin = poliza.getFechaVigenciaFin();
            }
        }

        lienzo.texto("COMPROBANTE SOATC " + gestion, TAM_TITULO, true, CENTRO, 5);

        lienzo.campo("Nro. Certificado", certificado);
        lienzo.campo("Nombre del Asegurado", asegurado);
        lienzo.campo("CI", documento);
        lienzo.campo("Fecha de emisión", fecha(respuesta.getFacturaMaestro().getFechaEmision()));
        lienzo.texto("Vigencia de la Cobertura SOATC:", TAM_CUERPO, false, IZQUIERDA, 0);

        lienzo.texto("Del: " + safe(inicio) + "   Hasta: " + safe(fin), TAM_VIGENCIA, false, IZQUIERDA, 2);

        lienzo.espacio(4);
        lienzo.qr(respuesta.getContenidoQR());
        lienzo.texto("Escanea el QR para descargar tu certificado de cobertura digital y carnet de asegurado.",
                TAM_LEYENDA, false, CENTRO, 2);

        return lienzo.render();
    }

    /* ------------------------------------------------------------------ */
    /* Utilidades de datos                                                 */
    /* ------------------------------------------------------------------ */

    private static String cuf(FacturaMaestro factura) {
        if (factura == null) {
            return "";
        }
        return primerTexto(factura.getCodigoControl(), factura.getNumeroAutorizacion());
    }

    private static String cuf(EmiPolizaObtenerResponse.FacturaMaestro factura) {
        if (factura == null) {
            return "";
        }
        return primerTexto(factura.getCodigoControl(), factura.getNumeroAutorizacion());
    }

    private static String primerQr(List<String> contenidos, int indice) {
        if (contenidos == null || contenidos.size() <= indice) {
            return null;
        }
        return contenidos.get(indice);
    }

    private static String entero(Integer valor) {
        return valor == null ? "" : String.valueOf(valor);
    }

    private static String entero(int valor) {
        return String.valueOf(valor);
    }

    private static String numero(Integer valor) {
        if (valor == null) {
            return "";
        }
        return String.format(Locale.US, "%09d", valor);
    }

    private static String fecha(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace('-', '/');
    }

    private static String anio(String fecha) {
        if (fecha != null && fecha.length() >= 4) {
            String ultimos = fecha.substring(fecha.length() - 4);
            if (ultimos.matches("\\d{4}")) {
                return ultimos;
            }
        }
        return String.valueOf(Calendar.getInstance().get(Calendar.YEAR));
    }

    private static String primerTexto(String primero, String segundo) {
        if (!vacio(primero)) {
            return primero;
        }
        return safe(segundo);
    }

    private static String total(String formateado, String respaldo) {
        return vacio(formateado) ? safe(respaldo) : formateado;
    }

    private static String codigoRcv(String secuencial) {
        if (vacio(secuencial)) {
            return "";
        }
        try {
            return String.valueOf((long) Double.parseDouble(secuencial.trim()));
        } catch (NumberFormatException ex) {
            return secuencial.trim();
        }
    }

    private static String fechaReporte(String valor) {
        if (vacio(valor)) {
            return "";
        }
        String fecha = valor.trim().replace('-', '/');
        String[] partes = fecha.split("/");
        if (partes.length == 3 && partes[0].length() == 4) {
            return partes[2] + "/" + partes[1] + "/" + partes[0];
        }
        return fecha;
    }

    private static String formatoImporte(Number valor) {
        if (valor == null) {
            return "";
        }
        return String.format(Locale.US, "%.2f", valor.doubleValue());
    }

    private static String safe(String valor) {
        return valor == null ? "" : valor;
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    /* ------------------------------------------------------------------ */
    /* Composición gráfica                                                 */
    /* ------------------------------------------------------------------ */

    private static final class Op {
        String texto;
        Bitmap imagen;
        float x;
        float y;
        float tam;
        boolean negrita;
    }

    private static final class Lienzo {

        private final Context context;
        private final List<Op> operaciones = new ArrayList<>();
        /** Posiciones verticales donde se puede cortar la imagen sin partir un texto. */
        private final List<Integer> cortesSeguros = new ArrayList<>();
        private float alto = MARGEN;

        Lienzo(Context context) {
            this.context = context;
        }

        private void marcarCorteSeguro() {
            cortesSeguros.add((int) Math.ceil(alto));
        }

        void espacio(float cantidad) {
            alto += cantidad;
            marcarCorteSeguro();
        }

        void separador() {
            Bitmap linea = Bitmap.createBitmap(ANCHO_UTIL, 2, Bitmap.Config.ARGB_8888);
            linea.eraseColor(Color.BLACK);

            Op op = new Op();
            op.imagen = linea;
            op.x = MARGEN;
            op.y = alto;

            operaciones.add(op);
            alto += 4;
            marcarCorteSeguro();
        }

        void texto(String contenido, float tam, boolean negrita, int alineacion, float separacion) {
            if (vacio(contenido)) {
                return;
            }

            Paint medida = pintura(tam, negrita);

            for (String linea : envolver(contenido, medida, ANCHO_UTIL)) {
                float anchoLinea = medida.measureText(linea);

                Op op = new Op();
                op.texto = linea;
                op.tam = tam;
                op.negrita = negrita;
                op.x = alineacion == CENTRO ? (ANCHO - anchoLinea) / 2f : MARGEN;
                op.y = alto - medida.ascent();

                operaciones.add(op);
                alto += tam * 1.28f;
                marcarCorteSeguro();
            }

            if (separacion > 0) {
                alto += separacion;
                marcarCorteSeguro();
            }
        }

        void campo(String etiqueta, String valor) {
            texto(etiqueta + " : " + safe(valor), TAM_CUERPO, false, IZQUIERDA, 0);
        }

        void qr(String contenido) {
            Bitmap qr = generarQr(contenido, LADO_QR);
            if (qr == null) {
                return;
            }

            Op op = new Op();
            op.imagen = qr;
            op.x = (ANCHO - qr.getWidth()) / 2f;
            op.y = alto;

            operaciones.add(op);
            alto += qr.getHeight() + 3;
            marcarCorteSeguro();
        }

        void logo() {
            try {
                Bitmap original = BitmapFactory.decodeResource(context.getResources(), R.raw.logoimpresion);
                if (original == null) {
                    return;
                }

                int altoLogo = Math.round(ANCHO_LOGO * original.getHeight() / (float) original.getWidth());
                Bitmap escalado = Bitmap.createScaledBitmap(original, ANCHO_LOGO, altoLogo, true);

                Op op = new Op();
                op.imagen = escalado;
                op.x = (ANCHO - ANCHO_LOGO) / 2f;
                op.y = alto;

                operaciones.add(op);
                alto += altoLogo + 1;
                marcarCorteSeguro();

                if (escalado != original) {
                    original.recycle();
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }

        List<Bitmap> render() {
            int altoTotal = Math.max(1, (int) Math.ceil(alto + MARGEN));
            List<Bitmap> bloques = new ArrayList<>();

            int desplazamiento = 0;
            while (desplazamiento < altoTotal) {
                int limite = Math.min(desplazamiento + ALTO_BLOQUE, altoTotal);
                int alturaBloque;

                if (limite >= altoTotal) {
                    alturaBloque = altoTotal - desplazamiento;
                } else {
                    // Busca el corte seguro más cercano al límite para no partir un texto ni un QR.
                    int corteElegido = -1;
                    int menorDistancia = Integer.MAX_VALUE;
                    for (int corte : cortesSeguros) {
                        int altura = corte - desplazamiento;
                        if (altura < 100 || altura > 400) {
                            continue;
                        }
                        int distancia = Math.abs(corte - limite);
                        if (distancia < menorDistancia) {
                            menorDistancia = distancia;
                            corteElegido = corte;
                        }
                    }
                    alturaBloque = corteElegido > desplazamiento
                            ? corteElegido - desplazamiento
                            : limite - desplazamiento;
                }

                Bitmap bitmap = Bitmap.createBitmap(ANCHO, alturaBloque, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                canvas.drawColor(Color.WHITE);
                canvas.translate(0, -desplazamiento);

                for (Op op : operaciones) {
                    if (op.texto != null) {
                        canvas.drawText(op.texto, op.x, op.y, pintura(op.tam, op.negrita));
                    } else if (op.imagen != null) {
                        canvas.drawBitmap(op.imagen, op.x, op.y, null);
                    }
                }

                bloques.add(bitmap);
                desplazamiento += alturaBloque;
            }

            return bloques;
        }
    }

    private static Paint pintura(float tam, boolean negrita) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE,
                negrita ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextSize(tam);
        return paint;
    }

    private static List<String> envolver(String texto, Paint paint, float ancho) {
        List<String> lineas = new ArrayList<>();

        String normalizado = safe(texto).replace("\r", "");
        for (String parrafo : normalizado.split("\n")) {
            StringBuilder linea = new StringBuilder();

            for (String palabra : parrafo.trim().split("\\s+")) {
                if (palabra.isEmpty()) {
                    continue;
                }

                while (palabra.length() > 0) {
                    String separador = linea.length() == 0 ? "" : " ";

                    if (paint.measureText(linea + separador + palabra) <= ancho) {
                        linea.append(separador).append(palabra);
                        palabra = "";
                        continue;
                    }

                    if (linea.length() == 0) {
                        // La palabra sola excede la línea: se parte en bloques.
                        int corte = palabra.length();
                        while (corte > 1 && paint.measureText(palabra.substring(0, corte)) > ancho) {
                            corte--;
                        }

                        lineas.add(palabra.substring(0, corte));
                        palabra = palabra.substring(corte);
                        continue;
                    }

                    if (paint.measureText(palabra) <= ancho) {
                        // Cabe completa en una línea nueva.
                        lineas.add(linea.toString());
                        linea.setLength(0);
                        continue;
                    }

                    // Palabra más larga que una línea completa (por ejemplo el CUF):
                    // se rellena la línea actual y se continúa en las siguientes.
                    int corte = palabra.length();
                    while (corte > 0 && paint.measureText(linea + separador + palabra.substring(0, corte)) > ancho) {
                        corte--;
                    }

                    if (corte == 0) {
                        lineas.add(linea.toString());
                        linea.setLength(0);
                        continue;
                    }

                    lineas.add(linea + separador + palabra.substring(0, corte));
                    palabra = palabra.substring(corte);
                    linea.setLength(0);
                }
            }

            if (linea.length() > 0) {
                lineas.add(linea.toString());
            }
        }

        return lineas;
    }

    private static Bitmap generarQr(String contenido, int lado) {
        if (vacio(contenido)) {
            return null;
        }

        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 1);

            BitMatrix matriz = new MultiFormatWriter()
                    .encode(contenido, BarcodeFormat.QR_CODE, lado, lado, hints);

            int ancho = matriz.getWidth();
            int alto = matriz.getHeight();
            int[] pixeles = new int[ancho * alto];

            for (int y = 0; y < alto; y++) {
                for (int x = 0; x < ancho; x++) {
                    pixeles[(y * ancho) + x] = matriz.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }

            Bitmap bitmap = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888);
            bitmap.setPixels(pixeles, 0, ancho, 0, 0, ancho, alto);
            return bitmap;

        } catch (Exception ex) {
            ex.printStackTrace();
            return null;
        }
    }
}
