package com.yholino.filtrollamadas;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_ROL = 1;
    private static final int[] VENTANAS = {3, 5, 10, 15, 30};

    private TextView estado;
    private TextView log;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences p = Store.prefs(this);
        int pad = dp(20);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText("Filtro de 2 llamadas");
        titulo.setTextSize(22);
        raiz.addView(titulo);

        TextView ayuda = new TextView(this);
        ayuda.setText("La 1.ª llamada de un número que no está en tus contactos se cuelga sola. "
                + "Si el mismo número vuelve a llamar dentro del tiempo elegido, entra normal. "
                + "Tus contactos nunca se filtran.");
        ayuda.setPadding(0, dp(8), 0, dp(12));
        raiz.addView(ayuda);

        estado = new TextView(this);
        estado.setTextSize(16);
        raiz.addView(estado);

        Button activar = new Button(this);
        activar.setText("Dar permiso (app de identificación y spam)");
        activar.setOnClickListener(v -> pedirRol());
        raiz.addView(activar);

        Switch encendido = new Switch(this);
        encendido.setText("Filtro encendido");
        encendido.setChecked(p.getBoolean(Store.K_ACTIVO, true));
        encendido.setPadding(0, dp(12), 0, dp(12));
        encendido.setOnCheckedChangeListener((b, on) ->
                p.edit().putBoolean(Store.K_ACTIVO, on).apply());
        raiz.addView(encendido);

        TextView lblVentana = new TextView(this);
        lblVentana.setText("Dejar pasar la 2.ª llamada si llega dentro de:");
        raiz.addView(lblVentana);

        RadioGroup grupo = new RadioGroup(this);
        grupo.setOrientation(RadioGroup.HORIZONTAL);
        int actual = p.getInt(Store.K_VENTANA, 10);
        for (int min : VENTANAS) {
            RadioButton rb = new RadioButton(this);
            rb.setId(min);
            rb.setText(min + " min ");
            grupo.addView(rb);
            if (min == actual) rb.setChecked(true);
        }
        grupo.setOnCheckedChangeListener((g, id) ->
                p.edit().putInt(Store.K_VENTANA, id).apply());
        raiz.addView(grupo);

        Button borrar = new Button(this);
        borrar.setText("Borrar historial");
        borrar.setOnClickListener(v -> {
            p.edit().putString(Store.K_LOG, "").apply();
            refrescar();
        });
        raiz.addView(borrar);

        TextView lblLog = new TextView(this);
        lblLog.setText("Últimas llamadas filtradas:");
        lblLog.setPadding(0, dp(12), 0, dp(4));
        raiz.addView(lblLog);

        log = new TextView(this);
        log.setTextIsSelectable(true);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        raiz.addView(log);

        ScrollView sv = new ScrollView(this);
        sv.addView(raiz);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refrescar();
    }

    private void pedirRol() {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Este teléfono no permite apps de filtrado", Toast.LENGTH_LONG).show();
            return;
        }
        if (rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Ya está activo", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), REQ_ROL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        refrescar();
    }

    private void refrescar() {
        RoleManager rm = getSystemService(RoleManager.class);
        boolean activo = rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        estado.setText(activo ? "Estado: permiso concedido ✔" : "Estado: falta dar permiso ✘");
        String texto = Store.prefs(this).getString(Store.K_LOG, "");
        log.setText(texto.isEmpty() ? "(sin registros todavía)" : texto);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
