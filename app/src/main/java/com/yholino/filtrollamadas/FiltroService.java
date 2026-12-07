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
        String numero = Store.normalizar(handle == null ? null : handle.getSchemeSpecificPart());

        if (!Store.registrarYDecidir(this, numero)) {
            respuesta.setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)        // queda en el registro de llamadas
                    .setSkipNotification(true);   // sin notificación de llamada perdida
        }
        respondToCall(details, respuesta.build());
    }
}
