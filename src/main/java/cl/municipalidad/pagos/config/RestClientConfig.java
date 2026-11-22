package cl.municipalidad.pagos.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {


    private final String gatewayUrl;
    private final String GATEWAY_SECRET = "ClaveUltraSecretaEInviolableParaLaMunicipalidad2026!";

    public RestClientConfig(@Value("${PAGOS_GATEWAY_URL:http://localhost:8080}") String gatewayUrl) {
        this.gatewayUrl = gatewayUrl;
    }

    @Bean(name = "restClientCancha")
    public RestClient restClientCancha() {
        return RestClient.builder()
                .baseUrl(gatewayUrl)
                .requestInterceptor(new JwtInterceptor())
                .defaultHeader("X-Gateway-Secret", GATEWAY_SECRET) 
                .build();
    }

    @Bean(name = "restClientReservas")
    public RestClient restClientReservas() {
        return RestClient.builder()
                .baseUrl(gatewayUrl)
                .requestInterceptor(new JwtInterceptor())
                .defaultHeader("X-Gateway-Secret", GATEWAY_SECRET)
                .build();
    }
}
