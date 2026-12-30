package com.vitoria.transportes;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;

import java.io.*;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends Activity {

    static final String DATOS =
            "https://www.vitoria-gasteiz.org/we001/http/vgTransit/google_transit.zip";

    TextView texto;
    EditText buscador;
    ListView lista;
    ArrayAdapter<String> adaptador;

    List<String[]> paradas = new ArrayList<>();
    List<String> ids = new ArrayList<>();

    File zip;
    int consultaActual = 0;

    interface Fila {
        void leer(Map<String, String> f);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout pantalla = new LinearLayout(this);
        pantalla.setOrientation(LinearLayout.VERTICAL);
        pantalla.setFitsSystemWindows(true);
        pantalla.setPadding(12, 8, 12, 8);

        // Dibujo del autobús
        ImageView dibujo = new ImageView(this);
        dibujo.setImageResource(R.drawable.icono);
        dibujo.setScaleType(ImageView.ScaleType.FIT_CENTER);

        pantalla.addView(dibujo,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        110
                ));

        // Título
        TextView titulo = new TextView(this);
        titulo.setText("🚌 Transportes Vitoria");
        titulo.setTextSize(24);
        titulo.setGravity(android.view.Gravity.CENTER);
        titulo.setPadding(0, 8, 0, 12);
        pantalla.addView(titulo);

        // Buscador
        buscador = new EditText(this);
        buscador.setHint("🔎 Buscar parada de autobús");
        buscador.setSingleLine(true);
        pantalla.addView(buscador);

        // Botón para limpiar la búsqueda
        Button nuevaBusqueda = new Button(this);
        nuevaBusqueda.setText("🔄 Buscar otra parada");
        pantalla.addView(nuevaBusqueda);

        // Lista de resultados
        lista = new ListView(this);

        adaptador = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1
        );

        lista.setAdapter(adaptador);

        pantalla.addView(lista,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1
                ));

        // Información de la parada
        texto = new TextView(this);
        texto.setTextSize(17);
        texto.setPadding(20, 20, 20, 20);
        texto.setText("Descargando paradas...");

        ScrollView desplazamiento = new ScrollView(this);
        desplazamiento.setFillViewport(true);
        desplazamiento.addView(texto);

        pantalla.addView(desplazamiento,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        2
                ));

        setContentView(pantalla);

        // Buscar mientras escribes
        buscador.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void afterTextChanged(Editable e) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                filtrar(s.toString());
            }
        });

        // Seleccionar parada
        lista.setOnItemClickListener((p, v, pos, id) -> {

            if (pos >= ids.size()) return;

            String parada = ids.get(pos);

            mostrar(parada);

            adaptador.clear();
            ids.clear();

            // Ocultar teclado
            InputMethodManager teclado =
                    (InputMethodManager)
                            getSystemService(Context.INPUT_METHOD_SERVICE);

            if (teclado != null) {
                teclado.hideSoftInputFromWindow(
                        buscador.getWindowToken(), 0);
            }

            buscador.clearFocus();
        });

        // Volver a buscar
        nuevaBusqueda.setOnClickListener(v -> {
            buscador.setText("");
            buscador.requestFocus();

            texto.setText(
                    "🔎 Escribe el nombre de otra parada."
            );

            InputMethodManager teclado =
                    (InputMethodManager)
                            getSystemService(Context.INPUT_METHOD_SERVICE);

            if (teclado != null) {
                teclado.showSoftInput(
                        buscador,
                        InputMethodManager.SHOW_IMPLICIT
                );
            }
        });

        cargar();
    }

    // Descargar horarios
    void cargar() {

        new Thread(() -> {

            try {

                zip = new File(getFilesDir(), "bus.zip");

                if (!zip.exists() ||
                        System.currentTimeMillis() -
                                zip.lastModified() > 86400000L) {

                    File nuevo =
                            new File(getFilesDir(), "nuevo.zip");

                    try (
                            InputStream in =
                                    new URL(DATOS).openStream();

                            OutputStream out =
                                    new FileOutputStream(nuevo)
                    ) {

                        byte[] b = new byte[8192];
                        int n;

                        while ((n = in.read(b)) > 0) {
                            out.write(b, 0, n);
                        }
                    }

                    if (zip.exists()) {
                        zip.delete();
                    }

                    if (!nuevo.renameTo(zip)) {
                        throw new IOException(
                                "No se pudo guardar el archivo de horarios"
                        );
                    }
                }

                List<String[]> nuevas = new ArrayList<>();

                leer("stops.txt", f -> {

                    String id = f.get("stop_id");
                    String nombre = f.get("stop_name");

                    if (id != null && nombre != null) {
                        nuevas.add(new String[]{id, nombre});
                    }
                });

                runOnUiThread(() -> {

                    paradas = nuevas;

                    texto.setText(
                            "✅ Paradas cargadas.\n\n" +
                            "Busca una parada y tócala."
                    );

                    String ultima =
                            getPreferences(0)
                                    .getString("parada", null);

                    if (ultima != null) {
                        mostrar(ultima);
                    }
                });

            } catch (Exception e) {

                runOnUiThread(() ->
                        texto.setText(
                                "❌ Error al descargar horarios:\n" +
                                        e.getMessage()
                        )
                );
            }

        }).start();
    }

    // Filtrar paradas
    void filtrar(String s) {

        adaptador.clear();
        ids.clear();

        if (s.trim().length() < 2) {
            return;
        }

        String busqueda =
                s.toLowerCase(Locale.ROOT).trim();

        for (String[] p : paradas) {

            if (p[1].toLowerCase(Locale.ROOT)
                    .contains(busqueda)) {

                ids.add(p[0]);

                adaptador.add(
                        p[1] + " (" + p[0] + ")"
                );
            }
        }

        adaptador.notifyDataSetChanged();
    }

    // Mostrar horarios de una parada
    void mostrar(String parada) {

        final int consulta = ++consultaActual;

        getPreferences(0)
                .edit()
                .putString("parada", parada)
                .apply();

        texto.setText("🚌 Buscando horarios...");

        new Thread(() -> {

            try {

                TimeZone zona =
                        TimeZone.getTimeZone("Europe/Madrid");

                Calendar ahora =
                        Calendar.getInstance(zona);

                SimpleDateFormat formato =
                        new SimpleDateFormat(
                                "yyyyMMdd",
                                Locale.US
                        );

                formato.setTimeZone(zona);

                String hoy =
                        formato.format(ahora.getTime());

                String[] dias = {
                        "sunday",
                        "monday",
                        "tuesday",
                        "wednesday",
                        "thursday",
                        "friday",
                        "saturday"
                };

                String dia =
                        dias[ahora.get(Calendar.DAY_OF_WEEK) - 1];

                String hora =
                        String.format(
                                Locale.US,
                                "%02d:%02d:00",
                                ahora.get(Calendar.HOUR_OF_DAY),
                                ahora.get(Calendar.MINUTE)
                        );

                Set<String> servicios =
                        new HashSet<>();

                leer("calendar.txt", f -> {

                    String inicio = f.get("start_date");
                    String fin = f.get("end_date");

                    if ("1".equals(f.get(dia))
                            && inicio != null
                            && fin != null
                            && hoy.compareTo(inicio) >= 0
                            && hoy.compareTo(fin) <= 0) {

                        servicios.add(f.get("service_id"));
                    }
                });

                leer("calendar_dates.txt", f -> {

                    if (!hoy.equals(f.get("date"))) {
                        return;
                    }

                    if ("1".equals(f.get("exception_type"))) {
                        servicios.add(f.get("service_id"));
                    } else {
                        servicios.remove(f.get("service_id"));
                    }
                });

                Map<String, String> lineas =
                        new HashMap<>();

                leer("routes.txt", f ->
                        lineas.put(
                                f.get("route_id"),
                                f.get("route_short_name")
                        )
                );

                Map<String, String> viajes =
                        new HashMap<>();

                leer("trips.txt", f -> {

                    if (servicios.contains(f.get("service_id"))) {

                        String linea =
                                lineas.get(f.get("route_id"));

                        viajes.put(
                                f.get("trip_id"),
                                "Línea " + linea + " " +
                                        f.getOrDefault(
                                                "trip_headsign", ""
                                        )
                        );
                    }
                });

                List<String> salidas =
                        new ArrayList<>();

                leer("stop_times.txt", f -> {

                    if (!parada.equals(f.get("stop_id"))
                            || !viajes.containsKey(
                                    f.get("trip_id"))) {
                        return;
                    }

                    String h = f.get("departure_time");

                    if (h == null) return;

                    if (h.length() == 7) {
                        h = "0" + h;
                    }

                    if (h.length() == 8
                            && h.compareTo(hora) >= 0) {

                        salidas.add(
                                h.substring(0, 5) +
                                        "  " +
                                        viajes.get(f.get("trip_id"))
                        );
                    }
                });

                Collections.sort(salidas);

                String nombre = parada;

                for (String[] p : paradas) {

                    if (p[0].equals(parada)) {
                        nombre = p[1];
                        break;
                    }
                }

                String resultado =
                        "📍 " + nombre +
                        "\n\n🚌 Próximos autobuses" +
                        "\nSegún horario (no en directo)\n\n";

                if (salidas.isEmpty()) {

                    resultado +=
                            "No encuentro más salidas hoy.";

                } else {

                    resultado += String.join(
                            "\n\n",
                            salidas.subList(
                                    0,
                                    Math.min(8, salidas.size())
                            )
                    );
                }

                String finalResultado = resultado;

                runOnUiThread(() -> {
                    if (consulta == consultaActual) {
                        texto.setText(finalResultado);
                    }
                });

            } catch (Exception e) {

                runOnUiThread(() -> {
                    if (consulta == consultaActual) {
                        texto.setText(
                                "❌ Error al consultar horarios:\n" +
                                        e.getMessage()
                        );
                    }
                });
            }

        }).start();
    }

    // Leer archivos GTFS
    void leer(String nombre, Fila accion)
            throws IOException {

        try (ZipFile z = new ZipFile(zip)) {

            ZipEntry entrada = z.getEntry(nombre);

            if (entrada == null) {
                return;
            }

            try (BufferedReader r =
                         new BufferedReader(
                                 new InputStreamReader(
                                         z.getInputStream(entrada),
                                         "UTF-8"
                                 )
                         )) {

                String cabecera = r.readLine();

                if (cabecera == null) {
                    return;
                }

                List<String> columnas =
                        partir(cabecera.replace("\uFEFF", ""));

                String linea;

                while ((linea = r.readLine()) != null) {

                    List<String> valores =
                            partir(linea);

                    Map<String, String> f =
                            new HashMap<>();

                    for (int i = 0;
                         i < columnas.size()
                                 && i < valores.size();
                         i++) {

                        f.put(
                                columnas.get(i).trim(),
                                valores.get(i).trim()
                        );
                    }

                    accion.leer(f);
                }
            }
        }
    }

    // Separar columnas CSV
    List<String> partir(String linea) {

        List<String> partes =
                new ArrayList<>();

        StringBuilder actual =
                new StringBuilder();

        boolean comillas = false;

        for (int i = 0; i < linea.length(); i++) {

            char c = linea.charAt(i);

            if (c == '"') {

                if (comillas
                        && i + 1 < linea.length()
                        && linea.charAt(i + 1) == '"') {

                    actual.append('"');
                    i++;

                } else {
                    comillas = !comillas;
                }

            } else if (c == ',' && !comillas) {

                partes.add(actual.toString());
                actual.setLength(0);

            } else {

                actual.append(c);
            }
        }

        partes.add(actual.toString());

        return partes;
    }
}
