CREATE TABLE webpay_intentos (
    reserva_id BIGINT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    cancha_id BIGINT NOT NULL,
    nombre_cancha VARCHAR(255) NOT NULL,
    monto INT NOT NULL,
    orden VARCHAR(26) UNIQUE,
    token VARCHAR(100),
    iniciado_en TIMESTAMP(6),
    pago_id BIGINT,
    rechazado BOOLEAN NOT NULL
);
