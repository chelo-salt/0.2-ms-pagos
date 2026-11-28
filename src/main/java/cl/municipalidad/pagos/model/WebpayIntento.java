package cl.municipalidad.pagos.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "webpay_intentos")
@Getter
@Setter
@NoArgsConstructor
public class WebpayIntento {
    @Id
    private Long reservaId;
    private Long usuarioId;
    private Long canchaId;
    private String nombreCancha;
    private int monto;
    private Integer montoPorBloque;
    private Integer descuentoEquipamiento;
    @Column(unique = true, length = 26)
    private String orden;
    @Column(length = 100)
    private String token;
    private Instant iniciadoEn;
    private Long pagoId;
    private boolean rechazado;
}
