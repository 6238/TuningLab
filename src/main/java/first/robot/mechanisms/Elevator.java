package first.robot.mechanisms;

import com.ctre.phoenix6.CANBus;
import com.ctre.phoenix6.configs.Slot0Configs;
import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.controls.Follower;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.GravityTypeValue;
import com.ctre.phoenix6.signals.MotorAlignmentValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import first.robot.sim.MechanismSim;
import first.robot.sim.Nudge;
import java.util.Locale;
import java.util.random.RandomGenerator;
import org.wpilib.command3.Mechanism;
import org.wpilib.epilogue.Logged;
import org.wpilib.math.system.DCMotor;
import org.wpilib.simulation.ElevatorSim;

/** Single-stage elevator driven by two Kraken X60s. Tuner units are drum rotations, 0 to 8. */
@Logged(strategy = Logged.Strategy.OPT_IN)
public class Elevator implements Mechanism {
  public static final int LEADER_ID = 20;
  public static final int FOLLOWER_ID = 21;

  /** Carriage travel per drum rotation (22 tooth #25 sprocket). */
  public static final double METERS_PER_ROTATION = 0.14;

  /** Top hard stop, in drum rotations. */
  public static final double MAX_ROTATIONS = 8.0;

  private static final double DRUM_RADIUS_METERS = METERS_PER_ROTATION / (2.0 * Math.PI);
  private static final double STATOR_LIMIT_AMPS = 40.0;
  private static final double GRAVITY = 9.81;
  private static final double FEEDBACK_LAG_SECONDS = 0.01;

  /**
   * The parts that change from elevator to elevator.
   *
   * @param gearRatio motor rotations per drum rotation
   * @param carriageKg moving mass
   * @param frictionVolts motor voltage lost to friction
   * @param slopMeters free play felt at the carriage
   */
  public record Build(
      double gearRatio, double carriageKg, double frictionVolts, double slopMeters) {
    public static final Build DEFAULT = new Build(5.0, 7.0, 0.08, 0.001);

    static Build random(RandomGenerator random) {
      return new Build(
          random.nextInt(8, 17) * 0.5,
          random.nextDouble(4.0, 12.0),
          random.nextDouble(0.02, 0.45),
          random.nextDouble(0.0005, 0.002));
    }
  }

  @Logged final TalonFX leader = new TalonFX(LEADER_ID, new CANBus());
  @Logged final TalonFX follower = new TalonFX(FOLLOWER_ID, new CANBus());

  private final TalonFXConfiguration config = new TalonFXConfiguration();

  public Elevator() {
    config.MotorOutput.NeutralMode = NeutralModeValue.Brake;
    // Leave SensorToMechanismRatio at 1.0 so the student has to enter the gear ratio in Tuner.
    config.CurrentLimits.StatorCurrentLimit = STATOR_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;
    config.SoftwareLimitSwitch.ForwardSoftLimitThreshold = MAX_ROTATIONS - 0.1;
    config.SoftwareLimitSwitch.ReverseSoftLimitThreshold = 0.0;
    config.MotionMagic.MotionMagicCruiseVelocity = 10.0;
    config.MotionMagic.MotionMagicAcceleration = 40.0;
    config.Slot0.GravityType = GravityTypeValue.Elevator_Static;

    // Tune these in Phoenix Tuner, then copy them here. Restarting the code loads these values.
    config.Slot0.kG = 0.0;
    config.Slot0.kS = 0.0;
    config.Slot0.kV = 0.0;
    config.Slot0.kP = 0.0;
    config.Slot0.kD = 0.0;

    applyConfig();
    MechanismSim.retry(() -> leader.setPosition(0.0));
    // The leader is never commanded from code, so Phoenix Tuner has it to itself.
    follower.setControl(new Follower(LEADER_ID, MotorAlignmentValue.Opposed));
  }

  private void applyConfig() {
    // The follower spins backward, so soft limits would be wrong for it.
    config.SoftwareLimitSwitch.ForwardSoftLimitEnable = false;
    config.SoftwareLimitSwitch.ReverseSoftLimitEnable = false;
    MechanismSim.retry(() -> follower.getConfigurator().apply(config));
    config.SoftwareLimitSwitch.ForwardSoftLimitEnable = true;
    config.SoftwareLimitSwitch.ReverseSoftLimitEnable = true;
    MechanismSim.retry(() -> leader.getConfigurator().apply(config));
  }

  /** Creates the simulated elevator. */
  public MechanismSim createSim() {
    return new MechanismSim(
        "Elevator", MechanismSim.Kind.POSITION, createModel(Build.DEFAULT), leader, follower);
  }

  /** Swaps in a random elevator, at the bottom with untuned gains, and returns it. */
  public Build randomize(MechanismSim sim, RandomGenerator random) {
    Build build = Build.random(random);
    config.Feedback.SensorToMechanismRatio = 1.0;
    config.Slot0 = new Slot0Configs().withGravityType(GravityTypeValue.Elevator_Static);
    applyConfig();
    sim.load(createModel(build));
    MechanismSim.retry(() -> leader.setPosition(0.0));
    return build;
  }

  /** Describes what a team would know about an elevator before tuning it. */
  public static String describe(Build build) {
    return String.format(
        Locale.ROOT, "%.1f:1, %.1f kg carriage", build.gearRatio(), build.carriageKg());
  }

  private static MechanismSim.Model createModel(Build build) {
    double ratio = build.gearRatio();
    var physics =
        new ElevatorSim(
            DCMotor.getKrakenX60(2),
            ratio,
            build.carriageKg(),
            DRUM_RADIUS_METERS,
            0.0,
            MAX_ROTATIONS * METERS_PER_ROTATION,
            true,
            0.0);
    double weight = build.carriageKg() * GRAVITY;
    double push =
        MechanismSim.pushToOverpower(STATOR_LIMIT_AMPS, 2, ratio, DRUM_RADIUS_METERS, weight);
    return new MechanismSim.Model(
        physics,
        (previous, dt) ->
            new MechanismSim.Shaft(
                physics.getPosition() / DRUM_RADIUS_METERS,
                physics.getVelocity() / DRUM_RADIUS_METERS),
        ratio,
        build.carriageKg() * DRUM_RADIUS_METERS * DRUM_RADIUS_METERS,
        DRUM_RADIUS_METERS,
        new Nudge.Limits(push, 0.03 / METERS_PER_ROTATION),
        build.frictionVolts(),
        build.slopMeters() / DRUM_RADIUS_METERS,
        FEEDBACK_LAG_SECONDS);
  }
}
