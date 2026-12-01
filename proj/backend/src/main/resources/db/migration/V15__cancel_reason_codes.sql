-- US07 (KAN-737): the reason of a cancelled booking becomes a stable code (CancelReason), which the
-- API returns and the frontend translates (US16), instead of English text. The two texts written so
-- far are converted: "vehicle fault" (BR18) and "cancelled by the tourist" (BR13), the only other
-- reason ever written.
UPDATE bookings SET cancel_reason = 'VEHICLE_FAULT' WHERE cancel_reason = 'vehicle fault';
UPDATE bookings SET cancel_reason = 'TOURIST'
WHERE cancel_reason IS NOT NULL AND cancel_reason <> 'VEHICLE_FAULT';

ALTER TABLE bookings
    ALTER COLUMN cancel_reason TYPE VARCHAR(20),
    ADD CONSTRAINT ck_bookings_cancel_reason CHECK (
        cancel_reason IS NULL OR cancel_reason IN ('TOURIST', 'VEHICLE_FAULT'));