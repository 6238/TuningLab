package first.robot.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LooseGearboxTest {
  private static final double SLOP = 0.02;
  private static final double DT = 0.00025;

  private static LooseGearbox create() {
    return new LooseGearbox(SLOP, 0.09, 0.36, 1.0);
  }

  @Test
  void teethOnlyPushOutsideTheSlop() {
    var gearbox = create();
    for (double offset = -0.05; offset <= 0.05; offset += 0.0011) {
      double torque = gearbox.toothTorque(1.0 + offset, 0.0);
      if (Math.abs(offset) < SLOP / 2) {
        assertEquals(0.0, torque);
      } else {
        assertTrue(torque * -offset > 0.0, "teeth must push the load back toward the rotor");
      }
    }
  }

  @Test
  void teethNeverPull() {
    var gearbox = create();
    for (double loadVelocity = -50; loadVelocity <= 50; loadVelocity++) {
      assertTrue(gearbox.toothTorque(1.0 - SLOP, loadVelocity) >= 0.0);
      assertTrue(gearbox.toothTorque(1.0 + SLOP, loadVelocity) <= 0.0);
    }
  }

  @Test
  void frictionHoldsTheRotorStillUntilOvercome() {
    for (double torque = -3.0; torque <= 3.0; torque += 0.25) {
      var gearbox = create();
      gearbox.step(torque, 1.5, DT);
      if (Math.abs(torque) <= 1.5) {
        assertEquals(0.0, gearbox.velocity(), 1e-12);
      } else {
        assertTrue(gearbox.velocity() * torque > 0.0);
      }
    }
  }

  @Test
  void steadyTorqueReachesABlockedLoad() {
    var gearbox = create();
    double torque = 0.0;
    for (int i = 0; i < 8000; i++) {
      torque = gearbox.toothTorque(1.0, 0.0);
      gearbox.step(20.0 - torque, 0.0, DT);
    }
    assertEquals(20.0, torque, 0.2);
  }
}
