package cl.municipalidad.pagos.service;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

import cl.municipalidad.pagos.client.ReservasClient;
import cl.municipalidad.pagos.client.WebpayClient;
import cl.municipalidad.pagos.model.PagosModel;
import cl.municipalidad.pagos.model.WebpayIntento;
import cl.municipalidad.pagos.repository.PagosRepository;
import cl.municipalidad.pagos.repository.WebpayRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WebpayService {
    private final WebpayClient webpay;
    private final ReservasClient reservas;
    private final WebpayRepository intentos;
    private final PagosRepository pagos;

    @Value("${WEBPAY_TEST_ORIGIN:}")
    private String origen;
    @Value("${WEBPAY_TEST_AMOUNT:15000}")
    private int monto;
    @Value("${WEBPAY_TEST_COMMERCE_CODE:}")
    private String comercio;
    @Value("${WEBPAY_TEST_API_KEY:}")
    private String clave;

    public boolean habilitado() {
        return !origen.isBlank() && !comercio.isBlank() && !clave.isBlank();
    }

    public int consultarMonto() {
        return monto;
    }

    @Transactional
    public Inicio iniciar(Long idReserva, Long usuario, boolean reiniciar) {
        verificarConfiguracion();
        var historial = reservas.consultarReservas(usuario);
        var reserva = historial.stream()
                .filter(item -> idReserva.equals(item.idReserva()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada."));
        var bloques = reserva.carrito() == null ? java.util.List.of(reserva) : historial.stream()
                .filter(bloque -> reserva.carrito().equals(bloque.carrito())).toList();
        var ancla = bloques.stream().mapToLong(ReservasClient.Reserva::idReserva).min().orElseThrow();
        if (idReserva != ancla || bloques.stream().anyMatch(bloque -> !"PENDIENTE".equals(bloque.estadoReserva()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La reserva debe estar pendiente y vigente.");
        }

        var intento = intentos.bloquearReserva(idReserva).orElseGet(() -> {
            var nuevo = new WebpayIntento();
            nuevo.setReservaId(idReserva);
            nuevo.setUsuarioId(usuario);
            nuevo.setCanchaId(reserva.idCancha());
            nuevo.setNombreCancha(reserva.nombreCanchaForaneo() == null
                    ? "Cancha " + reserva.idCancha() : reserva.nombreCanchaForaneo());
            int descuento = Math.max("SANMIGUEL".equals(reserva.cupon()) ? 10 : 0, reservas.descuentoBeneficio());
            int total = 0;
            for (var bloque : bloques) {
                Integer precioBloque = bloque.precioBloque();
                if (precioBloque == null || precioBloque <= 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "La reserva no tiene una tarifa por cancha. Vuelve a reservar el bloque.");
                }
                total = Math.addExact(total, conDescuento(precioBloque, descuento));
                for (var implemento : bloque.implementos()) {
                    int precio = conDescuento(implemento.precioUnitario(), descuento);
                    total = Math.addExact(total, Math.multiplyExact(precio, implemento.cantidad()));
                }
            }
            nuevo.setDescuentoEquipamiento(descuento);
            nuevo.setMonto(total);
            return intentos.saveAndFlush(nuevo);
        });
        boolean renovar = intento.getToken() == null || intento.isRechazado();
        if (!renovar && (reiniciar || !intento.getIniciadoEn().plus(Duration.ofMinutes(5)).isAfter(Instant.now()))) {
            var estado = webpay.consultar(intento.getToken());
            if (estado != null && "AUTHORIZED".equals(estado.status())) {
                return new Inicio(null, null, intento.getOrden());
            }
            renovar = estado != null && ("FAILED".equals(estado.status()) || "REVERSED".equals(estado.status())
                    || reiniciar && "INITIALIZED".equals(estado.status()));
            if (!renovar) throw new ResponseStatusException(HttpStatus.CONFLICT, "Webpay todavía tiene una orden abierta para esta reserva.");
        }
        if (renovar) {
            String orden = "A" + UUID.randomUUID().toString().replace("-", "").substring(0, 25);
            intento.setOrden(orden);
            intento.setToken(webpay.iniciar(orden, intento.getMonto(),
                    origen + "/api/v1/pagos/webpay/retorno?orden=" + orden));
            intento.setIniciadoEn(Instant.now());
            intento.setRechazado(false);
        }
        return new Inicio(WebpayClient.FORMULARIO, intento.getToken(), null);
    }

    public URI retornar(String orden, String token) {
        verificarConfiguracion();
        boolean recibido = orden != null && token != null && intentos.findByOrden(orden)
                .filter(intento -> token.equals(intento.getToken())).isPresent();
        return URI.create(origen + "/carrito?webpay=" + (recibido ? orden : "cancelado"));
    }

    @Transactional
    public Confirmacion confirmar(String orden, Long usuario) {
        verificarConfiguracion();
        var intento = intentos.findByOrden(orden)
                .flatMap(item -> intentos.bloquearReserva(item.getReservaId()))
                .filter(item -> orden.equals(item.getOrden()) && usuario.equals(item.getUsuarioId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pago no encontrado."));
        if (intento.getPagoId() != null) return new Confirmacion(true);
        if (intento.isRechazado()) return new Confirmacion(false);

        var respuesta = webpay.confirmar(intento.getToken());
        if (respuesta == null || !orden.equals(respuesta.orden()) || !orden.equals(respuesta.sesion())
                || respuesta.amount() == null || respuesta.amount() != intento.getMonto()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "La respuesta de Webpay no coincide con la reserva.");
        }
        if (!"AUTHORIZED".equals(respuesta.status()) || !Integer.valueOf(0).equals(respuesta.codigo())) {
            if ("INITIALIZED".equals(respuesta.status())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Webpay aún no ha confirmado la transacción.");
            }
            intento.setRechazado(true);
            return new Confirmacion(false);
        }

        var pago = new PagosModel(null, intento.getMonto(), "PAGADO", intento.getCanchaId(),
                intento.getNombreCancha(), LocalDate.now(ZoneId.of("America/Santiago")));
        intento.setPagoId(pagos.saveAndFlush(pago).getId());
        try {
            if (intento.getMontoPorBloque() == null && intento.getDescuentoEquipamiento() != null) {
                reservas.confirmarReservaConTarifas(intento.getReservaId(), orden, intento.getDescuentoEquipamiento());
            } else if (intento.getDescuentoEquipamiento() != null) {
                reservas.confirmarReservaMixta(intento.getReservaId(), orden, intento.getMontoPorBloque(), intento.getDescuentoEquipamiento());
            }
            else if (intento.getMontoPorBloque() == null) reservas.confirmarReserva(intento.getReservaId(), orden);
            else reservas.confirmarReserva(intento.getReservaId(), orden, intento.getMontoPorBloque());
        } catch (HttpClientErrorException.Conflict error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Webpay aprobó el pago de prueba, pero la reserva ya no está vigente.");
        }
        return new Confirmacion(true);
    }

    private void verificarConfiguracion() {
        if (!habilitado()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Webpay de prueba no está configurado.");
        }
    }

    private int conDescuento(int precio, int porcentaje) {
        return precio - (int) Math.round(precio * (porcentaje / 100.0));
    }

    public record Inicio(String url, String token, String ordenConfirmada) {}
    public record Confirmacion(boolean aprobado) {}
}
