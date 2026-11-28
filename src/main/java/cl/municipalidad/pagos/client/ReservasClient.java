package cl.municipalidad.pagos.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.core.ParameterizedTypeReference;
import java.util.List;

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

    public void confirmarReserva(Long idReserva, String orden) {
        restClientReservas.put()
                .uri("/api/v1/reservas/internal/{id}/confirmar-pago", idReserva)
                .header("X-Referencia-Pago", orden)
                .retrieve()
                .toBodilessEntity();
    }

    public List<Reserva> consultarReservas(Long usuario) {
        return restClientReservas.get()
                .uri("/api/v1/reservas/usuario/{id}", usuario)
                .retrieve()
                .body(new ParameterizedTypeReference<List<Reserva>>() {});
    }

    public record Reserva(Long idReserva, Long idCancha, String nombreCanchaForaneo, String estadoReserva, String cupon) {}
}
