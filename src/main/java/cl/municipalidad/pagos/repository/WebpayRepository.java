package cl.municipalidad.pagos.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import cl.municipalidad.pagos.model.WebpayIntento;
import jakarta.persistence.LockModeType;

public interface WebpayRepository extends JpaRepository<WebpayIntento, Long> {
    Optional<WebpayIntento> findByOrden(String orden);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from WebpayIntento i where i.reservaId = :id")
    Optional<WebpayIntento> bloquearReserva(@Param("id") Long id);
}
