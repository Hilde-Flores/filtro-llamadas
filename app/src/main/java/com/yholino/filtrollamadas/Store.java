package com.yholino.filtrollamadas;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Datos de la app y la lógica que decide si una llamada desconocida suena o se cuelga. */
final class Store {
    static final String PREFS = "filtro";
    static final String K_ACTIVO = "activo";
    static final String K_VENTANA = "ventana_min";
    static final String K_LOG = "log2";
    static final String K_BLANCA = "blanca";
    static final String K_NEGRA = "negra";
    static final String K_REUNION = "reunion_hasta";
    static final String K_OCULTOS = "bloq_ocultos";
    static final String K_500 = "bloq_500";
    static final String K_EXTRANJ = "bloq_extranjeros";
    static final String K_DIA = "cnt_dia";
    static final String K_COLG = "cnt_colgadas";
    static final String K_PAS = "cnt_pasaron";

    static final String PRIVADO = "privado";
    private static final String PREFIJO = "n_";
    private static final int MAX_LOG = 80;
    // un primer intento se recuerda 30 días: la 2.ª llamada puede llegar mucho después
    private static final long UN_DIA = 30L * 24 * 60 * 60 * 1000;

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- números ----------

    /** Solo dígitos, últimos 9 (celular peruano): +51 987… y 987… cuentan como el mismo. */
    static String normalizar(String raw) {
        if (raw == null) return PRIVADO;
        String d = raw.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return PRIVADO;
        if (d.length() > 9) d = d.substring(d.length() - 9);
        return d;
    }

    static boolean esExtranjero(String raw) {
        if (raw == null) return false;
        String r = raw.trim();
        if (r.startsWith("+")) return !r.startsWith("+51");
        if (r.startsWith("00")) return !r.startsWith("0051");
        return false;
    }

    /** Serie 500 que el MTC asignó a llamadas comerciales (DS 018-2026-MTC). */
    static boolean esPrefijo500(String raw) {
        if (raw == null) return false;
        String d = raw.replaceAll("[^0-9]", "");
        if (d.startsWith("51") && d.length() > 9) d = d.substring(2);
        return d.startsWith("500");
    }

    // ---------- listas ----------

    static Set<String> lista(SharedPreferences p, String clave) {
        return new HashSet<>(p.getStringSet(clave, Collections.<String>emptySet()));
    }

    static List<String> listaOrdenada(Context c, String clave) {
        List<String> l = new ArrayList<>(lista(prefs(c), clave));
        Collections.sort(l);
        return l;
    }

    /** Agrega a una lista y lo quita de la otra (un número no puede estar en ambas). */
    static synchronized void agregarALista(Context c, String clave, String numero) {
        SharedPreferences p = prefs(c);
        String otra = K_BLANCA.equals(clave) ? K_NEGRA : K_BLANCA;
        Set<String> s = lista(p, clave);
        Set<String> o = lista(p, otra);
        s.add(numero);
        o.remove(numero);
        p.edit().putStringSet(clave, s).putStringSet(otra, o).apply();
    }

    static synchronized void quitarDeLista(Context c, String clave, String numero) {
        SharedPreferences p = prefs(c);
        Set<String> s = lista(p, clave);
        s.remove(numero);
        p.edit().putStringSet(clave, s).apply();
    }

    // ---------- modo reunión ----------

    static boolean reunionActiva(SharedPreferences p, long ahora) {
        return p.getLong(K_REUNION, 0) > ahora;
    }

    static void iniciarReunion(Context c, int minutos) {
        prefs(c).edit().putLong(K_REUNION, System.currentTimeMillis() + minutos * 60_000L).apply();
    }

    static void terminarReunion(Context c) {
        prefs(c).edit().putLong(K_REUNION, 0).apply();
    }

    static String hora(long t) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t));
    }

    // ---------- decisión ----------

    /** Devuelve true si la llamada debe sonar. Se usa solo para números que no están en contactos. */
    static synchronized boolean decidir(Context c, String raw) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(K_ACTIVO, true)) return true;

        String num = normalizar(raw);
        long ahora = System.currentTimeMillis();
        SharedPreferences.Editor e = p.edit();
        limpiarViejos(p, e, ahora);

        boolean permitir = false;
        String motivo;

        if (lista(p, K_BLANCA).contains(num)) {
            permitir = true;
            motivo = "PASÓ (permitido siempre)";
        } else if (lista(p, K_NEGRA).contains(num)) {
            motivo = "COLGADA (bloqueado siempre)";
        } else if (PRIVADO.equals(num) && p.getBoolean(K_OCULTOS, false)) {
            motivo = "COLGADA (número oculto)";
        } else if (esPrefijo500(raw) && p.getBoolean(K_500, true)) {
            motivo = "COLGADA (publicidad 500)";
        } else if (esExtranjero(raw) && p.getBoolean(K_EXTRANJ, false)) {
            motivo = "COLGADA (extranjero)";
        } else if (reunionActiva(p, ahora)) {
            motivo = "COLGADA (modo reunión)";
        } else {
            long minimo = minimoSegundos(p) * 1000L;
            long maximo = maximoSegundos(p) * 1000L;   // 0 = sin límite
            long anterior = p.getLong(PREFIJO + num, 0);
            if (anterior <= 0) {
                motivo = "COLGADA (1.ª llamada)";
                e.putLong(PREFIJO + num, ahora);
            } else {
                long dt = ahora - anterior;
                if (dt < minimo) {
                    // remarcó demasiado rápido (típico de robots): se cuelga y se reinicia la cuenta
                    motivo = "COLGADA (remarcó a los " + duracion(dt) + ", muy rápido)";
                    e.putLong(PREFIJO + num, ahora);
                } else if (maximo > 0 && dt > maximo) {
                    motivo = "COLGADA (volvió a los " + duracion(dt) + ", fuera de tiempo)";
                    e.putLong(PREFIJO + num, ahora);
                } else {
                    permitir = true;
                    motivo = "PASÓ (volvió a llamar a los " + duracion(dt) + ")";
                    e.remove(PREFIJO + num);
                }
            }
        }

        contar(p, e, ahora, permitir);
        agregarLog(p, e, ahora, num, motivo);
        e.commit();
        return permitir;
    }

    // ---------- tiempo para la 2.ª llamada ----------

    static final String K_MIN_SEG = "min_seg";
    static final String K_MAX_SEG = "max_seg";
    static final String K_AVISAR = "avisar_colgadas";
    static final int MIN_DEFECTO_SEG = 3;
    static final int MAX_DEFECTO_SEG = 0;   // sin límite

    /** La 2.ª llamada entra solo si llega al menos estos segundos después de la anterior. */
    static int minimoSegundos(SharedPreferences p) {
        return Math.max(0, p.getInt(K_MIN_SEG, MIN_DEFECTO_SEG));
    }

    /** Límite superior en segundos; 0 = sin límite (entra a la hora que sea). */
    static int maximoSegundos(SharedPreferences p) {
        return Math.max(0, p.getInt(K_MAX_SEG, MAX_DEFECTO_SEG));
    }

    static void guardarMinimo(Context c, int segundos) {
        prefs(c).edit().putInt(K_MIN_SEG, Math.max(0, segundos)).apply();
    }

    static void guardarMaximo(Context c, int segundos) {
        prefs(c).edit().putInt(K_MAX_SEG, Math.max(0, segundos)).apply();
    }

    static boolean avisarColgadas(Context c) {
        return prefs(c).getBoolean(K_AVISAR, false);
    }

    /** 45000 → "45 s", 150000 → "2 min 30 s", 5400000 → "1 h 30 min". */
    static String duracion(long ms) {
        long s = Math.max(0, Math.round(ms / 1000.0));
        if (s < 60) return s + " s";
        long m = s / 60, rs = s % 60;
        if (m < 60) return rs == 0 ? m + " min" : m + " min " + rs + " s";
        long h = m / 60, rm = m % 60;
        return rm == 0 ? h + " h" : h + " h " + rm + " min";
    }

    // ---------- contadores e historial ----------

    private static String dia(long t) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(t));
    }

    private static void contar(SharedPreferences p, SharedPreferences.Editor e, long ahora, boolean permitir) {
        String hoy = dia(ahora);
        int colg = p.getInt(K_COLG, 0);
        int pas = p.getInt(K_PAS, 0);
        if (!hoy.equals(p.getString(K_DIA, ""))) {
            colg = 0;
            pas = 0;
            e.putString(K_DIA, hoy);
        }
        if (permitir) pas++; else colg++;
        e.putInt(K_COLG, colg).putInt(K_PAS, pas);
    }

    /** {colgadas, pasaron} de hoy. */
    static int[] contadoresHoy(Context c) {
        SharedPreferences p = prefs(c);
        if (!dia(System.currentTimeMillis()).equals(p.getString(K_DIA, ""))) return new int[]{0, 0};
        return new int[]{p.getInt(K_COLG, 0), p.getInt(K_PAS, 0)};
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
                                   long t, String numero, String motivo) {
        String linea = t + "|" + numero + "|" + motivo;
        String previo = p.getString(K_LOG, "");
        String[] viejas = previo.isEmpty() ? new String[0] : previo.split("\n");
        StringBuilder sb = new StringBuilder(linea);
        for (int i = 0; i < viejas.length && i < MAX_LOG - 1; i++) sb.append('\n').append(viejas[i]);
        e.putString(K_LOG, sb.toString());
    }

    /** Cada elemento: {texto para mostrar, número}. */
    static List<String[]> historial(Context c) {
        List<String[]> out = new ArrayList<>();
        String s = prefs(c).getString(K_LOG, "");
        if (s.isEmpty()) return out;
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
        for (String linea : s.split("\n")) {
            String[] partes = linea.split("\\|", 3);
            if (partes.length < 3) continue;
            try {
                String fecha = f.format(new Date(Long.parseLong(partes[0])));
                out.add(new String[]{fecha + "  " + partes[1] + "\n" + partes[2], partes[1]});
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    static void borrarHistorial(Context c) {
        prefs(c).edit().putString(K_LOG, "").apply();
    }
}
