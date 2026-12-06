-- KAN-67 (US15, BR22): each state change records the hub its time counts for, so availability
-- and utilization per hub stay right when a vehicle moves between hubs.
ALTER TABLE vehicle_state_changes ADD COLUMN hub_id UUID;

ALTER TABLE vehicle_state_changes
    ADD CONSTRAINT fk_vehicle_state_changes_hub FOREIGN KEY (hub_id) REFERENCES hubs (id);

-- Rows recorded before this change: best effort, the hub the vehicle is at now. A vehicle that is
-- away from any hub (InUse, InTransit, Retired) keeps a null hub; its old time counts for the
-- fleet but not for a hub.
UPDATE vehicle_state_changes c
SET hub_id = v.hub_id
FROM vehicles v
WHERE v.id = c.vehicle_id;

CREATE INDEX ix_vehicle_state_changes_changed_at ON vehicle_state_changes (changed_at);
