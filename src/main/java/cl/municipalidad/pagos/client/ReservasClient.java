package cl.municipalidad.pagos.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.core.ParameterizedTypeReference;
import java.util.List;

@Component
public class ReservasClient {

    private final RestClient restClientReservas;
    private final RestClient gateway;

    public ReservasClient(@Qualifier("restClientReservas") RestClient restClientReservas,
                          @Qualifier("restClientCancha") RestClient gateway) {
        this.restClientReservas = restClientReservas;
        this.gateway = gateway;
    }

    public int descuentoBeneficio() {
        try {
            var beneficio = gateway.get().uri("/api/v1/usuarios/solicitudes/descuento").retrieve().body(Beneficio.class);
            return beneficio == null ? 0 : beneficio.porcentaje();
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound anterior) {
            return 0;
        }
    }

    private record Beneficio(int porcentaje) {}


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

    public void confirmarReserva(Long idReserva, String orden, int montoPorBloque) {
        restClientReservas.put().uri("/api/v1/reservas/internal/{id}/confirmar-pago", idReserva)
                .header("X-Referencia-Pago", orden)
                .header("X-Monto-Por-Bloque", Integer.toString(montoPorBloque))
                .retrieve().toBodilessEntity();
    }

    public void confirmarReservaMixta(Long idReserva, String orden, int montoPorBloque, int descuento) {
        restClientReservas.put().uri("/api/v1/reservas/internal/{id}/confirmar-pago", idReserva)
                .header("X-Referencia-Pago", orden)
                .header("X-Monto-Por-Bloque", Integer.toString(montoPorBloque))
                .header("X-Descuento-Porcentaje", Integer.toString(descuento))
                .retrieve().toBodilessEntity();
    }

    public List<Reserva> consultarReservas(Long usuario) {
        return restClientReservas.get()
                .uri("/api/v1/reservas/usuario/{id}", usuario)
                .retrieve()
                .body(new ParameterizedTypeReference<List<Reserva>>() {});
    }

    public void confirmarReservaConTarifas(Long idReserva, String orden, int descuento) {
        restClientReservas.put().uri("/api/v1/reservas/internal/{id}/confirmar-pago", idReserva)
                .header("X-Referencia-Pago", orden)
                .header("X-Descuento-Porcentaje", Integer.toString(descuento))
                .retrieve().toBodilessEntity();
    }

    public record Implemento(int cantidad, int precioUnitario) {}

    public record Reserva(Long idReserva, Long idCancha, String nombreCanchaForaneo, String estadoReserva,
                          String cupon, String carrito, List<Implemento> implementos, Integer precioBloque) {
        public Reserva {
            if (implementos == null) implementos = List.of();
        }

        public Reserva(Long idReserva, Long idCancha, String nombreCanchaForaneo, String estadoReserva, String cupon, String carrito) {
            this(idReserva, idCancha, nombreCanchaForaneo, estadoReserva, cupon, carrito, List.of(), null);
        }
        public Reserva(Long idReserva, Long idCancha, String nombreCanchaForaneo, String estadoReserva, String cupon) {
            this(idReserva, idCancha, nombreCanchaForaneo, estadoReserva, cupon, null);
        }
    }
}
