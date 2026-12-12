package com.yholino.filtrollamadas;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_ROL = 1;
    private static final int[] MINIMOS_SEG = {0, 3, 5, 10, 15};
    private static final int[] MAXIMOS_SEG = {0, 60, 300, 1800, 3600, 86400};

    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scroll = new ScrollView(this);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        construir();
    }

    // ================= interfaz =================

    private void construir() {
        int y = scroll.getScrollY();
        SharedPreferences p = Store.prefs(this);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(20), dp(20), dp(20), dp(40));

        TextView titulo = texto("Filtro de 2 llamadas", 24);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        r.addView(titulo);
        r.addView(texto("La 1.ª llamada de un número que no está en tus contactos se cuelga sola; "
                + "si vuelve a llamar después de unos segundos, entra. Tus contactos nunca se filtran.", 14));

        // --- estado ---
        boolean conPermiso = tienePermiso();
        int[] cnt = Store.contadoresHoy(this);
        TextView estado = texto((conPermiso ? "✔ Permiso concedido" : "✘ Falta dar permiso")
                + "\nHoy: " + cnt[0] + " colgadas · " + cnt[1] + " pasaron", 16);
        estado.setPadding(0, dp(12), 0, dp(4));
        r.addView(estado);
        if (!conPermiso) {
            r.addView(boton("Dar permiso (app de identificación y spam)", v -> pedirRol()));
        }

        Switch encendido = interruptor("Filtro encendido", p.getBoolean(Store.K_ACTIVO, true),
                on -> p.edit().putBoolean(Store.K_ACTIVO, on).apply());
        r.addView(encendido);

        // --- modo reunión ---
        r.addView(seccion("Modo reunión"));
        long hasta = p.getLong(Store.K_REUNION, 0);
        boolean reunion = hasta > System.currentTimeMillis();
        r.addView(texto(reunion
                ? "ACTIVO hasta las " + Store.hora(hasta) + ": se cuelgan TODAS las llamadas de desconocidos, "
                + "aunque llamen dos veces. Tus contactos siguen entrando."
                : "Cuelga todas las llamadas de desconocidos durante un tiempo, aunque insistan. "
                + "También puedes activarlo desde los ajustes rápidos (botón \"Modo reunión\").", 14));
        LinearLayout filaR = fila();
        if (reunion) {
            filaR.addView(boton("Terminar ahora", v -> { Store.terminarReunion(this); construir(); }));
        } else {
            for (int m : new int[]{30, 60, 120}) {
                String et = m < 60 ? m + " min" : (m / 60) + " h";
                filaR.addView(boton(et, v -> { Store.iniciarReunion(this, m); construir(); }));
            }
        }
        r.addView(filaR);

        // --- ventana ---
        r.addView(seccion("Cuándo dejar pasar la 2.ª llamada"));
        int min = Store.minimoSegundos(p);
        int max = Store.maximoSegundos(p);
        r.addView(texto("Entra si el mismo número vuelve a llamar al menos " + min + " s después"
                + (max == 0 ? ", a la hora que sea." : " y antes de " + Store.duracion(max * 1000L) + ".")
                + " Si remarca más rápido (típico de robots), se vuelve a colgar.", 14));

        r.addView(texto("Espera mínima:", 14));
        r.addView(selector(MINIMOS_SEG, min, s -> s + " s", s -> { Store.guardarMinimo(this, s); construir(); }));
        LinearLayout filaT = fila();
        EditText otro = new EditText(this);
        otro.setHint("Otro (segundos)");
        otro.setInputType(InputType.TYPE_CLASS_NUMBER);
        otro.setEms(7);
        filaT.addView(otro);
        filaT.addView(boton("Guardar", v -> {
            try {
                int s = Integer.parseInt(otro.getText().toString().trim());
                if (s < 0 || s > 3600) throw new NumberFormatException();
                Store.guardarMinimo(this, s);
                construir();
            } catch (NumberFormatException ex) {
                Toast.makeText(this, "Escribe segundos entre 0 y 3600", Toast.LENGTH_SHORT).show();
            }
        }));
        r.addView(filaT);

        r.addView(texto("Límite máximo:", 14));
        r.addView(selector(MAXIMOS_SEG, max, s -> s == 0 ? "Sin límite" : Store.duracion(s * 1000L),
                s -> { Store.guardarMaximo(this, s); construir(); }));

        r.addView(interruptor("Avisarme de las llamadas colgadas (como llamada perdida)",
                p.getBoolean(Store.K_AVISAR, false),
                on -> p.edit().putBoolean(Store.K_AVISAR, on).apply()));

        // --- opciones ---
        r.addView(seccion("Bloquear siempre (sin segunda oportunidad)"));
        r.addView(interruptor("Números ocultos / privados", p.getBoolean(Store.K_OCULTOS, false),
                on -> p.edit().putBoolean(Store.K_OCULTOS, on).apply()));
        r.addView(interruptor("Publicidad con prefijo 500 (desde 2027)", p.getBoolean(Store.K_500, true),
                on -> p.edit().putBoolean(Store.K_500, on).apply()));
        r.addView(interruptor("Números del extranjero (no +51)", p.getBoolean(Store.K_EXTRANJ, false),
                on -> p.edit().putBoolean(Store.K_EXTRANJ, on).apply()));

        // --- listas ---
        r.addView(seccion("Mis listas"));
        r.addView(texto("Permitidos: entran a la primera (ej. delivery, clientes). "
                + "Bloqueados: nunca entran.", 14));
        EditText nuevo = new EditText(this);
        nuevo.setHint("Número (ej. 987654321)");
        nuevo.setInputType(InputType.TYPE_CLASS_PHONE);
        r.addView(nuevo);
        LinearLayout filaL = fila();
        filaL.addView(boton("+ Permitir", v -> agregarDesdeCampo(nuevo, Store.K_BLANCA)));
        filaL.addView(boton("+ Bloquear", v -> agregarDesdeCampo(nuevo, Store.K_NEGRA)));
        r.addView(filaL);
        LinearLayout filaV = fila();
        filaV.addView(boton("Permitidos (" + Store.listaOrdenada(this, Store.K_BLANCA).size() + ")",
                v -> verLista(Store.K_BLANCA, "Permitidos siempre")));
        filaV.addView(boton("Bloqueados (" + Store.listaOrdenada(this, Store.K_NEGRA).size() + ")",
                v -> verLista(Store.K_NEGRA, "Bloqueados siempre")));
        r.addView(filaV);

        // --- historial ---
        r.addView(seccion("Historial (toca un número para más opciones)"));
        List<String[]> hist = Store.historial(this);
        if (hist.isEmpty()) {
            r.addView(texto("(sin registros todavía)", 14));
        } else {
            for (String[] h : hist) {
                TextView t = texto(h[0], 14);
                t.setPadding(0, dp(8), 0, dp(8));
                t.setOnClickListener(v -> opcionesNumero(h[1]));
                r.addView(t);
            }
            r.addView(boton("Borrar historial", v -> { Store.borrarHistorial(this); construir(); }));
        }

        scroll.removeAllViews();
        scroll.addView(r);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // ================= acciones =================

    private void agregarDesdeCampo(EditText campo, String clave) {
        String num = Store.normalizar(campo.getText().toString());
        if (Store.PRIVADO.equals(num) || num.length() < 6) {
            Toast.makeText(this, "Escribe un número válido", Toast.LENGTH_SHORT).show();
            return;
        }
        Store.agregarALista(this, clave, num);
        Toast.makeText(this, num + (Store.K_BLANCA.equals(clave) ? " permitido" : " bloqueado"),
                Toast.LENGTH_SHORT).show();
        construir();
    }

    private void verLista(String clave, String titulo) {
        List<String> l = Store.listaOrdenada(this, clave);
        if (l.isEmpty()) {
            Toast.makeText(this, "La lista está vacía", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = l.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(titulo + " — toca para quitar")
                .setItems(items, (d, i) -> new AlertDialog.Builder(this)
                        .setMessage("¿Quitar " + items[i] + " de la lista?")
                        .setPositiveButton("Quitar", (d2, w) -> {
                            Store.quitarDeLista(this, clave, items[i]);
                            construir();
                        })
                        .setNegativeButton("Cancelar", null)
                        .show())
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private void opcionesNumero(String num) {
        if (Store.PRIVADO.equals(num)) {
            Toast.makeText(this, "Número oculto: no hay opciones", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] ops = {"Permitir siempre", "Bloquear siempre", "Llamar", "Copiar número"};
        new AlertDialog.Builder(this)
                .setTitle(num)
                .setItems(ops, (d, i) -> {
                    switch (i) {
                        case 0:
                            Store.agregarALista(this, Store.K_BLANCA, num);
                            Toast.makeText(this, num + " permitido", Toast.LENGTH_SHORT).show();
                            break;
                        case 1:
                            Store.agregarALista(this, Store.K_NEGRA, num);
                            Toast.makeText(this, num + " bloqueado", Toast.LENGTH_SHORT).show();
                            break;
                        case 2:
                            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + num)));
                            break;
                        case 3:
                            ClipboardManager cm = getSystemService(ClipboardManager.class);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("número", num));
                            Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
                            break;
                    }
                    construir();
                })
                .show();
    }

    private boolean tienePermiso() {
        RoleManager rm = getSystemService(RoleManager.class);
        return rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    private void pedirRol() {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Este teléfono no permite apps de filtrado", Toast.LENGTH_LONG).show();
            return;
        }
        startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), REQ_ROL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        construir();
    }

    // ================= ayudas de interfaz =================

    private interface Etiqueta { String de(int valor); }
    private interface AlElegir { void elegido(int valor); }

    /** Fila desplazable de opciones; marca la que coincide con el valor actual. */
    private View selector(int[] valores, int actual, Etiqueta et, AlElegir al) {
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(RadioGroup.HORIZONTAL);
        for (int v : valores) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(et.de(v) + "  ");
            g.addView(rb);
            if (v == actual) rb.setChecked(true);
            rb.setOnClickListener(x -> al.elegido(v));
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(g);
        return hs;
    }

    private interface AlCambiar { void cambio(boolean on); }

    private TextView texto(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        return t;
    }

    private TextView seccion(String s) {
        TextView t = texto(s, 17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(4));
        return t;
    }

    private Button boton(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private Switch interruptor(String s, boolean valor, AlCambiar l) {
        Switch sw = new Switch(this);
        sw.setText(s);
        sw.setTextSize(15);
        sw.setChecked(valor);
        sw.setPadding(0, dp(8), 0, dp(8));
        sw.setOnCheckedChangeListener((b, on) -> l.cambio(on));
        return sw;
    }

    private LinearLayout fila() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.HORIZONTAL);
        return f;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
