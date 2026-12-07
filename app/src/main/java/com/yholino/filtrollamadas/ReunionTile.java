package com.yholino.filtrollamadas;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Botón en los ajustes rápidos (barra de notificaciones): activa 1 hora de modo reunión. */
public class ReunionTile extends TileService {

    private static final int MINUTOS = 60;

    @Override
    public void onStartListening() {
        actualizar();
    }

    @Override
    public void onClick() {
        if (Store.reunionActiva(Store.prefs(this), System.currentTimeMillis())) {
            Store.terminarReunion(this);
        } else {
            Store.iniciarReunion(this, MINUTOS);
        }
        actualizar();
    }

    private void actualizar() {
        Tile t = getQsTile();
        if (t == null) return;
        long hasta = Store.prefs(this).getLong(Store.K_REUNION, 0);
        boolean activa = hasta > System.currentTimeMillis();
        t.setState(activa ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Modo reunión");
        t.setSubtitle(activa ? "hasta " + Store.hora(hasta) : "Apagado");
        t.updateTile();
    }
}
