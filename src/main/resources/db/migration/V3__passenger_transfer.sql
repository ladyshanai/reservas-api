-- =====================================================================
-- V3 - Transfers module: passenger transfer data of a booking.
-- =====================================================================
CREATE TABLE passenger_transfer (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id           BIGINT       NOT NULL REFERENCES company (id),
    booking_id           BIGINT       NOT NULL,
    origin_address       VARCHAR(200) NOT NULL,
    destination_address  VARCHAR(200) NOT NULL,
    flight_code          VARCHAR(8),             -- optional, for airport trips
    CONSTRAINT uq_passenger_transfer_booking UNIQUE (company_id, booking_id),
    CONSTRAINT fk_passenger_transfer_booking FOREIGN KEY (company_id, booking_id)
        REFERENCES booking (company_id, id)
);
