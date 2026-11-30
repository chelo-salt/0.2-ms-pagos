package cl.municipalidad.pagos.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import cl.municipalidad.pagos.service.WebpayService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/pagos/webpay")
@RequiredArgsConstructor
public class WebpayController {
    private final WebpayService webpay;

    @GetMapping("/tarifa")
    public Tarifa consultarTarifa() {
        return new Tarifa(webpay.consultarMonto(), webpay.habilitado());
    }

    @PostMapping("/reservas/{id}")
    public ResponseEntity<WebpayService.Inicio> iniciar(@PathVariable Long id, Authentication autenticacion,
                                                         @RequestParam(defaultValue = "false") boolean reiniciar) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(webpay.iniciar(id, usuario(autenticacion), reiniciar));
    }

    @RequestMapping(path = "/retorno", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> retornar(@RequestParam(required = false) String orden,
                                         @RequestParam(name = "token_ws", required = false) String token) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(webpay.retornar(orden, token))
                .cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/confirmar/{orden}")
    public WebpayService.Confirmacion confirmar(@PathVariable String orden, Authentication autenticacion) {
        return webpay.confirmar(orden, usuario(autenticacion));
    }

    private Long usuario(Authentication autenticacion) {
        if (autenticacion.getDetails() instanceof Number id) return id.longValue();
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vuelve a iniciar sesión.");
    }

    public record Tarifa(int monto, boolean pagoHabilitado) {}
}
