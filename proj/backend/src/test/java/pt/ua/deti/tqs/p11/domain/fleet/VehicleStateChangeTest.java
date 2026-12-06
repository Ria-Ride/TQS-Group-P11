package pt.ua.deti.tqs.p11.domain.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VehicleStateChangeTest {

  private static final UUID VEHICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");
  private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
  private static final UUID HUB_ID = UUID.fromString("00000000-0000-0000-0000-000000000103");
  private static final UUID OTHER_HUB_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
  private static final Instant AT = Instant.parse("2026-11-20T10:00:00Z");

  private static Vehicle registered(UUID id, String code) {
    return Vehicle.register(id, FleetCode.of(code), VehicleType.E_BIKE, HUB_ID);
  }

  @Test
  void registration_hasNoPreviousStateAndEndsDeactivatedAtItsHub() {
    VehicleStateChange change = VehicleStateChange.registration(VEHICLE_ID, HUB_ID, AT);

    assertThat(change)
        .isEqualTo(new VehicleStateChange(VEHICLE_ID, null, VehicleState.DEACTIVATED, AT, HUB_ID));
  }

  @Test
  void between_takesTheStatesOfBothVersionsOfTheVehicle() {
    Vehicle before = registered(VEHICLE_ID, "bike-0009");
    Vehicle after = before.activate();

    assertThat(VehicleStateChange.between(before, after, AT))
        .isEqualTo(
            new VehicleStateChange(
                VEHICLE_ID, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, AT, HUB_ID));
  }

  /** BR22: a vehicle that leaves its hub (InUse, InTransit) still counts for the hub it left. */
  @Test
  void between_vehicleLeavingItsHub_recordsTheHubItLeft() {
    Vehicle before = registered(VEHICLE_ID, "bike-0009").activate();
    Vehicle after = before.startUse();

    assertThat(VehicleStateChange.between(before, after, AT).hubId()).isEqualTo(HUB_ID);
  }

  /** BR22: a vehicle that arrives at a hub counts for that hub from then on. */
  @Test
  void between_vehicleArrivingAtAnotherHub_recordsTheNewHub() {
    Vehicle before = registered(VEHICLE_ID, "bike-0009").activate().startUse();
    Vehicle after = before.endUse(OTHER_HUB_ID);

    assertThat(VehicleStateChange.between(before, after, AT).hubId()).isEqualTo(OTHER_HUB_ID);
  }

  @Test
  void between_twoDifferentVehicles_isRejected() {
    Vehicle before = registered(VEHICLE_ID, "bike-0009");
    Vehicle other = registered(OTHER_ID, "bike-0010").activate();

    assertThatThrownBy(() -> VehicleStateChange.between(before, other, AT))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void new_sameStateOnBothSides_isRejected() {
    assertThatThrownBy(() ->
            new VehicleStateChange(
                VEHICLE_ID, VehicleState.AVAILABLE, VehicleState.AVAILABLE, AT, HUB_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void new_missingField_isRejected() {
    VehicleState available = VehicleState.AVAILABLE;

    assertThatThrownBy(() -> new VehicleStateChange(null, null, available, AT, HUB_ID))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new VehicleStateChange(VEHICLE_ID, null, null, AT, HUB_ID))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new VehicleStateChange(VEHICLE_ID, null, available, null, HUB_ID))
        .isInstanceOf(NullPointerException.class);
  }
}
