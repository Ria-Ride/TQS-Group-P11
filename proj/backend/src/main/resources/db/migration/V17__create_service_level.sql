-- KAN-67 (US15, BR22): the service level the client contracted. One row only (id is always 1):
-- the availability target a hub must reach not to be below the SLA, 0.0 to 100.0 with one decimal.
CREATE TABLE service_level (
    id                  SMALLINT     PRIMARY KEY DEFAULT 1,
    availability_target NUMERIC(4, 1) NOT NULL,
    CONSTRAINT ck_service_level_single_row CHECK (id = 1),
    CONSTRAINT ck_service_level_availability_target CHECK (
        availability_target >= 0 AND availability_target <= 100)
);

INSERT INTO service_level (id, availability_target) VALUES (1, 90.0);
