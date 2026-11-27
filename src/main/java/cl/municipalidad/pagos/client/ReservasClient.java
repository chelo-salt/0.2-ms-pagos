package cl.municipalidad.pagos.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ReservasClient {

    private final RestClient restClientReservas;

    public ReservasClient(@Qualifier("restClientReservas") RestClient restClientReservas) {
        this.restClientReservas = restClientReservas;
    }


    public void confirmarReserva(Long idReserva) {
        restClientReservas.put()
                .uri("/api/v1/reservas/internal/{id}/confirmar-pago", idReserva)
                .retrieve()
                .toBodilessEntity();
    }
}
