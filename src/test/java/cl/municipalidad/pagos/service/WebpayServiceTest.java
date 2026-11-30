package cl.municipalidad.pagos.service;

import java.util.Optional;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import cl.municipalidad.pagos.client.ReservasClient;
import cl.municipalidad.pagos.client.WebpayClient;
import cl.municipalidad.pagos.model.PagosModel;
import cl.municipalidad.pagos.model.WebpayIntento;
import cl.municipalidad.pagos.repository.PagosRepository;
import cl.municipalidad.pagos.repository.WebpayRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WebpayServiceTest {
    private static final String ORDEN = "Aaabbccddeeff0011223344556";
    private final WebpayClient webpay = mock(WebpayClient.class);
    private final ReservasClient reservas = mock(ReservasClient.class);
    private final WebpayRepository intentos = mock(WebpayRepository.class);
    private final PagosRepository pagos = mock(PagosRepository.class);
    private final WebpayService service = new WebpayService(webpay, reservas, intentos, pagos);
    private final WebpayIntento intento = new WebpayIntento();

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(service, "origen", "http://127.0.0.1:5173");
        ReflectionTestUtils.setField(service, "comercio", "test");
        ReflectionTestUtils.setField(service, "clave", "test");
        ReflectionTestUtils.setField(service, "monto", 15000);
        intento.setReservaId(12L);
        intento.setUsuarioId(7L);
        intento.setCanchaId(3L);
        intento.setNombreCancha("Cancha municipal");
        intento.setMonto(15000);
        intento.setOrden(ORDEN);
        intento.setToken("token-de-prueba");
        when(intentos.findByOrden(ORDEN)).thenReturn(Optional.of(intento));
    }

    @Test
    void publicaLaTarifaAunqueWebpayEsteDeshabilitado() {
        ReflectionTestUtils.setField(service, "clave", "");

        assertEquals(15000, service.consultarMonto());
        assertFalse(service.habilitado());
        var error = assertThrows(ResponseStatusException.class, () -> service.iniciar(12L, 7L, false));
        assertEquals(503, error.getStatusCode().value());
        verifyNoInteractions(webpay, reservas, pagos);
    }

    @Test
    void exigeLaOrdenSesionYMontoRegistrados() {
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.of(intento));
        when(webpay.confirmar(intento.getToken()))
                .thenReturn(new WebpayClient.Resultado(ORDEN, ORDEN, 1, "AUTHORIZED", 0));
        assertThrows(ResponseStatusException.class, () -> service.confirmar(ORDEN, 7L));
        verifyNoInteractions(pagos, reservas);
    }

    @Test
    void confirmaUnaSolaVezYSoloParaElDueño() {
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.of(intento));
        when(webpay.confirmar(intento.getToken()))
                .thenReturn(new WebpayClient.Resultado(ORDEN, ORDEN, 15000, "AUTHORIZED", 0));
        when(pagos.saveAndFlush(any(PagosModel.class))).thenAnswer(invocation -> {
            PagosModel pago = invocation.getArgument(0);
            pago.setId(21L);
            return pago;
        });

        assertThrows(ResponseStatusException.class, () -> service.confirmar(ORDEN, 8L));
        assertTrue(service.confirmar(ORDEN, 7L).aprobado());
        assertTrue(service.confirmar(ORDEN, 7L).aprobado());
        verify(webpay).confirmar(intento.getToken());
        verify(pagos).saveAndFlush(any(PagosModel.class));
        verify(reservas).confirmarReserva(12L, ORDEN);
    }

    @Test
    void elRetornoNoExponeElTokenNiConfirmaElPago() {
        assertEquals("webpay=" + ORDEN, service.retornar(ORDEN, "token-de-prueba").getQuery());
        assertEquals("webpay=cancelado", service.retornar(ORDEN, "otro-token").getQuery());
        verifyNoInteractions(pagos, reservas, webpay);
    }

    @Test
    void reiniciaUnaOrdenAbiertaConElMontoDelCupon() {
        intento.setMonto(13500);
        intento.setIniciadoEn(Instant.now());
        when(reservas.consultarReservas(7L)).thenReturn(List.of(new ReservasClient.Reserva(12L, 3L, "Cancha municipal", "PENDIENTE", "SANMIGUEL")));
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.of(intento));
        when(webpay.consultar("token-de-prueba")).thenReturn(new WebpayClient.Resultado(ORDEN, ORDEN, 13500, "INITIALIZED", null));
        when(webpay.iniciar(anyString(), eq(13500), anyString())).thenReturn("token-nuevo");

        assertEquals("token-nuevo", service.iniciar(12L, 7L, true).token());
        assertNotEquals(ORDEN, intento.getOrden());
    }

    @Test
    void conservaUnaOrdenQueWebpayYaAprobo() {
        intento.setIniciadoEn(Instant.now());
        when(reservas.consultarReservas(7L)).thenReturn(List.of(new ReservasClient.Reserva(12L, 3L, "Cancha municipal", "PENDIENTE", null)));
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.of(intento));
        when(webpay.consultar("token-de-prueba")).thenReturn(new WebpayClient.Resultado(ORDEN, ORDEN, 15000, "AUTHORIZED", 0));

        assertEquals(ORDEN, service.iniciar(12L, 7L, true).ordenConfirmada());
        verify(webpay, never()).iniciar(anyString(), anyInt(), anyString());
    }

    @Test
    void cobraCanchaEImplementosEnUnaOrdenYConfirmaElDescuento() {
        when(reservas.consultarReservas(7L)).thenReturn(List.of(new ReservasClient.Reserva(
                12L, 3L, "Cancha municipal", "PENDIENTE", "SANMIGUEL", "grupo",
                List.of(new ReservasClient.Implemento(2, 2500)), 15000)));
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.empty());
        var captor = org.mockito.ArgumentCaptor.forClass(WebpayIntento.class);
        when(intentos.saveAndFlush(any(WebpayIntento.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(webpay.iniciar(anyString(), eq(18000), anyString())).thenReturn("token-carrito");

        assertEquals("token-carrito", service.iniciar(12L, 7L, false).token());
        verify(webpay).iniciar(anyString(), eq(18000), anyString());

        verify(intentos).saveAndFlush(captor.capture());
        var intentoMixto = captor.getValue();
        var ordenMixta = intentoMixto.getOrden();
        when(intentos.findByOrden(ordenMixta)).thenReturn(Optional.of(intentoMixto));
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.of(intentoMixto));
        when(webpay.confirmar("token-carrito"))
                .thenReturn(new WebpayClient.Resultado(ordenMixta, ordenMixta, 18000, "AUTHORIZED", 0));
        when(pagos.saveAndFlush(any(PagosModel.class))).thenAnswer(invocation -> {
            PagosModel pago = invocation.getArgument(0);
            pago.setId(21L);
            return pago;
        });

        assertTrue(service.confirmar(ordenMixta, 7L).aprobado());
        verify(reservas).confirmarReservaConTarifas(12L, ordenMixta, 10);
    }

    @Test
    void cobraTodosLosBloquesYAplicaElMayorDescuento() {
        when(reservas.consultarReservas(7L)).thenReturn(List.of(
                new ReservasClient.Reserva(12L, 3L, "Cancha municipal", "PENDIENTE", "SANMIGUEL", "grupo", List.of(), 10000),
                new ReservasClient.Reserva(13L, 4L, "Cancha vecinal", "PENDIENTE", "SANMIGUEL", "grupo", List.of(), 20000)));
        when(intentos.bloquearReserva(12L)).thenReturn(Optional.empty());
        when(intentos.saveAndFlush(any(WebpayIntento.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(reservas.descuentoBeneficio()).thenReturn(20);
        when(webpay.iniciar(anyString(), eq(24000), anyString())).thenReturn("token-carrito");

        assertEquals("token-carrito", service.iniciar(12L, 7L, false).token());
        assertThrows(ResponseStatusException.class, () -> service.iniciar(13L, 7L, false));
    }
}
