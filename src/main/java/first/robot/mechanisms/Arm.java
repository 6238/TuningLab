package first.robot.mechanisms;

import com.ctre.phoenix6.CANBus;
import com.ctre.phoenix6.configs.Slot0Configs;
import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.GravityTypeValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import first.robot.sim.MechanismSim;
import first.robot.sim.Nudge;
import java.util.Locale;
import java.util.random.RandomGenerator;
import org.wpilib.command3.Mechanism;
import org.wpilib.epilogue.Logged;
import org.wpilib.math.system.DCMotor;
import org.wpilib.math.util.Units;
import org.wpilib.simulation.SingleJointedArmSim;

/**
 * Pivoting arm driven by one Kraken X60. Tuner units are arm rotations, where 0 is horizontal and
 * 0.25 is straight up.
 */
@Logged(strategy = Logged.Strategy.OPT_IN)
public class Arm implements Mechanism {
  public static final int LEADER_ID = 30;

  /** Lower hard stop, where the arm rests at boot, in arm rotations. */
  public static final double MIN_ROTATIONS = -0.125;

  /** Upper hard stop, in arm rotations. */
  public static final double MAX_ROTATIONS = 0.3;

  private static final double STATOR_LIMIT_AMPS = 60.0;
  private static final double GRAVITY = 9.81;
  private static final double FEEDBACK_LAG_SECONDS = 0.01;

  /**
   * The parts that change from arm to arm.
   *
   * @param gearRatio motor rotations per arm rotation
   * @param massKg arm mass, spread evenly along its length
   * @param lengthMeters pivot to tip
   * @param frictionVolts motor voltage lost to friction
   * @param slopDegrees free play felt at the arm
   */
  public record Build(
      double gearRatio,
      double massKg,
      double lengthMeters,
      double frictionVolts,
      double slopDegrees) {
    public static final Build DEFAULT = new Build(60.0, 3.0, 0.6, 0.08, 0.75);

    static Build random(RandomGenerator random) {
      return new Build(
          random.nextInt(40, 81),
          random.nextDouble(2.0, 6.0),
          random.nextDouble(0.4, 0.8),
          random.nextDouble(0.02, 0.45),
          random.nextDouble(0.3, 1.2));
    }
  }

  @Logged final TalonFX leader = new TalonFX(LEADER_ID, new CANBus());

  private final TalonFXConfiguration config = new TalonFXConfiguration();

  public Arm() {
    config.MotorOutput.NeutralMode = NeutralModeValue.Brake;
    // Leave SensorToMechanismRatio at 1.0 so the student has to enter the gear ratio in Tuner.
    config.CurrentLimits.StatorCurrentLimit = STATOR_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;
    config.SoftwareLimitSwitch.ForwardSoftLimitThreshold = MAX_ROTATIONS - 0.01;
    config.SoftwareLimitSwitch.ForwardSoftLimitEnable = true;
    config.SoftwareLimitSwitch.ReverseSoftLimitThreshold = MIN_ROTATIONS;
    config.SoftwareLimitSwitch.ReverseSoftLimitEnable = true;
    config.MotionMagic.MotionMagicCruiseVelocity = 1.0;
    config.MotionMagic.MotionMagicAcceleration = 4.0;
    config.Slot0.GravityType = GravityTypeValue.Arm_Cosine;

    // Tune these in Phoenix Tuner, then copy them here. Restarting the code loads these values.
    config.Slot0.kG = 0.0;
    config.Slot0.kS = 0.0;
    config.Slot0.kV = 0.0;
    config.Slot0.kP = 0.0;
    config.Slot0.kD = 0.0;

    // The leader is never commanded from code, so Phoenix Tuner has it to itself.
    MechanismSim.retry(() -> leader.getConfigurator().apply(config));
    // Seed in rotor rotations so entering SensorToMechanismRatio in Tuner lands at MIN_ROTATIONS.
    MechanismSim.retry(() -> leader.setPosition(MIN_ROTATIONS * Build.DEFAULT.gearRatio()));
  }

  /** Creates the simulated arm. */
  public MechanismSim createSim() {
    return new MechanismSim(
        "Arm", MechanismSim.Kind.POSITION, createModel(Build.DEFAULT), leader);
  }

  /** Swaps in a random arm, at its lower stop with untuned gains, and returns it. */
  public Build randomize(MechanismSim sim, RandomGenerator random) {
    Build build = Build.random(random);
    config.Feedback.SensorToMechanismRatio = 1.0;
    config.Slot0 = new Slot0Configs().withGravityType(GravityTypeValue.Arm_Cosine);
    MechanismSim.retry(() -> leader.getConfigurator().apply(config));
    sim.load(createModel(build));
    MechanismSim.retry(() -> leader.setPosition(MIN_ROTATIONS * build.gearRatio()));
    return build;
  }

  /** Describes what a team would know about an arm before tuning it. */
  public static String describe(Build build) {
    return String.format(
        Locale.ROOT,
        "%.0f:1, %.1f kg, %.2f m long",
        build.gearRatio(),
        build.massKg(),
        build.lengthMeters());
  }

  private static MechanismSim.Model createModel(Build build) {
    double ratio = build.gearRatio();
    double length = build.lengthMeters();
    double inertia = SingleJointedArmSim.estimateMOI(length, build.massKg());
    var physics =
        new SingleJointedArmSim(
            DCMotor.getKrakenX60(1),
            ratio,
            inertia,
            length,
            Units.rotationsToRadians(MIN_ROTATIONS),
            Units.rotationsToRadians(MAX_ROTATIONS),
            true,
            Units.rotationsToRadians(MIN_ROTATIONS));
    // Half the weight is felt at the tip.
    double weight = build.massKg() * GRAVITY / 2.0;
    double push = MechanismSim.pushToOverpower(STATOR_LIMIT_AMPS, 1, ratio, length, weight);
    return new MechanismSim.Model(
        physics,
        (previous, dt) -> new MechanismSim.Shaft(physics.getAngle(), physics.getVelocity()),
        ratio,
        inertia,
        length,
        new Nudge.Limits(push, 10.0 / 360.0),
        build.frictionVolts(),
        Units.degreesToRadians(build.slopDegrees()),
        FEEDBACK_LAG_SECONDS);
  }
}
