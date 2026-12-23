package first.robot.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ctre.phoenix6.CANBus;
import com.ctre.phoenix6.configs.FeedbackConfigs;
import com.ctre.phoenix6.configs.Slot0Configs;
import com.ctre.phoenix6.controls.ControlRequest;
import com.ctre.phoenix6.controls.Follower;
import com.ctre.phoenix6.controls.NeutralOut;
import com.ctre.phoenix6.controls.PositionVoltage;
import com.ctre.phoenix6.controls.VelocityVoltage;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.GravityTypeValue;
import com.ctre.phoenix6.signals.MotorAlignmentValue;
import com.ctre.phoenix6.unmanaged.Unmanaged;
import first.robot.mechanisms.Arm;
import first.robot.mechanisms.Elevator;
import first.robot.mechanisms.Flywheel;
import first.robot.sim.Nudge.Outcome;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.wpilib.hardware.hal.HAL;

/**
 * Runs the real Talon FX firmware simulation and checks that low, good and high kP each feel
 * different when nudged. Real time, so it runs with {@code gradlew integrationTest}.
 */
@Tag("integration")
class FirmwareTuningTest {
  private record Trial(Nudge.Result nudge, double peakToPeak, double hertz) {}

  private static final double VOLTS_PER_NEWTON_METER = 0.02524 * 366.0 / 7.09;
  private static final int RANDOM_MECHANISMS = 4;

  @Test
  void flywheel() {
    var flywheel = new Flywheel();
    try (var sim = flywheel.createSim()) {
      var leader = start(sim, Flywheel.LEADER_ID);
      var follower = new TalonFX(Flywheel.FOLLOWER_ID, new CANBus());
      follower.setControl(new Follower(Flywheel.LEADER_ID, MotorAlignmentValue.Opposed));
      configureGearRatio(sim, leader);
      var request = new VelocityVoltage(50.0);
      var gains =
          new Slot0Configs()
              .withKV(0.1246 * Flywheel.Build.DEFAULT.gearRatio())
              .withKS(Flywheel.Build.DEFAULT.frictionVolts());
      check(sim, leader, request, gains, 0.0, 0.3, 8.0, 1.0);

      var random = new Random(1);
      for (int i = 0; i < RANDOM_MECHANISMS; i++) {
        var build = flywheel.randomize(sim, random);
        System.out.println(build);
        configureGearRatio(sim, leader);
        gains.withKV(0.1246 * build.gearRatio()).withKS(build.frictionVolts());
        // A light wheel needs less kP to respond just as quickly (about 20 rad/s here).
        double kP =
            20.0 * 2 * Math.PI * build.inertia() * VOLTS_PER_NEWTON_METER / 2 / build.gearRatio();
        checkTuned(sim, leader, request, gains.withKP(kP), 50.0, 1.0);
      }
    }
  }

  @Test
  void elevator() {
    var elevator = new Elevator();
    try (var sim = elevator.createSim()) {
      var leader = start(sim, Elevator.LEADER_ID);
      configureGearRatio(sim, leader);
      var request = new PositionVoltage(4.0);
      var gains = new Slot0Configs().withGravityType(GravityTypeValue.Elevator_Static);
      check(sim, leader, request, gains.withKG(0.2), 1.0, 12.0, 120.0, 0.05);

      var random = new Random(1);
      for (int i = 0; i < RANDOM_MECHANISMS; i++) {
        var build = elevator.randomize(sim, random);
        System.out.println(build);
        configureGearRatio(sim, leader);
        double drumTorque = build.carriageKg() * 9.8 * Elevator.METERS_PER_ROTATION / 2 / Math.PI;
        gains.withKG(drumTorque / 2 * VOLTS_PER_NEWTON_METER / build.gearRatio());
        checkTuned(sim, leader, request, gains.withKP(12.0), 4.0, 0.05);
      }
    }
  }

  @Test
  void arm() {
    var arm = new Arm();
    try (var sim = arm.createSim()) {
      var leader = start(sim, Arm.LEADER_ID);
      configureGearRatio(sim, leader);
      assertEquals(Arm.MIN_ROTATIONS, leader.getPosition().waitForUpdate(1.0).getValueAsDouble(), 0.005);
      var request = new PositionVoltage(0.1);
      var gains = new Slot0Configs().withGravityType(GravityTypeValue.Arm_Cosine);
      check(sim, leader, request, gains.withKG(0.2), 20.0, 150.0, 1500.0, 0.005);

      var random = new Random(1);
      for (int i = 0; i < RANDOM_MECHANISMS; i++) {
        var build = arm.randomize(sim, random);
        System.out.println(build);
        configureGearRatio(sim, leader);
        assertEquals(
            Arm.MIN_ROTATIONS, leader.getPosition().waitForUpdate(1.0).getValueAsDouble(), 0.005);
        double torque = build.massKg() * 9.8 * build.lengthMeters() / 2;
        gains.withKG(torque * VOLTS_PER_NEWTON_METER / build.gearRatio());
        checkTuned(sim, leader, request, gains.withKP(150.0), 0.1, 0.005);
      }
    }
  }

  private static void configureGearRatio(MechanismSim sim, TalonFX leader) {
    if (Math.abs(sim.gearRatio() - 1.0) >= 0.01) {
      assertFalse(sim.gearRatioConfigured(), "gear ratio should start unconfigured");
    }
    MechanismSim.retry(
        () ->
            leader
                .getConfigurator()
                .apply(new FeedbackConfigs().withSensorToMechanismRatio(sim.gearRatio())));
    assertTrue(sim.gearRatioConfigured());
  }

  private static TalonFX start(MechanismSim sim, int leaderId) {
    assertTrue(HAL.initialize());
    sim.start();
    var leader = new TalonFX(leaderId, new CANBus());
    waitSeconds(3.0); // Phoenix can take a while to start up.
    return leader;
  }

  /** Checks that reasonable gains hold a randomized mechanism at its setpoint. */
  private static void checkTuned(
      MechanismSim sim,
      TalonFX leader,
      ControlRequest request,
      Slot0Configs gains,
      double setpoint,
      double tolerance) {
    assertTrue(sim.gearRatioConfigured());
    Trial trial = run(sim, leader, request, gains);
    assertEquals(Outcome.MOTOR_AT_LIMIT, trial.nudge().outcome());
    assertTrue(trial.peakToPeak() < tolerance, "should settle: " + trial);
    assertEquals(setpoint, sim.measurement(), 2 * tolerance);
    leader.setControl(new NeutralOut());
  }

  private static void check(
      MechanismSim sim,
      TalonFX leader,
      ControlRequest request,
      Slot0Configs gains,
      double low,
      double good,
      double high,
      double steady) {
    Trial soft = run(sim, leader, request, gains.withKP(low));
    Trial tuned = run(sim, leader, request, gains.withKP(good));
    Trial shaky = run(sim, leader, request, gains.withKP(high));
    leader.setControl(new NeutralOut());

    assertEquals(Outcome.MOVED_TOO_FAR, soft.nudge().outcome());
    assertEquals(Outcome.MOTOR_AT_LIMIT, tuned.nudge().outcome());
    assertTrue(
        shaky.nudge().outcome() == Outcome.ALREADY_MOVING
            || shaky.nudge().outcome() == Outcome.STARTED_SHAKING,
        "high kP should be recognized as shaking: " + shaky);
    assertTrue(tuned.peakToPeak() < steady, "good kP should settle: " + tuned);
    assertTrue(shaky.peakToPeak() > steady, "high kP should keep shaking: " + shaky);
  }

  /** Settles at the setpoint, nudges, then measures how much it is still moving afterward. */
  private static Trial run(
      MechanismSim sim, TalonFX leader, ControlRequest request, Slot0Configs gains) {
    leader.getConfigurator().apply(gains);
    leader.setControl(request);
    waitSeconds(3.0);

    int before = sim.state().nudgeCount();
    sim.nudge(-1);
    for (int i = 0; i < 300 && sim.state().nudgeCount() == before; i++) {
      waitSeconds(0.01);
    }
    waitSeconds(1.5);

    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    double previous = sim.measurement();
    boolean rising = false;
    int reversals = 0;
    long start = System.nanoTime();
    while (System.nanoTime() - start < 1_000_000_000L) {
      double value = sim.measurement();
      if (value != previous && value > previous != rising) {
        rising = !rising;
        reversals++;
      }
      previous = value;
      min = Math.min(min, value);
      max = Math.max(max, value);
      waitSeconds(0.002);
    }
    var trial = new Trial(sim.state().lastNudge(), max - min, reversals / 2.0);
    System.out.printf("%s kP=%.2f kD=%.1f at %.3f: %s%n", sim.name(), gains.kP, gains.kD, max, trial);
    return trial;
  }

  private static void waitSeconds(double seconds) {
    Unmanaged.feedEnable(0.5);
    long end = System.nanoTime() + (long) (seconds * 1e9);
    while (System.nanoTime() < end) {
      Unmanaged.feedEnable(0.5);
      try {
        Thread.sleep(2);
      } catch (InterruptedException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
