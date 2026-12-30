package com.vitoria.transportes;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import java.io.*;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    static final String DATOS = "https://www.vitoria-gasteiz.org/we001/http/vgTransit/google_transit.zip";
    TextView texto;
    ArrayAdapter<String> adaptador;
    List<String[]> paradas = new ArrayList<>();
    List<String> ids = new ArrayList<>();
    File zip;

    interface Fila { void leer(Map<String, String> f); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout pantalla = new LinearLayout(this);
        pantalla.setOrientation(LinearLayout.VERTICAL);
        pantalla.setFitsSystemWindows(true);
        EditText buscador = new EditText(this);
        buscador.setHint("Escribe el nombre de la parada");
        texto = new TextView(this);
        texto.setTextSize(18);
        texto.setPadding(30, 20, 30, 20);
        texto.setText("Descargando paradas...");
        ListView lista = new ListView(this);
        adaptador = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        lista.setAdapter(adaptador);
        pantalla.addView(buscador);
        pantalla.addView(texto);
        pantalla.addView(lista);
        setContentView(pantalla);

        buscador.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { filtrar(s.toString()); }
        });
        lista.setOnItemClickListener((p, v, pos, id) -> mostrar(ids.get(pos)));
        cargar();
    }

    void cargar() {
        new Thread(() -> {
            try {
                zip = new File(getFilesDir(), "bus.zip");
                if (!zip.exists() || System.currentTimeMillis() - zip.lastModified() > 86400000L) {
                    File nuevo = new File(getFilesDir(), "nuevo.zip");
                    try (InputStream in = new URL(DATOS).openStream();
                         OutputStream out = new FileOutputStream(nuevo)) {
                        byte[] b = new byte[8192];
                        int n;
                        while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    }
                    nuevo.renameTo(zip);
                }
                List<String[]> nuevas = new ArrayList<>();
                leer("stops.txt", f -> nuevas.add(new String[]{f.get("stop_id"), f.get("stop_name")}));
                runOnUiThread(() -> {
                    paradas = nuevas;
                    texto.setText("Busca tu parada y tócala");
                    String ultima = getPreferences(0).getString("parada", null);
                    if (ultima != null) mostrar(ultima);
                });
            } catch (Exception e) {
                runOnUiThread(() -> texto.setText("Error: " + e));
            }
        }).start();
    }

    void filtrar(String s) {
        adaptador.clear();
        ids.clear();
        if (s.length() < 2) return;
        for (String[] p : paradas) {
            if (p[1].toLowerCase().contains(s.toLowerCase())) {
                ids.add(p[0]);
                adaptador.add(p[1] + " (" + p[0] + ")");
            }
        }
    }

    void mostrar(String parada) {
        getPreferences(0).edit().putString("parada", parada).apply();
        adaptador.clear();
        ids.clear();
        texto.setText("Buscando horarios...");
        new Thread(() -> {
            try {
                TimeZone zona = TimeZone.getTimeZone("Europe/Madrid");
                Calendar ahora = Calendar.getInstance(zona);
                SimpleDateFormat formato = new SimpleDateFormat("yyyyMMdd", Locale.US);
                formato.setTimeZone(zona);
                String hoy = formato.format(ahora.getTime());
                String[] dias = {"sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"};
                String dia = dias[ahora.get(Calendar.DAY_OF_WEEK) - 1];
                String hora = String.format(Locale.US, "%02d:%02d:00",
                        ahora.get(Calendar.HOUR_OF_DAY), ahora.get(Calendar.MINUTE));

                Set<String> servicios = new HashSet<>();
                leer("calendar.txt", f -> {
                    if ("1".equals(f.get(dia)) && hoy.compareTo(f.get("start_date")) >= 0
                            && hoy.compareTo(f.get("end_date")) <= 0) servicios.add(f.get("service_id"));
                });
                leer("calendar_dates.txt", f -> {
                    if (!hoy.equals(f.get("date"))) return;
                    if ("1".equals(f.get("exception_type"))) servicios.add(f.get("service_id"));
                    else servicios.remove(f.get("service_id"));
                });
                Map<String, String> lineas = new HashMap<>();
                leer("routes.txt", f -> lineas.put(f.get("route_id"), f.get("route_short_name")));
                Map<String, String> viajes = new HashMap<>();
                leer("trips.txt", f -> {
                    if (servicios.contains(f.get("service_id")))
                        viajes.put(f.get("trip_id"), "Línea " + lineas.get(f.get("route_id"))
                                + " " + f.getOrDefault("trip_headsign", ""));
                });
                List<String> salidas = new ArrayList<>();
                leer("stop_times.txt", f -> {
                    if (!parada.equals(f.get("stop_id")) || !viajes.containsKey(f.get("trip_id"))) return;
                    String h = f.get("departure_time");
                    if (h.length() == 7) h = "0" + h;
                    if (h.length() == 8 && h.compareTo(hora) >= 0)
                        salidas.add(h.substring(0, 5) + "  " + viajes.get(f.get("trip_id")));
                });
                Collections.sort(salidas);
                String nombre = parada;
                for (String[] p : paradas) if (p[0].equals(parada)) nombre = p[1];
                String resultado = nombre + "\nSegún horario (no en directo)\n\n"
                        + (salidas.isEmpty() ? "No encuentro más salidas hoy"
                        : String.join("\n", salidas.subList(0, Math.min(8, salidas.size()))));
                runOnUiThread(() -> texto.setText(resultado));
            } catch (Exception e) {
                runOnUiThread(() -> texto.setText("Error: " + e));
            }
        }).start();
    }

    void leer(String nombre, Fila accion) throws IOException {
        try (ZipFile z = new ZipFile(zip)) {
            ZipEntry entrada = z.getEntry(nombre);
            if (entrada == null) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(entrada), "UTF-8"));
            List<String> columnas = partir(r.readLine().replace("\uFEFF", ""));
            String linea;
            while ((linea = r.readLine()) != null) {
                List<String> valores = partir(linea);
                Map<String, String> f = new HashMap<>();
                for (int i = 0; i < columnas.size() && i < valores.size(); i++)
                    f.put(columnas.get(i).trim(), valores.get(i).trim());
                accion.leer(f);
            }
        }
    }

    List<String> partir(String linea) {
        List<String> partes = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean comillas = false;
        for (char c : linea.toCharArray()) {
            if (c == '"') comillas = !comillas;
            else if (c == ',' && !comillas) {
                partes.add(actual.toString());
                actual.setLength(0);
            } else actual.append(c);
        }
        partes.add(actual.toString());
        return partes;
    }
}
