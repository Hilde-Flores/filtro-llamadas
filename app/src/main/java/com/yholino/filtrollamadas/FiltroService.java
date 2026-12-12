package com.yholino.filtrollamadas;

import android.net.Uri;
import android.telecom.Call;
import android.telecom.CallScreeningService;

/**
 * Android llama a este servicio antes de que suene el teléfono,
 * solo para números que no están en tus contactos.
 */
public class FiltroService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        CallResponse.Builder respuesta = new CallResponse.Builder();

        if (details.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, respuesta.build());
            return;
        }

        Uri handle = details.getHandle();
        String raw = handle == null ? null : handle.getSchemeSpecificPart();

        boolean permitir;
        try {
            permitir = Store.decidir(this, raw);
        } catch (RuntimeException ex) {
            permitir = true; // ante cualquier error, nunca perder una llamada
        }

        if (!permitir) {
            respuesta.setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)        // queda en el registro de llamadas
                    // con la opción "avisarme" activa, Samsung muestra la llamada perdida
                    .setSkipNotification(!Store.avisarColgadas(this));
        }
        respondToCall(details, respuesta.build());
    }
}
