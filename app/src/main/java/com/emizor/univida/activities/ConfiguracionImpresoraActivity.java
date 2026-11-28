package com.emizor.univida.activities;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.emizor.univida.R;
import com.emizor.univida.imprime.ConfiguracionImpresora;
import com.emizor.univida.imprime.EscPosBluetooth;
import com.emizor.univida.imprime.ImpresoraIntegrada;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Permite elegir entre la impresora integrada del POS (predeterminada) y una
 * impresora portátil Bluetooth en formato ESC/POS.
 */
public class ConfiguracionImpresoraActivity extends AppCompatActivity {

    private static final int SOLICITUD_PERMISO_BLUETOOTH = 41;
    private static final int SOLICITUD_ACTIVAR_BLUETOOTH = 42;
    private static final String PERMISO_BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT";
    private static final String PERMISO_BLUETOOTH_SCAN = "android.permission.BLUETOOTH_SCAN";

    private RadioButton rbImpresoraPos;
    private RadioButton rbImpresoraBluetooth;
    private Spinner spDispositivos;
    private EditText etOffset;
    private Button btnProbar;
    private Button btnBuscar;
    private CheckBox cbMostrarTodos;
    private LinearLayout llConfiguracionExterna;
    private TextView tvEstado;
    private TextView tvImpresoraActiva;

    private final List<BluetoothDevice> dispositivos = new ArrayList<>();
    private final List<BluetoothDevice> descubiertos = new ArrayList<>();
    private final List<String> etiquetasDescubiertos = new ArrayList<>();
    private ArrayAdapter<String> adaptadorDescubiertos;
    private AlertDialog dialogoBusqueda;

    private boolean permisosPendientesBusqueda;
    private boolean busquedaActiva;
    private String macPendienteEmparejar;
    private String macRecienEmparejada;

    private final BroadcastReceiver receptorBluetooth = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String accion = intent.getAction();

            if (BluetoothDevice.ACTION_FOUND.equals(accion)) {
                if (!busquedaActiva) {
                    return;
                }
                BluetoothDevice dispositivo = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                agregarDescubierto(dispositivo);
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(accion)) {
                if (!busquedaActiva) {
                    return;
                }
                busquedaActiva = false;

                if (descubiertos.isEmpty()) {
                    mostrarEstado("No se encontraron impresoras. Verifique que estén encendidas y en modo emparejamiento.");
                } else {
                    mostrarEstado("Búsqueda finalizada. Seleccione la impresora de la lista.");
                }
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(accion)) {
                BluetoothDevice dispositivo = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int estado = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);

                if (dispositivo != null
                        && estado == BluetoothDevice.BOND_BONDED
                        && dispositivo.getAddress().equalsIgnoreCase(macPendienteEmparejar)) {
                    onEmparejado(dispositivo);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_configuracion_impresora);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle("Impresora");
        }

        rbImpresoraPos = findViewById(R.id.rbImpresoraPos);
        rbImpresoraBluetooth = findViewById(R.id.rbImpresoraBluetooth);
        spDispositivos = findViewById(R.id.spDispositivosBluetooth);
        etOffset = findViewById(R.id.etOffsetImpresora);
        btnProbar = findViewById(R.id.btnProbarImpresora);
        btnBuscar = findViewById(R.id.btnBuscarImpresora);
        cbMostrarTodos = findViewById(R.id.cbMostrarTodosDispositivos);
        llConfiguracionExterna = findViewById(R.id.llConfiguracionExterna);
        tvEstado = findViewById(R.id.tvEstadoImpresora);
        tvImpresoraActiva = findViewById(R.id.tvImpresoraActiva);
        actualizarImpresoraActiva();

        adaptadorDescubiertos = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, etiquetasDescubiertos);

        cbMostrarTodos.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                if (rbImpresoraBluetooth.isChecked()) {
                    cargarDispositivosEmparejados();
                }
            }
        });

        btnBuscar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                iniciarBusquedaImpresoras();
            }
        });

        boolean usarBluetooth = ConfiguracionImpresora.esBluetooth(this);
        boolean tieneImpresoraIntegrada = ImpresoraIntegrada.disponible(this);

        if (!tieneImpresoraIntegrada) {
            rbImpresoraPos.setEnabled(false);
            rbImpresoraPos.setText("Impresora del POS (no disponible en este dispositivo)");
            rbImpresoraBluetooth.setChecked(true);
            mostrarEstado("Este dispositivo no tiene impresora integrada. Configure una impresora portátil Bluetooth.");
        } else {
            rbImpresoraPos.setChecked(!usarBluetooth);
            rbImpresoraBluetooth.setChecked(usarBluetooth);
        }

        etOffset.setText(String.valueOf(ConfiguracionImpresora.getOffset(this)));

        actualizarVisibilidadConfiguracionExterna();

        RadioGroup grupoTipo = findViewById(R.id.rgTipoImpresora);
        grupoTipo.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                actualizarVisibilidadConfiguracionExterna();
            }
        });

        btnProbar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                probarImpresion();
            }
        });

        findViewById(R.id.btnGuardarImpresora).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                guardarConfiguracion();
            }
        });

        IntentFilter filtro = new IntentFilter();
        filtro.addAction(BluetoothDevice.ACTION_FOUND);
        filtro.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        filtro.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filtro.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);

        try {
            registerReceiver(receptorBluetooth, filtro);
        } catch (Exception ex) {
            // Si el receptor ya estaba registrado, se ignora.
        }
    }

    private void actualizarVisibilidadConfiguracionExterna() {
        if (llConfiguracionExterna == null || rbImpresoraBluetooth == null) {
            return;
        }

        boolean externa = rbImpresoraBluetooth.isChecked();
        llConfiguracionExterna.setVisibility(externa ? View.VISIBLE : View.GONE);

        if (externa) {
            cargarDispositivosEmparejados();
        } else {
            detenerBusqueda();
        }
    }

    @Override
    protected void onDestroy() {
        detenerBusqueda();

        try {
            unregisterReceiver(receptorBluetooth);
        } catch (Exception ex) {
            // El receptor ya no estaba registrado.
        }

        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (rbImpresoraBluetooth != null && rbImpresoraBluetooth.isChecked()) {
            cargarDispositivosEmparejados();
        }

        actualizarImpresoraActiva();
    }

    private void actualizarImpresoraActiva() {
        if (tvImpresoraActiva == null) {
            return;
        }

        if (ConfiguracionImpresora.esBluetooth(this)) {
            String nombre = ConfiguracionImpresora.getNombre(this);
            if (nombre == null || nombre.trim().isEmpty()) {
                nombre = ConfiguracionImpresora.getMac(this);
            }
            tvImpresoraActiva.setText("Impresora activa: Portátil Bluetooth (" + nombre + ")");
        } else if (!ImpresoraIntegrada.disponible(this)) {
            tvImpresoraActiva.setText("Impresora activa: sin configurar (este dispositivo no tiene impresora integrada)");
        } else {
            tvImpresoraActiva.setText("Impresora activa: POS");
        }
    }

    private void cargarDispositivosEmparejados() {
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(PERMISO_BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{PERMISO_BLUETOOTH_CONNECT}, SOLICITUD_PERMISO_BLUETOOTH);
            return;
        }

        BluetoothAdapter adaptador = BluetoothAdapter.getDefaultAdapter();
        dispositivos.clear();

        if (adaptador == null) {
            mostrarEstado("Este dispositivo no tiene Bluetooth.");
            actualizarLista();
            return;
        }

        if (!adaptador.isEnabled()) {
            mostrarEstado("El Bluetooth está desactivado. Actívelo para ver las impresoras.");
            actualizarLista();
            return;
        }

        boolean mostrarTodos = cbMostrarTodos != null && cbMostrarTodos.isChecked();
        String macGuardada = ConfiguracionImpresora.getMac(this);

        try {
            Set<BluetoothDevice> emparejados = adaptador.getBondedDevices();
            if (emparejados != null) {
                for (BluetoothDevice dispositivo : emparejados) {
                    boolean configurada = dispositivo.getAddress().equalsIgnoreCase(macGuardada);
                    boolean recienEmparejada = dispositivo.getAddress().equalsIgnoreCase(macRecienEmparejada);

                    if (mostrarTodos || configurada || recienEmparejada || pareceImpresora(dispositivo)) {
                        dispositivos.add(dispositivo);
                    }
                }
            }
        } catch (SecurityException ex) {
            mostrarEstado("No hay permiso para consultar los dispositivos Bluetooth.");
        }

        actualizarLista();

        if (dispositivos.isEmpty()) {
            mostrarEstado("No hay impresoras emparejadas. Use \"Buscar y emparejar impresora\".");
        } else if (tvEstado.getText().length() == 0) {
            mostrarEstado("Seleccione la impresora y use \"Imprimir prueba\".");
        }
    }

    private void actualizarLista() {
        List<String> etiquetas = new ArrayList<>();

        for (BluetoothDevice dispositivo : dispositivos) {
            String nombre = dispositivo.getName();
            if (nombre == null || nombre.trim().isEmpty()) {
                nombre = "Dispositivo sin nombre";
            }
            etiquetas.add(nombre + "  (" + dispositivo.getAddress() + ")");
        }

        if (etiquetas.isEmpty()) {
            etiquetas.add("Sin dispositivos emparejados");
        }

        ArrayAdapter<String> adaptador = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, etiquetas);
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDispositivos.setAdapter(adaptador);

        String macGuardada = ConfiguracionImpresora.getMac(this);
        for (int i = 0; i < dispositivos.size(); i++) {
            if (dispositivos.get(i).getAddress().equalsIgnoreCase(macGuardada)) {
                spDispositivos.setSelection(i);
                break;
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == SOLICITUD_PERMISO_BLUETOOTH) {
            boolean todosConcedidos = grantResults.length > 0;
            for (int resultado : grantResults) {
                if (resultado != PackageManager.PERMISSION_GRANTED) {
                    todosConcedidos = false;
                }
            }

            cargarDispositivosEmparejados();

            if (permisosPendientesBusqueda) {
                permisosPendientesBusqueda = false;

                if (todosConcedidos) {
                    iniciarBusquedaImpresoras();
                } else {
                    mostrarEstado("Se necesitan los permisos de Bluetooth y ubicación para buscar impresoras.");
                }
            }
        }
    }

    private boolean asegurarPermisosBusqueda() {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }

        List<String> faltantes = new ArrayList<>();

        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            faltantes.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
        }

        if (Build.VERSION.SDK_INT >= 31) {
            if (checkSelfPermission(PERMISO_BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                faltantes.add(PERMISO_BLUETOOTH_CONNECT);
            }
            if (checkSelfPermission(PERMISO_BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                faltantes.add(PERMISO_BLUETOOTH_SCAN);
            }
        }

        if (faltantes.isEmpty()) {
            return true;
        }

        permisosPendientesBusqueda = true;
        requestPermissions(faltantes.toArray(new String[0]), SOLICITUD_PERMISO_BLUETOOTH);
        return false;
    }

    private void iniciarBusquedaImpresoras() {
        if (!asegurarPermisosBusqueda()) {
            return;
        }

        BluetoothAdapter adaptador = BluetoothAdapter.getDefaultAdapter();
        if (adaptador == null) {
            mostrarEstado("Este dispositivo no tiene Bluetooth.");
            return;
        }
        if (!adaptador.isEnabled()) {
            activarBluetooth(adaptador);
            return;
        }

        descubiertos.clear();
        etiquetasDescubiertos.clear();
        if (adaptadorDescubiertos != null) {
            adaptadorDescubiertos.notifyDataSetChanged();
        }

        if (dialogoBusqueda == null) {
            dialogoBusqueda = new AlertDialog.Builder(this)
                    .setTitle("Impresoras Bluetooth")
                    .setAdapter(adaptadorDescubiertos, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            seleccionarDescubierto(which);
                        }
                    })
                    .setNegativeButton("Cerrar", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            detenerBusqueda();
                        }
                    })
                    .create();

            dialogoBusqueda.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialog) {
                    detenerBusqueda();
                }
            });
        }

        dialogoBusqueda.show();
        mostrarEstado("Buscando impresoras...");

        adaptador.cancelDiscovery();

        try {
            if (!adaptador.startDiscovery()) {
                busquedaActiva = false;
                mostrarEstado("No se pudo iniciar la búsqueda de dispositivos.");
            } else {
                busquedaActiva = true;
            }
        } catch (SecurityException ex) {
            busquedaActiva = false;
            mostrarEstado("No hay permiso para buscar dispositivos Bluetooth.");
        }
    }

    private void activarBluetooth(BluetoothAdapter adaptador) {
        mostrarEstado("Activando Bluetooth...");

        boolean solicitudSilenciosa = false;

        // En Android 13+ la activación directa ya no está permitida; se usa el diálogo del sistema.
        if (Build.VERSION.SDK_INT < 33) {
            try {
                solicitudSilenciosa = adaptador.enable();
            } catch (SecurityException ignored) {
            }
        }

        if (!solicitudSilenciosa) {
            solicitarActivarBluetoothUI();
            return;
        }

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (adaptador.isEnabled()) {
                    cargarDispositivosEmparejados();
                    iniciarBusquedaImpresoras();
                } else {
                    solicitarActivarBluetoothUI();
                }
            }
        }, 1200);
    }

    private void solicitarActivarBluetoothUI() {
        try {
            Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            startActivityForResult(intent, SOLICITUD_ACTIVAR_BLUETOOTH);
            mostrarEstado("Confirme la activación del Bluetooth.");
        } catch (Exception ex) {
            mostrarEstado("Active el Bluetooth manualmente desde Ajustes de Android.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == SOLICITUD_ACTIVAR_BLUETOOTH) {
            if (resultCode == RESULT_OK) {
                cargarDispositivosEmparejados();
                iniciarBusquedaImpresoras();
            } else {
                mostrarEstado("El Bluetooth sigue desactivado. Actívelo para buscar impresoras.");
            }
        }
    }

    private void detenerBusqueda() {
        busquedaActiva = false;

        BluetoothAdapter adaptador = BluetoothAdapter.getDefaultAdapter();
        if (adaptador == null) {
            return;
        }

        try {
            if (adaptador.isDiscovering()) {
                adaptador.cancelDiscovery();
            }
        } catch (SecurityException ex) {
            // Sin permiso: no hay nada que cancelar.
        }
    }

    private void agregarDescubierto(BluetoothDevice dispositivo) {
        if (dispositivo == null) {
            return;
        }

        boolean mostrarTodos = cbMostrarTodos != null && cbMostrarTodos.isChecked();

        if (!mostrarTodos && !pareceImpresora(dispositivo)) {
            return;
        }

        for (BluetoothDevice existente : descubiertos) {
            if (existente.getAddress().equalsIgnoreCase(dispositivo.getAddress())) {
                return;
            }
        }

        descubiertos.add(dispositivo);

        String estado = dispositivo.getBondState() == BluetoothDevice.BOND_BONDED
                ? "   (emparejada)"
                : "";

        etiquetasDescubiertos.add(nombreDispositivo(dispositivo)
                + "\n" + dispositivo.getAddress() + estado);

        if (adaptadorDescubiertos != null) {
            adaptadorDescubiertos.notifyDataSetChanged();
        }
    }

    private void seleccionarDescubierto(int posicion) {
        if (posicion < 0 || posicion >= descubiertos.size()) {
            return;
        }

        BluetoothDevice dispositivo = descubiertos.get(posicion);
        detenerBusqueda();

        if (dispositivo.getBondState() == BluetoothDevice.BOND_BONDED) {
            macRecienEmparejada = dispositivo.getAddress();
            if (dialogoBusqueda != null) {
                dialogoBusqueda.dismiss();
            }
            cargarDispositivosEmparejados();
            seleccionarDispositivo(dispositivo.getAddress());
            mostrarEstado("Impresora seleccionada: " + nombreDispositivo(dispositivo));
            return;
        }

        macPendienteEmparejar = dispositivo.getAddress();
        mostrarEstado("Emparejando con " + nombreDispositivo(dispositivo) + "...");

        try {
            if (!dispositivo.createBond()) {
                mostrarEstado("No se pudo iniciar el emparejamiento. Intente desde Ajustes de Android.");
            }
        } catch (Exception ex) {
            mostrarEstado("Error al emparejar: " + ex.getMessage());
        }
    }

    private void onEmparejado(BluetoothDevice dispositivo) {
        macPendienteEmparejar = null;
        macRecienEmparejada = dispositivo.getAddress();

        if (dialogoBusqueda != null) {
            dialogoBusqueda.dismiss();
        }

        cargarDispositivosEmparejados();
        seleccionarDispositivo(dispositivo.getAddress());
        mostrarEstado("Impresora emparejada: " + nombreDispositivo(dispositivo));
    }

    private void seleccionarDispositivo(String mac) {
        if (mac == null) {
            return;
        }

        for (int i = 0; i < dispositivos.size(); i++) {
            if (dispositivos.get(i).getAddress().equalsIgnoreCase(mac)) {
                spDispositivos.setSelection(i);
                return;
            }
        }
    }

    private boolean pareceImpresora(BluetoothDevice dispositivo) {
        if (dispositivo == null) {
            return false;
        }

        BluetoothClass clase = dispositivo.getBluetoothClass();
        if (clase != null && clase.getMajorDeviceClass() == BluetoothClass.Device.Major.IMAGING) {
            return true;
        }

        String nombre = dispositivo.getName();
        if (nombre == null) {
            return false;
        }

        String texto = nombre.toLowerCase(Locale.US);

        return texto.contains("print")
                || texto.contains("impres")
                || texto.contains("pos")
                || texto.contains("hprt")
                || texto.contains("idprt")
                || texto.contains("e3plus")
                || texto.contains("thermal")
                || texto.contains("receipt")
                || texto.contains("zebra")
                || texto.contains("epson")
                || texto.contains("star")
                || texto.contains("bt-")
                || texto.contains("sp-")
                || texto.contains("mtp")
                || texto.contains("rpp");
    }

    private void guardarConfiguracion() {
        if (!ImpresoraIntegrada.disponible(this)) {
            rbImpresoraBluetooth.setChecked(true);
        }

        if (rbImpresoraPos.isChecked()) {
            ConfiguracionImpresora.usarImpresoraPos(this);
            Toast.makeText(this, "Se usará la impresora del POS.", Toast.LENGTH_LONG).show();
            setResult(RESULT_OK);
            finish();
            return;
        }

        BluetoothDevice dispositivo = obtenerDispositivoSeleccionado();
        if (dispositivo == null) {
            Toast.makeText(this, "Seleccione una impresora emparejada.", Toast.LENGTH_LONG).show();
            return;
        }

        ConfiguracionImpresora.usarImpresoraBluetooth(
                this,
                dispositivo.getAddress(),
                nombreDispositivo(dispositivo),
                leerOffset());

        Toast.makeText(this, "Impresora portátil configurada.", Toast.LENGTH_LONG).show();
        setResult(RESULT_OK);
        finish();
    }

    private void probarImpresion() {
        final BluetoothDevice dispositivo = obtenerDispositivoSeleccionado();

        if (dispositivo == null) {
            Toast.makeText(this, "Seleccione una impresora emparejada.", Toast.LENGTH_LONG).show();
            return;
        }

        final int offset = leerOffset();
        final Bitmap prueba = crearPrueba(nombreDispositivo(dispositivo), dispositivo.getAddress(), offset);

        // La búsqueda de dispositivos interfiere con la conexión y sus mensajes
        // pueden sobrescribir el estado de la prueba.
        detenerBusqueda();
        if (dialogoBusqueda != null && dialogoBusqueda.isShowing()) {
            dialogoBusqueda.dismiss();
        }

        // Guardar la selección al probar evita que la prueba use la portátil
        // pero las ventas sigan saliendo por la impresora del POS.
        ConfiguracionImpresora.usarImpresoraBluetooth(
                this,
                dispositivo.getAddress(),
                nombreDispositivo(dispositivo),
                offset);
        rbImpresoraBluetooth.setChecked(true);
        actualizarImpresoraActiva();

        btnProbar.setEnabled(false);
        mostrarEstado("Conectando con " + nombreDispositivo(dispositivo) + "...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                EscPosBluetooth impresora = new EscPosBluetooth(dispositivo.getAddress(), offset);

                try {
                    impresora.conectar();
                    impresora.despertar();
                    impresora.inicializar();
                    impresora.imprimirBitmap(prueba);
                    impresora.avanzar(4);
                    mostrarEstadoDesdeHilo("Prueba enviada. Verifique la tirilla.");
                } catch (Exception ex) {
                    mostrarEstadoDesdeHilo("Error: " + ex.getMessage());
                } finally {
                    impresora.cerrar();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnProbar.setEnabled(true);
                        }
                    });
                }
            }
        }).start();
    }

    private BluetoothDevice obtenerDispositivoSeleccionado() {
        if (dispositivos.isEmpty()) {
            return null;
        }

        int posicion = spDispositivos.getSelectedItemPosition();
        if (posicion < 0 || posicion >= dispositivos.size()) {
            return null;
        }

        return dispositivos.get(posicion);
    }

    private String nombreDispositivo(BluetoothDevice dispositivo) {
        String nombre = dispositivo.getName();
        return (nombre == null || nombre.trim().isEmpty()) ? dispositivo.getAddress() : nombre;
    }

    private int leerOffset() {
        try {
            return Integer.parseInt(etOffset.getText().toString().trim());
        } catch (Exception ex) {
            return 0;
        }
    }

    private Bitmap crearPrueba(String nombre, String mac, int offset) {
        int ancho = 384;
        int alto = 340;

        Bitmap bitmap = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        paint.setTextSize(18);

        int y = 8;

        try {
            Bitmap logo = BitmapFactory.decodeResource(getResources(), R.raw.logoimpresion);
            if (logo != null) {
                int altoLogo = Math.round(180 * logo.getHeight() / (float) logo.getWidth());
                Bitmap escalado = Bitmap.createScaledBitmap(logo, 180, altoLogo, true);
                canvas.drawBitmap(escalado, (ancho - 180) / 2f, y, null);
                y += altoLogo + 10;
            }
        } catch (Exception ex) {
            // La prueba se imprime igual sin el logo.
        }

        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        paint.setTextSize(23);
        canvas.drawText("PRUEBA DE IMPRESIÓN", ancho / 2f, y + 24, paint);
        y += 40;

        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        paint.setTextSize(18);

        String[] lineas = new String[]{
                "Impresora: " + nombre,
                "MAC: " + mac,
                "Ancho: 384 puntos (56 mm)",
                "Offset: " + offset + " puntos",
                "ESC/POS sobre Bluetooth"
        };

        for (String linea : lineas) {
            y += 24;
            canvas.drawText(linea, ancho / 2f, y, paint);
        }

        y += 34;
        canvas.drawText(">>>----- CORTE AQUÍ -----<<<", ancho / 2f, y, paint);

        return bitmap;
    }

    private void mostrarEstado(final String mensaje) {
        if (tvEstado == null) {
            return;
        }
        tvEstado.setText(mensaje);
    }

    private void mostrarEstadoDesdeHilo(final String mensaje) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mostrarEstado(mensaje);
            }
        });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
