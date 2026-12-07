package com.yholino.filtrollamadas;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Guarda cuándo llamó cada número desconocido y decide si la llamada pasa. */
final class Store {
    static final String PREFS = "filtro";
    static final String K_ACTIVO = "activo";
    static final String K_VENTANA = "ventana_min";
    static final String K_LOG = "log";
    private static final String PREFIJO = "n_";
    private static final int MAX_LINEAS_LOG = 60;
    private static final long UN_DIA = 24L * 60 * 60 * 1000;

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Deja solo dígitos y usa los últimos 9 (celular peruano), así +51 987... y 987... son el mismo. */
    static String normalizar(String raw) {
        if (raw == null) return "privado";
        String d = raw.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return "privado";
        if (d.length() > 9) d = d.substring(d.length() - 9);
        return d;
    }

    /**
     * Devuelve true si la llamada debe sonar.
     * 1.ª llamada de un número desconocido: se cuelga y se anota la hora.
     * 2.ª llamada del mismo número dentro de la ventana: pasa.
     */
    static synchronized boolean registrarYDecidir(Context c, String numero) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(K_ACTIVO, true)) return true;

        long ahora = System.currentTimeMillis();
        long ventana = p.getInt(K_VENTANA, 10) * 60_000L;
        long anterior = p.getLong(PREFIJO + numero, 0);

        SharedPreferences.Editor e = p.edit();
        limpiarViejos(p, e, ahora);

        boolean permitir = anterior > 0 && (ahora - anterior) <= ventana;
        if (permitir) {
            e.remove(PREFIJO + numero);
            agregarLog(p, e, ahora, numero, "PASÓ (2.ª llamada)");
        } else {
            e.putLong(PREFIJO + numero, ahora);
            agregarLog(p, e, ahora, numero, "COLGADA");
        }
        e.commit();
        return permitir;
    }

    private static void limpiarViejos(SharedPreferences p, SharedPreferences.Editor e, long ahora) {
        for (Map.Entry<String, ?> en : p.getAll().entrySet()) {
            if (en.getKey().startsWith(PREFIJO) && en.getValue() instanceof Long
                    && ahora - (Long) en.getValue() > UN_DIA) {
                e.remove(en.getKey());
            }
        }
    }

    private static void agregarLog(SharedPreferences p, SharedPreferences.Editor e,
                                   long t, String numero, String accion) {
        String hora = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(new Date(t));
        String linea = hora + "  " + numero + "  →  " + accion;
        String previo = p.getString(K_LOG, "");
        String nuevo = previo.isEmpty() ? linea : linea + "\n" + previo;
        String[] lineas = nuevo.split("\n");
        if (lineas.length > MAX_LINEAS_LOG) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < MAX_LINEAS_LOG; i++) {
                if (i > 0) sb.append('\n');
                sb.append(lineas[i]);
            }
            nuevo = sb.toString();
        }
        e.putString(K_LOG, nuevo);
    }
}
