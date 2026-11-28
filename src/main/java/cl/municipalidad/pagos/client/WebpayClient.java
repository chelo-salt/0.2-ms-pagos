package cl.municipalidad.pagos.client;

import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class WebpayClient {
    private static final String API = "/rswebpaytransaction/api/webpay/v1.2/transactions";
    public static final String FORMULARIO = "https://webpay3gint.transbank.cl/webpayserver/initTransaction";
    private final RestClient client;

    public WebpayClient(@Value("${WEBPAY_TEST_COMMERCE_CODE:}") String comercio,
                        @Value("${WEBPAY_TEST_API_KEY:}") String clave) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(4));
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.client = RestClient.builder()
                .baseUrl("https://webpay3gint.transbank.cl")
                .requestFactory(factory)
                .defaultHeader("Tbk-Api-Key-Id", comercio)
                .defaultHeader("Tbk-Api-Key-Secret", clave)
                .build();
    }

    public String iniciar(String orden, int monto, String retorno) {
        Inicio inicio;
        try {
            inicio = client.post().uri(API).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("buy_order", orden, "session_id", orden, "amount", monto, "return_url", retorno))
                    .retrieve().body(Inicio.class);
        } catch (RestClientException error) {
            throw noDisponible();
        }
        if (inicio == null || inicio.token() == null || !FORMULARIO.equals(inicio.url())) {
            throw noDisponible();
        }
        return inicio.token();
    }

    public Resultado confirmar(String token) {
        try {
            return client.put().uri(API + "/{token}", token).retrieve().body(Resultado.class);
        } catch (RestClientException error) {
            // El retorno puede repetirse después de una confirmación ya recibida por Webpay.
            return consultar(token);
        }
    }

    public Resultado consultar(String token) {
        try {
            return client.get().uri(API + "/{token}", token).retrieve().body(Resultado.class);
        } catch (RestClientException error) {
            throw noDisponible();
        }
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Webpay de prueba no está disponible. Reintenta.");
    }

    private record Inicio(String token, String url) {}

    public record Resultado(@JsonProperty("buy_order") String orden,
                            @JsonProperty("session_id") String sesion,
                            Integer amount, String status,
                            @JsonProperty("response_code") Integer codigo) {}
}
